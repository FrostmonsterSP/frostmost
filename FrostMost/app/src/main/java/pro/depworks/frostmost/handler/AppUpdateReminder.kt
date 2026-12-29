package pro.depworks.frostmost.handler

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.multiprocess.RemoteWorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.CheckUpdateResult
import pro.depworks.frostmost.dto.ReleaseManifest
import pro.depworks.frostmost.enums.NotificationChannelType
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.helper.NotificationHelper
import pro.depworks.frostmost.receiver.AppUpdateDismissReceiver
import pro.depworks.frostmost.ui.checkupdate.CheckUpdateActivity
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** What came of a check the user asked for. [OFF]: the user turned the checks off, or a store updates this copy. */
enum class AppUpdateCheck { FOUND, LATEST, FAILED, OFF }

/**
 * Tells the user about a new release: a check together with the subscription in use, or a daily one, then the window
 * when the app is on the screen, or one notification per version when it is not. [UpdateCheckerManager] finds and downloads
 * releases; this object owns only what was found last and what the user answered, so a refusal in either place
 * counts in both.
 */
object AppUpdateReminder {
    private const val WORK_NAME = "app_update_check"
    private const val INTERVAL_HOURS = 24L
    private const val MAX_ATTEMPTS = 3
    /** Android holds back the broadcasts of an app in the background; such an app shows no window anyway. */
    private const val SCREEN_ANSWERS_MS = 3_000L
    private val REFUSAL_LASTS_MS = TimeUnit.DAYS.toMillis(7)

    /**
     * The version the user agreed to update to. Kept in memory only: it hides the window while the
     * download and the installer are open, and an update that was not finished is offered again on
     * the next launch.
     */
    @Volatile
    private var acceptedVersion: String? = null

    /** Whether the app looks for a new release by itself. The update screen checks whenever it is opened. */
    fun checksAutomatically(): Boolean = MmkvManager.decodeSettingsBool(AppConfig.PREF_APP_UPDATE_AUTO, true)

    fun setAutomaticCheck(context: Context, enabled: Boolean) {
        storeAutomaticCheck(enabled)
        if (!enabled) cancelNotification(context)
        schedule(context)
    }

    /** Whoever turns the check off is not reminded of what it has found before either. */
    internal fun storeAutomaticCheck(enabled: Boolean) {
        MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_AUTO, enabled)
        if (!enabled) MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_OFFER, "")
    }

    /** Keeps the existing schedule, so opening the app does not postpone the next check. */
    fun schedule(context: Context) {
        if (!checksAutomatically()) {
            RemoteWorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<CheckTask>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        RemoteWorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** The release to offer now, or null when there is none or the user has already answered. */
    fun pendingOffer(context: Context): AppUpdateOffer? = visibleOffer(
        offer = storedOffer(),
        source = InstallSourceResolver.resolve(context).kind,
        installed = ReleaseManifest(BuildConfig.VERSION_NAME, BuildConfig.BASE_VERSION_CODE, BuildConfig.COMMIT_TIME),
        dismissedVersion = MmkvManager.decodeSettingsString(AppConfig.PREF_APP_UPDATE_DISMISSED),
        dismissedAt = MmkvManager.decodeSettingsLong(AppConfig.PREF_APP_UPDATE_DISMISSED_AT, 0),
        now = System.currentTimeMillis(),
        acceptedVersion = acceptedVersion,
        includeUnstable = includeUnstable(),
    )

    internal fun storedOffer(): AppUpdateOffer? =
        MmkvManager.decodeSettingsString(AppConfig.PREF_APP_UPDATE_OFFER)
            ?.takeIf { it.isNotEmpty() }
            ?.let { JsonUtil.fromJsonSafe(it, AppUpdateOffer::class.java) }

    internal fun visibleOffer(
        offer: AppUpdateOffer?,
        source: UpdateSource,
        installed: ReleaseManifest,
        dismissedVersion: String?,
        dismissedAt: Long,
        now: Long,
        acceptedVersion: String?,
        includeUnstable: Boolean,
    ): AppUpdateOffer? = offer?.takeIf {
        val channel = UpdateCheckerManager.channelFor(installed.versionName, includeUnstable)
        // A refusal without a time comes from a build up to 1.0.2rc7 and has expired.
        val refused = it.version == dismissedVersion && now - dismissedAt in 0 until REFUSAL_LASTS_MS
        // The setting may have been turned off, or the update installed, since the check.
        !source.isStore &&
            (!it.isPreRelease || channel == UpdateCheckerManager.UpdateChannel.UNSTABLE) &&
            ReleaseChannel.isUpdate(it.versionCode, it.commitTime, installed.versionCode, installed.commitTime) &&
            !refused && it.version != acceptedVersion
    }

    /** The user refused [version]: neither the notification nor the window offers it for seven days. */
    fun dismiss(context: Context, version: String) {
        storeRefusal(version, System.currentTimeMillis())
        cancelNotification(context)
    }

    /** Forgets the notification that was shown, so one more comes when the refusal expires. */
    internal fun storeRefusal(version: String, now: Long) {
        MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_DISMISSED_AT, now)
        MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_DISMISSED, version)
        MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_NOTIFIED, "")
    }

    /** The user chose to update; the update screen takes over from here. */
    fun accept(context: Context) {
        pendingOffer(context)?.let { acceptedVersion = it.version }
        cancelNotification(context)
    }

    private fun cancelNotification(context: Context) =
        NotificationHelper.cancel(NotificationChannelType.APP_UPDATE, context)

    private fun includeUnstable(): Boolean =
        MmkvManager.decodeSettingsBool(AppConfig.PREF_CHECK_UPDATE_PRE_RELEASE, false)

    /** Looks for a release for the user who is updating the subscription; [pendingOffer] then tells what to show. */
    suspend fun checkNow(context: Context) {
        if (checksAutomatically()) store(UpdateCheckerManager.checkForUpdate(context, includeUnstable()))
    }

    /**
     * The check for a user who has just pressed "Update": a former answer about the release is void, so [pendingOffer]
     * has it again. It stays void until the next answer, or the window would vanish when the screen is turned.
     */
    suspend fun checkAsked(context: Context): AppUpdateCheck {
        if (!checksAutomatically() || InstallSourceResolver.resolve(context).kind.isStore) return AppUpdateCheck.OFF
        return ask({ checkNow(context) }, { pendingOffer(context) })
    }

    /** A release found before is offered even when [check] fails now. */
    internal suspend fun ask(check: suspend () -> Unit, offer: () -> AppUpdateOffer?): AppUpdateCheck {
        val failed = try {
            check()
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "App update check asked by the user failed", e)
            true
        }
        forgetAnswer()
        return when {
            offer() != null -> AppUpdateCheck.FOUND
            failed -> AppUpdateCheck.FAILED
            else -> AppUpdateCheck.LATEST
        }
    }

    internal fun forgetAnswer() {
        MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_DISMISSED, "")
        acceptedVersion = null
    }

    /** [checkAsked] for a screen that is not the home one: the window is told to look for the offer. */
    suspend fun checkAskedAndShow(context: Context): AppUpdateCheck = checkAsked(context).also {
        MessageHelper.sendMsg2UI(context, AppConfig.MSG_APP_UPDATE_FOUND, "")
    }

    /**
     * Part of the automatic update of the subscription [subId]: the one in use brings the check of the app with it.
     * A failure is left to the next update, because a retry would download the subscription again.
     */
    internal suspend fun checkWithSubscription(context: Context, subId: String) {
        if (!checksAutomatically() || subId != GroupSettings.activeGroupId()) return
        try {
            checkNow(context)
            notifyOnce(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "App update check with a subscription failed", e)
        }
    }

    /** The subscription in use updates by itself, so [checkWithSubscription] replaces the daily check. */
    internal fun subscriptionBringsCheck(): Boolean =
        SubscriptionStore.decodeSubscription(GroupSettings.activeGroupId())
            ?.let { it.enabled && it.autoUpdate && it.url.isNotBlank() } == true

    /** Stores the outcome of a check. A release that is no longer published is not offered either. */
    internal fun store(result: CheckUpdateResult) {
        val version = result.latestVersion?.takeIf { result.hasUpdate }
        val offer = version?.let {
            AppUpdateOffer(it, result.releaseNotes, result.isPreRelease, result.versionCode, result.commitTime)
        }
        MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_OFFER, offer?.let(JsonUtil::toJson).orEmpty())
    }

    /** One notification per version until it is refused: a check repeated the next day must not bring it back. */
    internal fun shouldNotify(offer: AppUpdateOffer?, notifiedVersion: String?): Boolean =
        offer != null && offer.version != notifiedVersion

    /** Whether the app is on the screen and shows the window there. This check may run in another process. */
    private suspend fun isShownInApp(context: Context): Boolean = withTimeoutOrNull(SCREEN_ANSWERS_MS) {
        suspendCancellableCoroutine { answer ->
            MessageHelper.sendMsg2UIForResult(context, AppConfig.MSG_APP_UPDATE_FOUND, "") {
                if (answer.isActive) answer.resume(it)
            }
        }
    } == true

    private suspend fun notifyOnce(context: Context) {
        val offer = pendingOffer(context)
        if (offer == null) {
            cancelNotification(context)
            return
        }
        // Not recorded as notified: an app closed without an answer still gets its notification.
        if (isShownInApp(context)) return
        val notified = MmkvManager.decodeSettingsString(AppConfig.PREF_APP_UPDATE_NOTIFIED)
        if (!shouldNotify(offer, notified)) return
        // Not recorded as shown, so the notification still comes once the user allows it.
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val localized = AppLocaleManager.localizedContext(context)
        NotificationHelper.ensureNotificationChannel(
            context = localized,
            channelId = NotificationChannelType.APP_UPDATE.channelId,
            channelNameRes = NotificationChannelType.APP_UPDATE.channelNameRes,
            importance = NotificationManagerCompat.IMPORTANCE_DEFAULT,
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val update = PendingIntent.getActivity(
            context,
            NotificationChannelType.APP_UPDATE.notificationId,
            CheckUpdateActivity.installIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags,
        )
        val dismiss = PendingIntent.getBroadcast(
            context,
            NotificationChannelType.APP_UPDATE.notificationId,
            AppUpdateDismissReceiver.intent(context, offer.version),
            flags,
        )
        NotificationHelper.notify(
            channelType = NotificationChannelType.APP_UPDATE,
            context = localized,
            title = localized.getString(R.string.update_available, offer.displayVersion),
            content = localized.getString(R.string.update_available_hint),
        ) {
            setContentIntent(update)
            setDeleteIntent(dismiss)
            setAutoCancel(true)
            setPriority(NotificationCompat.PRIORITY_DEFAULT)
            setCategory(NotificationCompat.CATEGORY_STATUS)
            addAction(0, localized.getString(R.string.update_now), update)
            addAction(0, localized.getString(R.string.update_not_now), dismiss)
        }
        MmkvManager.encodeSettings(AppConfig.PREF_APP_UPDATE_NOTIFIED, offer.version)
    }

    class CheckTask(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result = try {
            // Decided at every run, so a change of the server or of its subscription needs no new schedule.
            if (!checksAutomatically() || subscriptionBringsCheck()) return Result.success()
            checkNow(applicationContext)
            notifyOnce(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Daily app update check failed, attempt $runAttemptCount", e)
            // GitHub may stay unreachable; after a few attempts the next daily run takes over.
            if (runAttemptCount + 1 < MAX_ATTEMPTS) Result.retry() else Result.success()
        }
    }
}
