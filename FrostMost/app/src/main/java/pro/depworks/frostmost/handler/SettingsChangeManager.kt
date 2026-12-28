package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages global flags for actions triggered by setting changes.
 * Uses AtomicBoolean for thread-safe consume operations.
 */
object SettingsChangeManager {

    private val restartService = AtomicBoolean(false)
    private val setupGroupTab = AtomicBoolean(false)

    // The running core does not read these keys: they belong to the screens, the update and the check of servers.
    private val keysWithoutRestart = setOf(
        AppConfig.PREF_CONFIRM_REMOVE,
        AppConfig.PREF_LANGUAGE,
        AppConfig.PREF_UI_MODE_NIGHT,
        AppConfig.PREF_DYNAMIC_COLOR,
        AppConfig.PREF_IS_BOOTED,
        AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION,
        AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION,
        AppConfig.PREF_UPDATE_SUBSCRIPTION,
        AppConfig.PREF_AUTO_TEST_AFTER_UPDATE_SUBSCRIPTION,
        AppConfig.PREF_AUTO_SORT_AFTER_TEST,
    )

    /**
     * Called when a setting value changes.
     * Triggers service restart if the key is not in keysWithoutRestart, and always refreshes UI tabs.
     */
    fun notifySettingChanged(key: String) {
        if (key !in keysWithoutRestart) {
            makeRestartService()
        }
        makeSetupGroupTab()
    }

    fun makeRestartService() {
        restartService.set(true)
    }

    /**
     * Atomically consumes the restart flag.
     * @return true if a restart was requested, false otherwise.
     */
    fun consumeRestartService(): Boolean =
        restartService.compareAndSet(true, false)

    fun makeSetupGroupTab() {
        setupGroupTab.set(true)
    }

    /**
     * Atomically consumes the setup-group-tab flag.
     * @return true if UI refresh was requested, false otherwise.
     */
    fun consumeSetupGroupTab(): Boolean =
        setupGroupTab.compareAndSet(true, false)
}
