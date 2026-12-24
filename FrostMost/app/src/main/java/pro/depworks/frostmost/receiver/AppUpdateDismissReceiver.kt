package pro.depworks.frostmost.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import pro.depworks.frostmost.handler.AppUpdateReminder

/** "Not now" on the update notification, or the notification swiped away. */
class AppUpdateDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val version = intent.getStringExtra(EXTRA_VERSION) ?: return
        AppUpdateReminder.dismiss(context, version)
    }

    companion object {
        private const val EXTRA_VERSION = "version"

        fun intent(context: Context, version: String): Intent =
            Intent(context, AppUpdateDismissReceiver::class.java).putExtra(EXTRA_VERSION, version)
    }
}
