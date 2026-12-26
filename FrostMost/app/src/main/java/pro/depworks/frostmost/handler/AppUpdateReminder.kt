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
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.CheckUpdateResult
import pro.depworks.frostmost.dto.ReleaseManifest
import pro.depworks.frostmost.enums.NotificationChannelType
import pro.depworks.frostmost.helper.NotificationHelper
import pro.depworks.frostmost.receiver.AppUpdateDismissReceiver
import pro.depworks.frostmost.ui.checkupdate.CheckUpdateActivity
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import java.util.concurrent.TimeUnit

/**
 * Tells the user about a new release: a daily check, one notification per version and the window on
 * the home screen. [UpdateCheckerManager] finds and downloads releases; this object owns only what
 * was found last and what the user answered, so a refusal in either place counts in both.
 */
object AppUpdateReminder {
    private const val WORK_NAME = "app_update_check"
    private const val INTERVAL_HOURS = 24L
    private const val MAX_ATTEMPTS = 3
    private val REFUSAL_LASTS_MS = TimeUnit.DAYS.toMillis(7)

    /**
     * The version the user agreed to update to. Kept in memory only: it hides the window while the
     * download and the installer are open, and an update that was not finished is offered again on
     * the next launch.
     */
    @Volatile
    private var acceptedVersion: String? = null

    /** Keeps the existing schedule, so opening the app does not postpone the next check. */
    fun schedule(context: Context) {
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

    private fun notifyOnce(context: Context) {
        val offer = pendingOffer(context)
        if (offer == null) {
            cancelNotification(context)
            return
        }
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
            store(UpdateCheckerManager.checkForUpdate(applicationContext, includeUnstable()))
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
