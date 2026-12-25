package pro.depworks.frostmost.enums

import androidx.annotation.StringRes
import pro.depworks.frostmost.R

/** What the notification of the running service says about the connection. */
enum class VpnNotificationState(@StringRes val titleRes: Int) {
    CONNECTING(R.string.home_status_connecting),
    CONNECTED(R.string.home_status_connected),

    /** The core restarts after a network change, so restarting it by hand is not offered. */
    RECOVERING(R.string.notification_vpn_recovering),
}
