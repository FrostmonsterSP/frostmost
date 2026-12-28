package pro.depworks.frostmost.handler

import android.content.Context
import android.util.Log
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.multiprocess.RemoteWorkManager
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.CheckUpdateResult
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.util.JsonUtil

/**
 * When the app looks for its own update. A check begins with the question who installed the app, which fails here, so a
 * check that was made is seen by the package manager it asked for and by the retry of the daily one.
 */
class AppUpdateScheduleTest : MmkvStorageTestCase() {
    private val context = mock<Context>()
    private val subscription = SubscriptionItem(url = "https://example.org/sub", autoUpdate = true)

    @BeforeEach
    fun keepBooleans() {
        whenever(context.applicationContext).thenReturn(context)
        whenever(settings.encode(any<String>(), any<Boolean>())).thenAnswer {
            settingsValues[it.getArgument(0)] = it.getArgument<Boolean>(1).toString()
            true
        }
        whenever(settings.decodeBool(any(), any())).thenAnswer {
            settingsValues[it.getArgument<String>(0)]?.toBoolean() ?: it.getArgument<Boolean>(1)
        }
    }

    /** The selected server is one of the subscription "used", which is stored as [item]. */
    private fun use(item: SubscriptionItem) {
        subValues["used"] = JsonUtil.toJson(item)
        mainValues["SELECTED_SERVER"] = "server"
        profileValues["server"] = JsonUtil.toJson(ProfileItem(configType = EConfigType.SOCKS, subscriptionId = "used"))
        assertEquals("used", GroupSettings.activeGroupId())
    }

    private fun daily(): Result = mockStatic(Log::class.java).use {
        runBlocking { AppUpdateReminder.CheckTask(context, mock<WorkerParameters>()).doWork() }
    }

    private fun withSubscription(id: String) = mockStatic(Log::class.java).use {
        runBlocking { AppUpdateReminder.checkWithSubscription(context, id) }
    }

    @Test
    fun theCheckIsOnUntilTurnedOffAndThenForgetsItsOffer() {
        assertTrue(AppUpdateReminder.checksAutomatically())
        AppUpdateReminder.store(CheckUpdateResult(true, "1.0.2", versionCode = 768, commitTime = 4_000))
        AppUpdateReminder.storeAutomaticCheck(true)
        assertEquals("1.0.2", AppUpdateReminder.storedOffer()?.version)

        AppUpdateReminder.storeAutomaticCheck(false)
        assertFalse(AppUpdateReminder.checksAutomatically())
        assertNull(AppUpdateReminder.storedOffer())
    }

    @Test
    fun turnedOffNothingIsScheduledOrChecked() {
        use(subscription)
        AppUpdateReminder.storeAutomaticCheck(false)
        val scheduler = mock<RemoteWorkManager>()
        mockStatic(RemoteWorkManager::class.java).use { remote ->
            remote.`when`<RemoteWorkManager> { RemoteWorkManager.getInstance(context) }.thenReturn(scheduler)
            AppUpdateReminder.schedule(context)
        }
        verify(scheduler).cancelUniqueWork("app_update_check")
        verify(scheduler, never()).enqueueUniquePeriodicWork(any(), any(), any())

        withSubscription("used")
        runBlocking { AppUpdateReminder.checkNow(context) }
        subValues["used"] = JsonUtil.toJson(subscription.copy(autoUpdate = false))
        assertEquals(Result.success(), daily())
        verify(context, never()).packageManager
    }

    @Test
    fun theSubscriptionInUseBringsTheCheckInsteadOfTheDailyOne() {
        use(subscription)
        assertEquals(Result.success(), daily())
        withSubscription("another")
        verify(context, never()).packageManager

        withSubscription("used")
        verify(context, atLeastOnce()).packageManager
    }

    @Test
    fun withoutItsAutomaticUpdateTheDailyCheckRemains() {
        for (item in listOf(subscription.copy(autoUpdate = false), subscription.copy(enabled = false), subscription.copy(url = ""))) {
            use(item)
            assertEquals(Result.retry(), daily())
        }
        mainValues.clear()
        assertEquals(Result.retry(), daily())
    }
}
