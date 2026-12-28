package pro.depworks.frostmost.ui.settings

import android.app.Application
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.fmt.SocksFmt
import pro.depworks.frostmost.handler.InMemoryStorage
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.ProxyCredentials
import pro.depworks.frostmost.ui.ComposeTestCase
import pro.depworks.frostmost.util.QRCodeDecoder

/** The QR code that sets another device up for the local proxy. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class LocalProxyQrTest : ComposeTestCase() {
    @Before
    fun storage() {
        InMemoryStorage.install()
        MmkvManager.encodeSettings(AppConfig.PREF_SOCKS_USERNAME, "phone")
        MmkvManager.encodeSettings(AppConfig.PREF_SOCKS_PASSWORD, "a:b/c+d @#")
        MmkvManager.encodeSettings(AppConfig.PREF_SOCKS_PORT, "20808")
        MmkvManager.encodeSettings(AppConfig.PREF_PROXY_SHARING, true)
    }

    @Test
    fun theLinkIsReadBackWithEveryPartOfTheAccess() {
        val link = localProxyLink("192.168.1.5", 20808, ProxyCredentials("phone", "a:b/c+d @#"), "FrostMost")
        val profile = checkNotNull(SocksFmt.parse(link))

        assertEquals("socks://", link.take(8))
        assertEquals("192.168.1.5", profile.server)
        assertEquals("20808", profile.serverPort)
        assertEquals("phone", profile.username)
        assertEquals("a:b/c+d @#", profile.password)
        assertEquals("FrostMost", profile.remarks)
    }

    @Test
    fun theCodeIsShownOnlyAfterTheWarning() {
        val viewModel = open(lanAddress = "192.168.1.5")

        compose.onNodeWithText(text(R.string.settings_proxy_qr)).assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.settings_proxy_qr_confirm)).assertIsDisplayed()
        assertNull(viewModel.proxyQrCode.value)

        compose.onNodeWithText(text(R.string.settings_proxy_qr_action)).performClick()
        compose.waitUntil(WAIT_MS) {
            // The code is made on another thread and comes back through the queue of this one.
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.proxyQrCode.value != null
        }
        compose.onNodeWithText(text(R.string.settings_proxy_qr_confirm)).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.acc_qr_code)).assertIsDisplayed()
        val scanned = checkNotNull(SocksFmt.parse(checkNotNull(QRCodeDecoder.syncDecodeQRCode(viewModel.proxyQrCode.value))))
        assertEquals("192.168.1.5:20808", "${scanned.server}:${scanned.serverPort}")
        assertEquals("phone", scanned.username)

        compose.runOnUiThread { viewModel.dismissProxyQrCode() }
        compose.onNodeWithContentDescription(text(R.string.acc_qr_code)).assertDoesNotExist()
    }

    @Test
    fun outsideOfALocalNetworkThereIsNothingToConnectTo() {
        open(lanAddress = null)
        compose.onNodeWithText(text(R.string.settings_proxy_qr)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.settings_proxy_qr_no_network)).assertIsDisplayed()
    }

    @Test
    fun aClosedProxyOffersNoCode() {
        MmkvManager.encodeSettings(AppConfig.PREF_PROXY_SHARING, false)
        open(lanAddress = "192.168.1.5")
        compose.onNodeWithText(text(R.string.settings_proxy_qr)).assertDoesNotExist()
    }

    @Test
    fun aPortThatChangesWithEveryConnectionOffersNoCode() {
        MmkvManager.encodeSettings(AppConfig.PREF_DYNAMIC_SOCKS_PORT, true)
        open(lanAddress = "192.168.1.5")
        compose.onNodeWithText(text(R.string.settings_proxy_qr)).assertDoesNotExist()
    }

    /** The settings with the rows of the local proxy found by the search. */
    private fun open(lanAddress: String?): SettingsViewModel {
        val viewModel = SettingsViewModel(mock<Application>()) { lanAddress }
        runBlocking { viewModel.refreshLanAddress() }
        compose.setContent { MaterialTheme { SettingsScreen(viewModel, {}, {}, {}, {}, {}) } }
        compose.onNode(hasSetTextAction()).performTextInput("QR")
        compose.waitForIdle()
        return viewModel
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
