package pro.depworks.frostmost.enums

import android.app.NotificationManager
import androidx.annotation.StringRes
import pro.depworks.frostmost.R

/**
 * Enum defining different notification channels.
 * Each channel has a unique channelId, notificationId, and display name. Its importance applies only
 * when the channel is created: afterwards the user owns it.
 */
enum class NotificationChannelType(
    val channelId: String,
    @StringRes val channelNameRes: Int,
    val notificationId: Int,
    val importance: Int = NotificationManager.IMPORTANCE_LOW,
) {
    SUBSCRIPTION_UPDATE(
        channelId = "subscription_update_channel",
        channelNameRes = R.string.notification_channel_subscription_updates,
        notificationId = 13
    ),
    CORE_TEST(
        channelId = "core_test_channel",
        channelNameRes = R.string.notification_channel_connection_checks,
        notificationId = 12
    ),
    /** Traffic almost gone, traffic used up, or the subscription expiry reached. */
    SUBSCRIPTION_ALERT(
        channelId = "subscription_alert_channel",
        channelNameRes = R.string.notification_channel_subscription_alerts,
        notificationId = 14
    ),
    /** A new FrostMost release. */
    APP_UPDATE(
        channelId = "app_update_channel",
        channelNameRes = R.string.notification_channel_app_updates,
        notificationId = 15
    ),
    /** The VPN went down without the user asking for it, so this one may make a sound. */
    VPN_LOST(
        channelId = "vpn_lost_channel",
        channelNameRes = R.string.notification_channel_vpn_lost,
        notificationId = 16,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    ),
    /** A new message of a subscription's provider; one notification per subscription. */
    PROVIDER_MESSAGE(
        channelId = "provider_message_channel",
        channelNameRes = R.string.home_announce_title,
        notificationId = 17,
        importance = NotificationManager.IMPORTANCE_DEFAULT,
    )
}
