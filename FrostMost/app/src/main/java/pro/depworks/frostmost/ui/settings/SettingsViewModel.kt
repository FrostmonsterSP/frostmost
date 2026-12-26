package pro.depworks.frostmost.ui.settings

import android.app.Application
import android.content.Intent
import android.provider.Settings
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.root.RootManager
import pro.depworks.frostmost.ui.base.BaseViewModel
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.ProxyCredentials
import pro.depworks.frostmost.handler.SettingsChangeManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.main.scene.HOME_SCENE_NONE
import pro.depworks.frostmost.ui.main.scene.HomeSceneKind
import pro.depworks.frostmost.ui.main.scene.resolveScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : BaseViewModel(application) {

    private val _systemVpnSettingsAvailable = MutableStateFlow(false)
    val systemVpnSettingsAvailable = _systemVpnSettingsAvailable.asStateFlow()

    private val _homeScene = MutableStateFlow<HomeSceneKind?>(HomeSceneKind.BRIDGE)

    /** The picture of the home screen, null for none. */
    internal val homeScene = _homeScene.asStateFlow()

    private val _lanAddress = MutableStateFlow<String?>(null)

    /** The address of the phone in the local network, null outside of one. */
    val lanAddress = _lanAddress.asStateFlow()

    private val _resets = MutableStateFlow(0)

    /** Grows with every reset: whatever the page read from the settings before is out of date. */
    val resets = _resets.asStateFlow()

    suspend fun refreshHomeScene() {
        _homeScene.value = withContext(Dispatchers.IO) {
            resolveScene(MmkvManager.decodeSettingsString(AppConfig.PREF_HOME_SCENE))
        }
    }

    suspend fun refreshLanAddress() {
        _lanAddress.value = withContext(Dispatchers.IO) { readLanAddress() }
    }

    /** Runs [onAllowed] once the proxy has a login and a password: without them the network stays closed. */
    fun allowProxySharing(onAllowed: (ProxyCredentials) -> Unit) =
        saveProxyCredentials(SettingsManager::ensureProxyCredentials, onAllowed)

    /** Replaces the login and the password of the local proxy. */
    fun renewProxyCredentials(onRenewed: (ProxyCredentials) -> Unit) =
        saveProxyCredentials(SettingsManager::renewProxyCredentials, onRenewed)

    private fun saveProxyCredentials(save: () -> ProxyCredentials?, onSaved: (ProxyCredentials) -> Unit) {
        launchLoading {
            val credentials = withContext(Dispatchers.IO) { save() }
            if (credentials == null) {
                toastError(R.string.toast_proxy_credentials_failed)
            } else {
                SettingsChangeManager.makeRestartService()
                onSaved(credentials)
            }
        }
    }

    /**
     * Validates a login or a password of the local proxy typed by the user.
     * Shows error toast when an empty one would open a [shared] proxy to the whole network.
     * @return The trimmed value if valid, null otherwise.
     */
    fun validateProxyCredential(value: String, shared: Boolean): String? {
        val credential = value.trim()
        return if (credential.isEmpty() && shared) {
            toastError(R.string.toast_proxy_credentials_required)
            null
        } else {
            credential
        }
    }

    internal fun chooseHomeScene(kind: HomeSceneKind?) {
        _homeScene.value = kind
        viewModelScope.launch(Dispatchers.IO) {
            MmkvManager.encodeSettings(AppConfig.PREF_HOME_SCENE, kind?.stored ?: HOME_SCENE_NONE)
        }
    }

    /** Returns every setting of the page to its first value; [onDone] runs on the main thread. */
    fun resetSettings(onDone: () -> Unit) {
        launchLoading {
            withContext(Dispatchers.IO) { SettingsManager.resetSettings() }
            refreshHomeScene()
            SettingsChangeManager.makeRestartService()
            SettingsChangeManager.makeSetupGroupTab()
            _resets.value++
            onDone()
        }
    }

    suspend fun refreshSystemVpnSettingsAvailability() {
        _systemVpnSettingsAvailable.value = withContext(Dispatchers.IO) {
            // Android exposes the VPN page, not a direct link to the Always-on VPN switch.
            Intent(Settings.ACTION_VPN_SETTINGS).resolveActivity(getApplication<Application>().packageManager) != null
        }
    }

    /**
     * Checks for root access and requests it if necessary.
     * Updates [isLoading] during the process.
     */
    fun checkAndRequestRoot(onSuccess: () -> Unit) {
        launchLoading {
            val hasRoot = withContext(Dispatchers.IO) {
                RootManager.refresh()
            }
            if (hasRoot) {
                onSuccess()
            } else {
                toastError(R.string.toast_root_required)
            }
        }
    }

    /**
     * Validates if the given string is a valid observatory duration.
     * Shows error toast if invalid.
     * @return The trimmed value if valid, null otherwise.
     */
    fun validateObservatoryDuration(value: String): String? {
        val duration = value.trim()
        return if (AppConfig.OBSERVATORY_DURATION_PATTERN.matches(duration)) {
            duration
        } else {
            toastError(R.string.toast_invalid_observatory_duration)
            null
        }
    }

    /**
     * Validates if the given string is a valid observatory sampling value.
     * Shows error toast if invalid.
     * @return The value if valid, null otherwise.
     */
    fun validateObservatorySampling(value: String): String? {
        val sampling = value.trim().toIntOrNull()?.takeIf { it > 0 }
        return if (sampling != null) {
            sampling.toString()
        } else {
            toastError(R.string.toast_invalid_observatory_sampling)
            null
        }
    }
}
