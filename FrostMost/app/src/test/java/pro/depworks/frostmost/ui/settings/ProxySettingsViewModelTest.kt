package pro.depworks.frostmost.ui.settings

import android.content.Context
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.R
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import pro.depworks.frostmost.handler.ProxyCredentials
import pro.depworks.frostmost.handler.SettingsChangeManager
import pro.depworks.frostmost.ui.compose.AppSnackbarManager
import pro.depworks.frostmost.util.LogUtil

class ProxySettingsViewModelTest : MmkvStorageTestCase() {
    private val scheduler = TestCoroutineScheduler()

    @Test
    fun accessFromTheNetworkComesWithAPair() = withViewModel { viewModel, _ ->
        SettingsChangeManager.consumeRestartService()
        var allowed: ProxyCredentials? = null
        viewModel.allowProxySharing { allowed = it }
        settle(viewModel)

        assertEquals(settingsValues[AppConfig.PREF_SOCKS_PASSWORD], checkNotNull(allowed).password)
        assertTrue(SettingsChangeManager.consumeRestartService())
    }

    @Test
    fun accessStaysClosedWhenThePairIsNotSaved() = withViewModel { viewModel, localized ->
        // The pair is saved on another thread, where android.util.Log cannot be mocked.
        whenever(settings.decodeString(eq(AppConfig.PREF_LOGLEVEL), any())).thenReturn("none")
        LogUtil.refreshLogLevel()
        doReturn(false).whenever(settings).encode(eq(AppConfig.PREF_SOCKS_PASSWORD), any<String>())
        var allowed: ProxyCredentials? = null
        viewModel.allowProxySharing { allowed = it }
        settle(viewModel)

        assertNull(allowed)
        verify(localized).getString(R.string.toast_proxy_credentials_failed)
        whenever(settings.decodeString(eq(AppConfig.PREF_LOGLEVEL), any())).thenReturn("warning")
        LogUtil.refreshLogLevel()
    }

    @Test
    fun aNewPairReplacesTheFormerOne() = withViewModel { viewModel, _ ->
        settingsValues[AppConfig.PREF_SOCKS_USERNAME] = "user"
        settingsValues[AppConfig.PREF_SOCKS_PASSWORD] = "secret"
        var renewed: ProxyCredentials? = null
        viewModel.renewProxyCredentials { renewed = it }
        settle(viewModel)

        assertNotEquals("secret", checkNotNull(renewed).password)
        assertEquals(settingsValues[AppConfig.PREF_SOCKS_USERNAME], renewed.username)
    }

    @Test
    fun anOpenNetworkDoesNotLoseItsPassword() = withViewModel { viewModel, localized ->
        assertEquals("secret", viewModel.validateProxyCredential(" secret ", shared = true))
        assertEquals("", viewModel.validateProxyCredential(" ", shared = false))
        assertNull(viewModel.validateProxyCredential(" ", shared = true))
        verify(localized).getString(R.string.toast_proxy_credentials_required)
    }

    @Test
    fun aProxyWithoutAPairGetsNoCode() = withViewModel { viewModel, localized ->
        settingsValues[AppConfig.PREF_SOCKS_USERNAME] = "user"
        viewModel.showProxyQrCode("192.168.1.5", "FrostMost")
        settle(viewModel)

        assertNull(viewModel.proxyQrCode.value)
        verify(localized).getString(R.string.toast_proxy_credentials_required)
    }

    /** The pair is stored on another thread; its result comes back to the main dispatcher on this one. */
    private fun settle(viewModel: SettingsViewModel) {
        val deadline = System.nanoTime() + WAIT_NANOS
        do {
            scheduler.runCurrent()
            Thread.sleep(1)
        } while (viewModel.isLoading.value && System.nanoTime() < deadline)
        assertFalse(viewModel.isLoading.value)
    }

    // ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withViewModel(block: (SettingsViewModel, Context) -> Unit) {
        val localized = mock<Context>()
        whenever(localized.getString(any())).thenReturn("text")
        // Messages need a host, otherwise they turn into an Android toast.
        val host = CoroutineScope(Dispatchers.Unconfined).launch { AppSnackbarManager.messages.collect {} }
        Dispatchers.setMain(StandardTestDispatcher(scheduler))
        try {
            mockStatic(ContextCompat::class.java).use { compat ->
                compat.`when`<Context> { ContextCompat.getContextForLanguage(any()) }.thenReturn(localized)
                block(SettingsViewModel(mock<FrostMostApplication>()), localized)
            }
        } finally {
            Dispatchers.resetMain()
            host.cancel()
        }
    }

    private companion object {
        const val WAIT_NANOS = 5_000_000_000L
    }
}
