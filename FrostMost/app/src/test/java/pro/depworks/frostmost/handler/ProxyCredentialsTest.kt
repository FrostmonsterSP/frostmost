package pro.depworks.frostmost.handler

import android.util.Log
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig

class ProxyCredentialsTest : MmkvStorageTestCase() {
    private val stored get() = settingsValues[AppConfig.PREF_SOCKS_USERNAME] to settingsValues[AppConfig.PREF_SOCKS_PASSWORD]

    @BeforeEach
    fun storeFlags() {
        whenever(settings.encode(any<String>(), any<Boolean>())).thenAnswer {
            settingsValues[it.getArgument(0)] = it.getArgument<Boolean>(1).toString()
            true
        }
    }

    private fun store(username: String?, password: String?) {
        username?.let { settingsValues[AppConfig.PREF_SOCKS_USERNAME] = it }
        password?.let { settingsValues[AppConfig.PREF_SOCKS_PASSWORD] = it }
    }

    @Test
    fun aNewInstallationGetsItsOwnPairOnce() {
        SettingsManager.ensureDefaultSettings()
        val first = checkNotNull(SettingsManager.getProxyCredentials())
        // The pair travels through YAML, a proxy URL and a keyboard of another device.
        assertTrue(first.username.matches(Regex("[a-z0-9]{8}")))
        assertTrue(first.password.matches(Regex("[A-Za-z0-9]{16}")))

        SettingsManager.ensureDefaultSettings()
        assertEquals(first, SettingsManager.getProxyCredentials())

        settingsValues.clear()
        SettingsManager.ensureDefaultSettings()
        assertNotEquals(first.password, SettingsManager.getProxyCredentials()?.password)
    }

    @Test
    fun anUpdateDoesNotCloseTheProxyOfAnExistingInstallation() {
        settingsValues[AppConfig.PREF_MODE] = AppConfig.VPN
        SettingsManager.ensureDefaultSettings()
        assertEquals(null to null, stored)
    }

    @Test
    fun whatTheUserChoseIsKeptAndTheMissingHalfIsAdded() {
        store("user", "secret")
        assertEquals(ProxyCredentials("user", "secret"), SettingsManager.ensureProxyCredentials())

        settingsValues.remove(AppConfig.PREF_SOCKS_PASSWORD)
        assertNull(SettingsManager.getProxyCredentials())
        assertEquals("user", SettingsManager.ensureProxyCredentials()?.username)
        assertNotNull(SettingsManager.getProxyCredentials())
    }

    @Test
    fun aNewPairReplacesBothHalves() {
        store("user", "secret")
        val renewed = checkNotNull(SettingsManager.renewProxyCredentials())
        assertNotEquals("user", renewed.username)
        assertNotEquals("secret", renewed.password)
        assertEquals(renewed.username to renewed.password, stored)
    }

    @Test
    fun aFailedWriteLeavesTheFormerPair() {
        doReturn(false).whenever(settings).encode(eq(AppConfig.PREF_SOCKS_PASSWORD), any<String>())
        mockStatic(Log::class.java).use {
            assertNull(SettingsManager.ensureProxyCredentials())
            assertEquals(null to null, stored)

            store("user", "secret")
            assertNull(SettingsManager.renewProxyCredentials())
            assertEquals("user" to "secret", stored)
        }
    }

    @Test
    fun thePairNeverPrintsItself() {
        assertFalse("secret" in ProxyCredentials("user", "secret").toString())
    }
}
