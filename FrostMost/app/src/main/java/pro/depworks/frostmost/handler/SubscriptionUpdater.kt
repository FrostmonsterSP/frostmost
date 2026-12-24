package pro.depworks.frostmost.handler

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.multiprocess.RemoteWorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.SubscriptionUpdateMessage
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.core.LauncherManager
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.util.HttpUtil
import pro.depworks.frostmost.util.LogUtil
import java.util.concurrent.TimeUnit

object SubscriptionUpdater {

    // -------------------------------------------------------------------------
    // Public API — the only methods external callers should ever use
    // -------------------------------------------------------------------------

    /**
     * Sync all subscription tasks with current settings.
     *
     * Startup/boot callers should use the default mode so existing periodic work is kept.
     * Use forceReschedule=true only when the next run time needs to be recalculated from
     * the latest persisted subscription state (for example after a manual refresh).
     * Call from: MainActivity.onCreate(), BootReceiver.onReceive().
     */
    fun sync(
        context: Context = FrostMostApplication.application,
        forceReschedule: Boolean = false
    ) {
        val existingWorkPolicy =
            if (forceReschedule) {
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }

        MmkvManager.decodeSubscriptions()
            .filter { it.subscription.autoUpdate && it.subscription.url.isNotEmpty() }
            .forEach { sub ->
                scheduleOne(
                    context = context,
                    subId = sub.guid,
                    existingWorkPolicy = existingWorkPolicy
                )
            }
        scheduleSplitApps(context)
        LogUtil.i(
            AppConfig.TAG,
            "SubscriptionUpdater: sync complete forceReschedule=$forceReschedule"
        )
    }

    /**
     * Sync a single subscription's task.
     * Call from: SubEditActivity after saving, after a manual update (to reset the timer).
     */
    fun syncOne(context: Context = FrostMostApplication.application, subId: String) {
        scheduleOne(
            context = context,
            subId = subId,
            existingWorkPolicy = ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
        )
    }

    /**
     * Cancel the auto-update task for a single subscription.
     * Call from: when a subscription is deleted.
     */
    fun cancelOne(context: Context = FrostMostApplication.application, subId: String) {
        RemoteWorkManager.getInstance(context)
            .cancelUniqueWork(taskName(subId))
    }

    // -------------------------------------------------------------------------
    // Internal scheduling logic
    // -------------------------------------------------------------------------

    private fun taskName(subId: String) = "${AppConfig.SUBSCRIPTION_UPDATE_TASK_NAME}_$subId"

    private const val SPLIT_INTERVAL_MINUTES = 120L
    private const val SPLIT_WORK_NAME = "split_app_list"

    private fun splitListUrl(): String? =
        MmkvManager.decodeSettingsString(AppConfig.PREF_SPLIT_APP_LIST_URL)
            ?.takeIf { it.startsWith("https://") && it.toHttpUrlOrNull() != null }

    internal fun scheduleSplitApps(context: Context, manualRefresh: Boolean = false) {
        val manager = RemoteWorkManager.getInstance(context)
        if (splitListUrl() == null) {
            manager.cancelUniqueWork(SPLIT_WORK_NAME)
            return
        }
        // The settings screen does the first download itself. Replace pending retries
        // on explicit refresh only, so opening the app never postpones a scheduled run.
        val policy = if (manualRefresh) {
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }
        val request = PeriodicWorkRequestBuilder<SplitAppListTask>(SPLIT_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setInitialDelay(SPLIT_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(SPLIT_WORK_NAME, policy, request)
    }

    class SplitAppListTask(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val url = splitListUrl() ?: return Result.success()
            return try {
                val content = withContext(Dispatchers.IO) {
                    HttpUtil.getUrlContent(UrlContentRequest(url = url, timeout = 15000), httpsOnly = true)
                }
                val fetched = SplitAppList.classifyPeriodic(content)
                currentCoroutineContext().ensureActive()
                if (splitListUrl() != url) return Result.success()
                val packages = when (fetched) {
                    SplitAppList.PeriodicFetch.Unavailable -> return Result.retry()
                    SplitAppList.PeriodicFetch.Rejected -> {
                        LogUtil.w(AppConfig.TAG, "Split app list periodic update: list rejected, keeping the applied selection")
                        return Result.success()
                    }
                    is SplitAppList.PeriodicFetch.Valid -> fetched.packages
                }
                if (MmkvManager.decodeSettingsStringSet(AppConfig.PREF_PER_APP_PROXY_SET)?.toSet() == packages &&
                    MmkvManager.decodeSettingsBool(AppConfig.PREF_PER_APP_PROXY) &&
                    MmkvManager.decodeSettingsBool(AppConfig.PREF_BYPASS_APPS)) return Result.success()
                if (!MmkvManager.applySplitBypassApps(packages)) return Result.retry()
                LauncherManager.restartService(applicationContext)
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Split app list periodic update failed", e)
                Result.retry()
            }
        }
    }

    private fun scheduleOne(
        context: Context,
        subId: String,
        existingWorkPolicy: ExistingPeriodicWorkPolicy
    ) {
        val subItem = MmkvManager.decodeSubscription(subId) ?: return
        if (!subItem.autoUpdate || subItem.url.isBlank()) {
            cancelOne(context, subId)
            LogUtil.d(AppConfig.TAG, "SubscriptionUpdater: cancelled task for group $subId")
            return
        }

        val intervalMinutes = maxOf(
            AppConfig.SUBSCRIPTION_MIN_INTERVAL_MINUTES,
            subItem.updateInterval
        )

        // Base initial delay on the last successful update time persisted in subscription.
        val lastUpdated = subItem.lastUpdated
        val intervalMillis = intervalMinutes * 60 * 1000L
        val now = System.currentTimeMillis()
        var initialDelayMillis = if (lastUpdated <= 0L) {
            0L
        } else {
            maxOf(0L, lastUpdated + intervalMillis - now)
        }

        // Add a small floor to initial delay to prevent rapid rescheduling loops.
        if (existingWorkPolicy == ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE && initialDelayMillis < 5000L) {
            initialDelayMillis = 5000L
        }

        val request = PeriodicWorkRequestBuilder<UpdateTask>(intervalMinutes, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInputData(workDataOf(KEY_SUB_ID to subId))
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .addTag(AppConfig.SUBSCRIPTION_UPDATE_TASK_NAME)
            .build()

        RemoteWorkManager.getInstance(context).enqueueUniquePeriodicWork(
            taskName(subId),
            existingWorkPolicy,
            request
        )

        LogUtil.i(
            AppConfig.TAG,
            "SubscriptionUpdater: scheduled group $subId interval=${intervalMinutes}min " +
                    "initialDelay=${initialDelayMillis / 1000}s policy=$existingWorkPolicy"
        )
    }

    // -------------------------------------------------------------------------
    // Worker
    // -------------------------------------------------------------------------

    private const val KEY_SUB_ID = "subId"

    // WorkManager persists fully qualified names. Jobs kept across an upgrade may
    // still reference the previous package, including before the first UI launch.
    internal object WorkerFactory : androidx.work.WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters
        ): CoroutineWorker? = when {
            workerClassName.endsWith(".handler.SubscriptionUpdater\$UpdateTask") ->
                UpdateTask(appContext, workerParameters)
            workerClassName.endsWith(".handler.SubscriptionUpdater\$SplitAppListTask") ->
                SplitAppListTask(appContext, workerParameters)
            workerClassName.endsWith(".handler.AppUpdateReminder\$CheckTask") ->
                AppUpdateReminder.CheckTask(appContext, workerParameters)
            else -> null
        }
    }

    class UpdateTask(context: Context, params: WorkerParameters) :
        CoroutineWorker(context, params) {

        override suspend fun doWork(): Result {
            val subId = inputData.getString(KEY_SUB_ID)

            if (subId.isNullOrEmpty()) {
                LogUtil.w(AppConfig.TAG, "SubscriptionUpdater: missing subId in worker input")
                return Result.success()
            }

            // WorkManager owns the next period. Replacing this job here cancels
            // the running worker. ProfileConfigManager records successful updates.
            val subscription = MmkvManager.decodeSubscription(subId) ?: return Result.success()
            if (!subscription.enabled || !subscription.autoUpdate || subscription.url.isBlank()) {
                return Result.success()
            }

            currentCoroutineContext().ensureActive()
            LogUtil.i(AppConfig.TAG, "SubscriptionUpdater update starting via Service: $subId")
            MessageHelper.sendMsg2SubscriptionService(
                applicationContext,
                SubscriptionUpdateMessage(AppConfig.MSG_SUB_UPDATE_START, true, listOf(subId))
            )

            return Result.success()
        }
    }
}
