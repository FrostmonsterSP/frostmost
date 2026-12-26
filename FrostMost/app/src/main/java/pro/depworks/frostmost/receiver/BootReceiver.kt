package pro.depworks.frostmost.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.core.LauncherManager
import pro.depworks.frostmost.core.shouldRestoreSession
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SubscriptionUpdater
import pro.depworks.frostmost.util.LogUtil

/**
 * Brings the connection and the subscription schedule back after a reboot or an update of the app.
 *
 * Android sends BOOT_COMPLETED once, after the first unlock, when the stores can be read. The receiver does
 * not ask for LOCKED_BOOT_COMPLETED: without a screen lock both would arrive and start the service twice.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        if (context == null) return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            LogUtil.w(AppConfig.TAG, "BootReceiver: Unhandled action: $action")
            return
        }

        val restore = shouldRestoreSession(
            enabled = MmkvManager.decodeStartOnBoot(),
            wasOn = MmkvManager.decodeSessionOn(),
            appUpdated = action == Intent.ACTION_MY_PACKAGE_REPLACED,
            choseAutoStart = MmkvManager.hasChosenStartOnBoot(),
        )
        LogUtil.i(AppConfig.TAG, "BootReceiver: action=$action, restore=$restore")
        if (restore) {
            if (MmkvManager.getSelectServer().isNullOrEmpty()) {
                LogUtil.w(AppConfig.TAG, "BootReceiver: No server selected")
            } else {
                LauncherManager.startService(context)
            }
        }

        SubscriptionUpdater.sync(context)
    }
}
