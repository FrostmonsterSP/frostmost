package pro.depworks.frostmost.handler

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import pro.depworks.frostmost.enums.NotificationChannelType
import pro.depworks.frostmost.extension.toTrafficString
import pro.depworks.frostmost.helper.NotificationHelper
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import java.util.concurrent.TimeUnit

/** The alerts a subscription currently qualifies for. */
enum class SubscriptionUsageAlertKind {
    /** Traffic passed the "almost gone" threshold but is not exhausted yet. */
    TRAFFIC_ALERT,

    /** Traffic is used up (`used >= total`). */
    TRAFFIC_DEPLETED,

    /** The expiry date is at most [SubscriptionUsageAlerts.EXPIRY_SOON_DAYS] days away. */
    EXPIRY_SOON,

    /** The expiry date is in the past. */
    EXPIRED,
}

/**
 * The flags that were up at the last check, persisted per subscription.
 *
 * [SubscriptionUsageAlertKind] is never persisted: only these three booleans are, so a later
 * change of the alert set does not invalidate what is stored.
 */
data class SubscriptionUsageAlertState(
    val trafficAlert: Boolean = false,
    val trafficDepleted: Boolean = false,
    val expiryAlert: Boolean = false,
)

/**
 * Decides which usage alerts a subscription deserves and shows them.
 *
 * The decision functions are pure and take `nowMillis` explicitly, so the JVM test asserts them
 * without Android or MMKV. Only [report] touches storage and the notification stack.
 *
 * An alert kind is shown when its flag rises from false to true, which is why the previous state is
 * read from [SettingsManager] first: an automatic daily refresh must not repeat the same alert, and
 * a panel resetting `used` for a new period lowers the flag on its own so the next episode notifies
 * again.
 */
object SubscriptionUsageAlerts {

    /**
     * Share of the quota at which the subscription counts as almost used up.
     *
     * Matches `SubscriptionInfoUiModel.TRAFFIC_WARNING_FRACTION`: a different number here than on
     * the subscription card reads as a bug.
     */
    const val TRAFFIC_ALERT_FRACTION = 0.90

    /** Days left before the expiry date that count as "expiring soon". */
    const val EXPIRY_SOON_DAYS = 3L

    private val EXPIRY_SOON_MILLIS = TimeUnit.DAYS.toMillis(EXPIRY_SOON_DAYS)

    private const val EXPIRY_DATE_PATTERN = "yyyy-MM-dd"

    /**
     * Returns the alerts the subscription qualifies for right now.
     *
     * `total == 0` means unlimited and `expire == 0` means no expiry; neither ever produces an
     * alert. Both traffic kinds are reported together once the quota is used up, because the
     * escalation also clears the warning notification.
     */
    fun evaluate(info: SubscriptionUsageInfo, nowMillis: Long): Set<SubscriptionUsageAlertKind> {
        val kinds = mutableSetOf<SubscriptionUsageAlertKind>()

        if (info.total > 0) {
            val used = info.used
            if (used >= info.total) {
                kinds.add(SubscriptionUsageAlertKind.TRAFFIC_DEPLETED)
            } else if (used.toDouble() / info.total.toDouble() >= TRAFFIC_ALERT_FRACTION) {
                kinds.add(SubscriptionUsageAlertKind.TRAFFIC_ALERT)
            }
        }

        if (info.expire > 0) {
            val remainingMillis = TimeUnit.SECONDS.toMillis(info.expire) - nowMillis
            if (remainingMillis <= 0L) {
                kinds.add(SubscriptionUsageAlertKind.EXPIRED)
            } else if (remainingMillis <= EXPIRY_SOON_MILLIS) {
                kinds.add(SubscriptionUsageAlertKind.EXPIRY_SOON)
            }
        }

        return kinds
    }

    /**
     * Drops the kinds the user switched off in the subscription update dialog.
     *
     * Both switches default to off, so a subscription that passes a threshold stays silent until
     * the user asks to be told: a notification is a message leaving the app, not something to
     * impose. Filtering here rather than inside [evaluate] keeps the decision pure and lets
     * [toState] record what the user was actually shown.
     *
     * @param kinds The kinds the current reading qualifies for.
     * @param trafficEnabled Whether traffic alerts are switched on.
     * @param expiryEnabled Whether expiry alerts are switched on.
     */
    fun filterEnabled(
        kinds: Set<SubscriptionUsageAlertKind>,
        trafficEnabled: Boolean,
        expiryEnabled: Boolean,
    ): Set<SubscriptionUsageAlertKind> {
        return kinds.filterTo(mutableSetOf()) { kind ->
            when (kind) {
                SubscriptionUsageAlertKind.TRAFFIC_ALERT,
                SubscriptionUsageAlertKind.TRAFFIC_DEPLETED -> trafficEnabled

                SubscriptionUsageAlertKind.EXPIRY_SOON,
                SubscriptionUsageAlertKind.EXPIRED -> expiryEnabled
            }
        }
    }

    /** Collapses the alert kinds into the three persistable flags. */
    fun toState(kinds: Set<SubscriptionUsageAlertKind>): SubscriptionUsageAlertState {
        return SubscriptionUsageAlertState(
            trafficAlert = SubscriptionUsageAlertKind.TRAFFIC_ALERT in kinds,
            trafficDepleted = SubscriptionUsageAlertKind.TRAFFIC_DEPLETED in kinds,
            expiryAlert = SubscriptionUsageAlertKind.EXPIRY_SOON in kinds
                || SubscriptionUsageAlertKind.EXPIRED in kinds,
        )
    }

    /**
     * Returns only the kinds whose flag rises from the previous state to the next one.
     *
     * The expiry flag covers both [SubscriptionUsageAlertKind.EXPIRY_SOON] and
     * [SubscriptionUsageAlertKind.EXPIRED]; which of them applies is decided by [evaluate] of the
     * current reading and passed in as [currentKinds], so an already expired subscription is not
     * reported as merely expiring soon.
     */
    fun newKinds(
        previous: SubscriptionUsageAlertState,
        next: SubscriptionUsageAlertState,
        currentKinds: Set<SubscriptionUsageAlertKind> = emptySet(),
    ): Set<SubscriptionUsageAlertKind> {
        val kinds = mutableSetOf<SubscriptionUsageAlertKind>()
        if (next.trafficAlert && !previous.trafficAlert) {
            kinds.add(SubscriptionUsageAlertKind.TRAFFIC_ALERT)
        }
        if (next.trafficDepleted && !previous.trafficDepleted) {
            kinds.add(SubscriptionUsageAlertKind.TRAFFIC_DEPLETED)
        }
        if (next.expiryAlert && !previous.expiryAlert) {
            if (SubscriptionUsageAlertKind.EXPIRED in currentKinds) {
                kinds.add(SubscriptionUsageAlertKind.EXPIRED)
            } else if (SubscriptionUsageAlertKind.EXPIRY_SOON in currentKinds) {
                kinds.add(SubscriptionUsageAlertKind.EXPIRY_SOON)
            }
        }
        return kinds
    }

    /**
     * Compares the stored alert state of one subscription with its freshly fetched usage and shows
     * a notification for every flag that just rose.
     *
     * A null [info] means the panel sent no account headers: nothing is decided and the stored
     * state is left untouched, so the next successful update still compares against the last real
     * reading.
     *
     * @param context Any context of the app process; the caller passes the application context.
     * @param subId The subscription GUID, used as the storage key and in logs.
     * @param subRemarks The displayed subscription name.
     * @param info The account info parsed from the subscription response headers.
     * @param nowMillis The current wall-clock time in milliseconds.
     */
    fun report(
        context: Context,
        subId: String,
        subRemarks: String,
        info: SubscriptionUsageInfo?,
        nowMillis: Long,
    ) {
        if (info == null || subId.isEmpty()) {
            return
        }
        try {
            val trafficEnabled = MmkvManager.decodeSettingsBool(
                AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, false
            )
            val expiryEnabled = MmkvManager.decodeSettingsBool(
                AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION, false
            )
            val currentKinds = filterEnabled(evaluate(info, nowMillis), trafficEnabled, expiryEnabled)
            val nextState = toState(currentKinds)
            val previousState = SettingsManager.readSubscriptionUsageAlertState(subId)
            val kinds = newKinds(previousState, nextState, currentKinds)
            if (kinds.isNotEmpty()) {
                notifyAlerts(context, subRemarks, kinds, info, nowMillis)
            }
            if (nextState != previousState) {
                SettingsManager.writeSubscriptionUsageAlertState(subId, nextState)
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Subscription usage alert failed for $subId", e)
        }
    }

    /**
     * Shows one notification per rising alert kind.
     *
     * Notifications go out on the [NotificationChannelType.SUBSCRIPTION_ALERT] channel, which is
     * created here with default importance: unlike the silent subscription-update channel, running
     * out of traffic is an event the user has to act on.
     */
    fun notifyAlerts(
        context: Context,
        subRemarks: String,
        kinds: Set<SubscriptionUsageAlertKind>,
        info: SubscriptionUsageInfo,
        nowMillis: Long,
    ) {
        if (kinds.isEmpty()) {
            return
        }
        if (!notificationPermissionGranted(context)) {
            LogUtil.w(AppConfig.TAG, "Subscription usage alert skipped: no notification permission")
            return
        }

        val localizedContext = AppLocaleManager.localizedContext(context)
        NotificationHelper.ensureNotificationChannel(
            context = localizedContext,
            channelId = NotificationChannelType.SUBSCRIPTION_ALERT.channelId,
            channelNameRes = NotificationChannelType.SUBSCRIPTION_ALERT.channelNameRes,
            importance = NotificationManagerCompat.IMPORTANCE_DEFAULT,
        )

        val title = localizedContext.getString(R.string.notification_subscription_alert_title)
        notifyKind(context, title, SubscriptionUsageAlertKind.TRAFFIC_ALERT, kinds, localizedContext, info, subRemarks, nowMillis)
        notifyKind(context, title, SubscriptionUsageAlertKind.TRAFFIC_DEPLETED, kinds, localizedContext, info, subRemarks, nowMillis)
        notifyKind(context, title, SubscriptionUsageAlertKind.EXPIRY_SOON, kinds, localizedContext, info, subRemarks, nowMillis)
        notifyKind(context, title, SubscriptionUsageAlertKind.EXPIRED, kinds, localizedContext, info, subRemarks, nowMillis)
    }

    private fun notifyKind(
        context: Context,
        title: String,
        kind: SubscriptionUsageAlertKind,
        kinds: Set<SubscriptionUsageAlertKind>,
        localizedContext: Context,
        info: SubscriptionUsageInfo,
        subRemarks: String,
        nowMillis: Long,
    ) {
        if (kind !in kinds) {
            return
        }
        val content = localizedContext.getString(
            kind.bodyRes(),
            subRemarks,
            kind.bodyArg(localizedContext, info, nowMillis),
        )
        // A subscription can be out of traffic and expired at the same time. Without the offset
        // both alerts share NotificationChannelType.SUBSCRIPTION_ALERT.notificationId and the
        // second would silently replace the first on the notification shade.
        NotificationHelper.notify(
            channelType = NotificationChannelType.SUBSCRIPTION_ALERT,
            context = localizedContext,
            title = title,
            content = content,
            idOffset = kind.ordinal,
        )
    }

    private fun SubscriptionUsageAlertKind.bodyRes(): Int = when (this) {
        SubscriptionUsageAlertKind.TRAFFIC_ALERT -> R.string.notification_subscription_traffic_alert
        SubscriptionUsageAlertKind.TRAFFIC_DEPLETED -> R.string.notification_subscription_traffic_depleted
        SubscriptionUsageAlertKind.EXPIRY_SOON -> R.string.notification_subscription_expiry_soon
        SubscriptionUsageAlertKind.EXPIRED -> R.string.notification_subscription_expired
    }

    private fun SubscriptionUsageAlertKind.bodyArg(
        localizedContext: Context,
        info: SubscriptionUsageInfo,
        nowMillis: Long,
    ): String = when (this) {
        SubscriptionUsageAlertKind.TRAFFIC_ALERT ->
            (info.total - info.used).coerceAtLeast(0L).toTrafficString()

        SubscriptionUsageAlertKind.TRAFFIC_DEPLETED -> localizedContext.getString(R.string.notification_subscription_alert_no_remain)
        SubscriptionUsageAlertKind.EXPIRY_SOON, SubscriptionUsageAlertKind.EXPIRED ->
            Utils.formatTimestamp(TimeUnit.SECONDS.toMillis(info.expire), EXPIRY_DATE_PATTERN)
    }

    private fun notificationPermissionGranted(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()
}
