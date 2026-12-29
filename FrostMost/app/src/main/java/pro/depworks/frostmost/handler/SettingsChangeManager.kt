package pro.depworks.frostmost.handler

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages global flags for actions triggered by setting changes.
 * Uses AtomicBoolean for thread-safe consume operations.
 */
object SettingsChangeManager {

    private val restartService = AtomicBoolean(false)
    private val setupGroupTab = AtomicBoolean(false)

    // A key nobody has described is not here, so it restarts: the core may read it.
    private val keysWithoutRestart = AppSettings.all.filterNot { it.restartsCore }.map { it.key }.toSet()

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
