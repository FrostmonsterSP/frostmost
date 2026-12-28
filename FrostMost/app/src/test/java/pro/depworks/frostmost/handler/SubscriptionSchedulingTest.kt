package pro.depworks.frostmost.handler

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkerParameters
import androidx.work.multiprocess.RemoteWorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.util.JsonUtil

class SubscriptionSchedulingTest : MmkvStorageTestCase() {
    private val context = mock<Context>()
    private val scheduler = mock<RemoteWorkManager>()

    private fun withScheduler(block: () -> Unit) {
        mockStatic(Log::class.java).use {
            mockStatic(RemoteWorkManager::class.java).use { remote ->
                remote.`when`<RemoteWorkManager> { RemoteWorkManager.getInstance(context) }.thenReturn(scheduler)
                block()
            }
        }
    }

    @Test
    fun manualRefreshReplacesPendingRetriesWithOneDelayedDownload() = withScheduler {
        settingsValues[AppConfig.PREF_SPLIT_APP_LIST_URL] = "https://example.org/apps"
        SubscriptionUpdater.scheduleManualLists(context, manualRefresh = true)
        val request = argumentCaptor<PeriodicWorkRequest>()
        verify(scheduler).enqueueUniquePeriodicWork(
            eq("split_app_list"), eq(ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE), request.capture(),
        )
        assertEquals(7_200_000L, request.firstValue.workSpec.initialDelay)
    }

    @Test
    fun startupKeepsTheScheduleAndDelaysANewBypassDownloadForOnePeriod() = withScheduler {
        settingsValues[AppConfig.PREF_SPLIT_APP_LIST_URL] = "https://example.org/apps"
        SubscriptionUpdater.sync(context)
        val request = argumentCaptor<PeriodicWorkRequest>()
        verify(scheduler).enqueueUniquePeriodicWork(
            eq("split_app_list"), eq(ExistingPeriodicWorkPolicy.KEEP), request.capture(),
        )
        val spec = request.firstValue.workSpec
        assertEquals(7_200_000L, spec.intervalDuration)
        assertEquals(7_200_000L, spec.initialDelay)
        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
    }

    @Test
    fun malformedStoredAddressCancelsExistingPeriodicDownloads() = withScheduler {
        settingsValues[AppConfig.PREF_SPLIT_APP_LIST_URL] = "https://"
        SubscriptionUpdater.sync(context)
        verify(scheduler).cancelUniqueWork("split_app_list")
    }

    @Test
    fun clearingSubscriptionAddressCancelsItsOldTimer() = withScheduler {
        subValues["group"] = JsonUtil.toJson(SubscriptionItem(url = ""))
        SubscriptionUpdater.syncOne(context, "group")
        verify(scheduler).cancelUniqueWork("subscription_updater_group")
    }

    private fun runSubscriptionWorker() {
        val params = mock<WorkerParameters>()
        whenever(params.inputData).thenReturn(workDataOf("subId" to "group"))
        mockConstruction(Intent::class.java).use {
            mockConstruction(ComponentName::class.java).use {
                runBlocking { SubscriptionUpdater.UpdateTask(context, params).doWork() }
            }
        }
    }

    @Test
    fun dispatchLeavesTheRunningPeriodicJobAndLastSuccessAlone() = withScheduler {
        val subscription = SubscriptionItem(url = "https://example.org/sub", lastUpdated = 123L)
        subValues["group"] = JsonUtil.toJson(subscription)
        runSubscriptionWorker()
        verify(context).startService(any())
        verifyNoInteractions(scheduler)
        assertEquals(123L, SubscriptionStore.decodeSubscription("group")?.lastUpdated)
    }

    @Test
    fun staleWorkDoesNotStartTheSubscriptionService() = withScheduler {
        val subscription = SubscriptionItem(url = "https://example.org/sub")
        runSubscriptionWorker()
        val stale = listOf(
            subscription.copy(enabled = false),
            subscription.copy(autoUpdate = false),
            subscription.copy(url = ""),
        )
        for (item in stale) {
            subValues["group"] = JsonUtil.toJson(item)
            runSubscriptionWorker()
        }
        verify(context, never()).startService(any())
    }
}
