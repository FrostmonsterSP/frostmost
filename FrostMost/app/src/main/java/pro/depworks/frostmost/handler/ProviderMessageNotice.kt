package pro.depworks.frostmost.handler

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.NotificationChannelType
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.helper.NotificationHelper
import pro.depworks.frostmost.ui.main.MainActivity
import pro.depworks.frostmost.util.LogUtil

/** Tells the user that an update brought a new message of the provider. */
object ProviderMessageNotice {

    /** Keeps the ids of the subscriptions clear of the ids of the other channels. */
    private const val ID_BASE = 100
    private const val ID_RANGE = 0xFFFF

    /**
     * The text of [fetched] worth a notification after the [stored] state of the subscription, or null: the same
     * or an already read text is not news, and at the first download the user is looking at the app.
     */
    internal fun textToNotify(stored: SubscriptionItem?, fetched: String?): String? {
        if (stored == null || stored.lastUpdated <= 0L || fetched.isNullOrBlank()) return null
        if (fetched == stored.usageInfo?.announce || fetched.hashCode() == stored.readAnnounceHash) return null
        return fetched
    }

    /**
     * Shows the notification of one subscription, replacing its previous one.
     *
     * @param stored The subscription as it was before this update was saved.
     * @param fetched The message the update brought.
     */
    fun report(context: Context, subId: String, subRemarks: String, stored: SubscriptionItem?, fetched: String?) {
        // The screen reads the subscriptions once; this update may be running in another process.
        if (fetched != stored?.usageInfo?.announce) {
            MessageHelper.sendMsg2UI(context, AppConfig.MSG_PROVIDER_MESSAGE_CHANGED, "")
        }
        val text = textToNotify(stored, fetched) ?: return
        try {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                LogUtil.w(AppConfig.TAG, "Provider message notification skipped: no notification permission")
                return
            }
            val localized = AppLocaleManager.localizedContext(context)
            val idOffset = ID_BASE + (subId.hashCode() and ID_RANGE)
            val open = PendingIntent.getActivity(
                context,
                NotificationChannelType.PROVIDER_MESSAGE.notificationId + idOffset,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            NotificationHelper.notify(
                channelType = NotificationChannelType.PROVIDER_MESSAGE,
                context = localized,
                title = subRemarks,
                content = text,
                idOffset = idOffset,
            ) {
                setSubText(localized.getString(R.string.home_announce_title))
                setStyle(NotificationCompat.BigTextStyle().bigText(text))
                setContentIntent(open)
                setAutoCancel(true)
                setCategory(NotificationCompat.CATEGORY_MESSAGE)
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Provider message notification failed for $subId", e)
        }
    }
}
