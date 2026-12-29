package pro.depworks.frostmost.handler

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.util.HttpUtilSecretsTest.FakeServer
import java.net.ServerSocket

/** A download takes seconds. What the user does to the subscription meanwhile must stay done. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@ConscryptMode(ConscryptMode.Mode.OFF)
class SubscriptionUpdateRaceTest {
    private var meanwhile: () -> Unit = {}
    private var servers = listOf("New")
    private lateinit var provider: FakeServer

    @Before
    fun prepare() {
        InMemoryStorage.install()
        val app = RuntimeEnvironment.getApplication()
        FrostMostApplication.application = Mockito.mock(FrostMostApplication::class.java) { it.method.invoke(app, *it.arguments) }
        // No proxy listens here, so the first attempt fails and the direct one is answered.
        val closedPort = ServerSocket(0).use { it.localPort }
        MmkvManager.encodeSettings(AppConfig.PREF_SOCKS_PORT, closedPort.toString())
        provider = FakeServer {
            meanwhile()
            val body = servers.joinToString("\n") { "trojan://secret@$it.test:443#$it" }
            "HTTP/1.1 200 OK\r\nSubscription-Userinfo: upload=1; download=2; total=100\r\n" +
                "Content-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
        }
        SubscriptionStore.encodeSubscription(
            ID,
            SubscriptionItem(remarks = "Mine", url = provider.url("/sub"), allowInsecureUrl = true),
        )
    }

    @After
    fun close() = provider.close()

    private fun update() =
        ProfileConfigManager.updateConfigViaSub(SubscriptionCache(ID, checkNotNull(SubscriptionStore.decodeSubscription(ID))))

    @Test
    fun anUpdateStoresTheServersAndWhatTheProviderSent() {
        val result = update()

        assertEquals(1, result.successCount)
        assertEquals(1, MmkvManager.decodeServerList(ID).size)
        val stored = checkNotNull(SubscriptionStore.decodeSubscription(ID))
        assertEquals(100L, stored.usageInfo?.total)
        assertTrue(stored.lastUpdated > 0)
    }

    @Test
    fun aChangeMadeDuringTheDownloadIsKept() {
        meanwhile = {
            val item = checkNotNull(SubscriptionStore.decodeSubscription(ID))
            SubscriptionStore.encodeSubscription(
                ID,
                item.copy(
                    remarks = "Renamed", url = "https://new.test/sub", autoUpdate = false, updateInterval = 600,
                    userAgent = "agent", filter = "New", enabled = false, selectedGuid = "picked", readAnnounceHash = 7,
                ),
            )
        }

        assertEquals(1, update().successCount)

        val stored = checkNotNull(SubscriptionStore.decodeSubscription(ID))
        assertEquals("Renamed", stored.remarks)
        assertEquals("https://new.test/sub", stored.url)
        assertEquals(false, stored.autoUpdate)
        assertEquals(600L, stored.updateInterval)
        assertEquals("agent", stored.userAgent)
        assertEquals("New", stored.filter)
        assertEquals(false, stored.enabled)
        assertEquals(7, stored.readAnnounceHash)
        // The update still brings its own part.
        assertEquals(100L, stored.usageInfo?.total)
        assertTrue(stored.lastUpdated > 0)
    }

    @Test
    fun aSubscriptionDeletedDuringTheDownloadStaysDeleted() {
        meanwhile = { SubscriptionStore.removeSubscription(ID) }

        val result = update()

        assertEquals(0, result.successCount)
        assertNull(SubscriptionStore.decodeSubscription(ID))
        assertTrue(ID !in SubscriptionStore.decodeSubsList())
        assertEquals(emptyList<String>(), MmkvManager.decodeServerList(ID))
        assertEquals(emptyList<String>(), MmkvManager.decodeAllServerList())
    }

    /** The whole way of a download: the new servers and the record of the subscription are stored one after the other. */
    @Test
    fun theServerPickedInASubscriptionThatIsNotInUseIsFollowed() {
        MmkvManager.setSelectServer("in another subscription")
        servers = listOf("First", "Second", "Third")
        update()
        val picked = MmkvManager.decodeServerList(ID).single { MmkvManager.decodeServerConfig(it)?.remarks == "Second" }
        SubscriptionStore.encodeSubscription(ID, checkNotNull(SubscriptionStore.decodeSubscription(ID)).copy(selectedGuid = picked))

        update()

        val remembered = checkNotNull(SubscriptionStore.decodeSubscription(ID)?.selectedGuid)
        assertTrue(remembered != picked && remembered in MmkvManager.decodeServerList(ID))
        assertEquals("Second", MmkvManager.decodeServerConfig(remembered)?.remarks)
    }

    private companion object {
        const val ID = "provider"
    }
}
