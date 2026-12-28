package pro.depworks.frostmost.ui.main

import android.util.Log
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import org.mockito.kotlin.wheneverBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.handler.AppUpdateCheck
import pro.depworks.frostmost.ui.compose.AppSnackbarManager

/** "Update" of the card and "Update all subscriptions" look for a new version of the app too. */
class MainViewModelUpdateCheckTest : MainViewModelTestCase() {
    private val offer = AppUpdateOffer("1.3")

    private fun prepare() {
        whenever(data.getSubscriptionItem("provider")).thenReturn(SubscriptionItem(remarks = "Provider", url = "https://x.y/z"))
        whenever(data.updateConfigViaSub(any())).thenReturn(SubscriptionUpdateResult(configCount = 1, successCount = 1))
    }

    private fun answers(check: AppUpdateCheck) = wheneverBlocking { data.checkAppUpdate() }.thenReturn(check)

    /** The messages the screen shows after [actions]. */
    private fun TestScope.messages(viewModel: MainViewModel, vararg actions: MainAction): List<String> {
        val shown = mutableListOf<String>()
        val screen = launch { AppSnackbarManager.messages.collect { shown += it.message.toString() } }
        testScheduler.runCurrent()
        actions.forEach {
            viewModel.onAction(it)
            testScheduler.advanceUntilIdle()
        }
        screen.cancel()
        return shown
    }

    @Test
    fun anUpdateOfASubscriptionOffersTheNewVersion() = run("provider") { viewModel ->
        prepare()
        answers(AppUpdateCheck.FOUND)
        whenever(data.pendingAppUpdate()).thenReturn(offer)
        for (action in listOf(MainAction.UpdateCard("provider"), MainAction.UpdateAllSubscriptions)) {
            clearInvocations(data)
            viewModel.onAction(action)
            testScheduler.advanceUntilIdle()
            verifyBlocking(data) { checkAppUpdate() }
            assertEquals(offer, viewModel.uiState.value.appUpdate)
        }
    }

    /** The button of the card has told about the subscription, so the message is about the app alone. */
    @Test
    fun theCardSaysThatTheAppIsUpToDate() = run("provider") { viewModel ->
        prepare()
        answers(AppUpdateCheck.LATEST)
        assertEquals(
            listOf("${R.string.update_notice_app_latest}"),
            messages(viewModel, MainAction.UpdateCard("provider")),
        )
    }

    @Test
    fun aFoundVersionHasNoMessage() = run("provider") { viewModel ->
        prepare()
        answers(AppUpdateCheck.FOUND)
        assertEquals(emptyList<String>(), messages(viewModel, MainAction.UpdateCard("provider")))
    }

    @Test
    fun theUpdateOfAllIsToldInOneMessage() = run("provider") { viewModel ->
        prepare()
        answers(AppUpdateCheck.FAILED)
        assertEquals(
            listOf("${R.string.update_notice_one_done}\n${R.string.update_notice_app_failed}"),
            messages(viewModel, MainAction.UpdateAllSubscriptions),
        )
        assertNull(viewModel.uiState.value.updateIssue)
    }

    /** "Manual" and a subscription that is turned off are not asked; one failure does not stop the others. */
    @Test
    fun theUpdateOfAllTakesTheShownSubscriptionLast() = run("provider") { viewModel ->
        prepare()
        fun group(id: String, on: Boolean = true) =
            SubscriptionCache(id, SubscriptionItem(remarks = id, url = "https://$id.y/z", enabled = on))
        val groups = listOf(
            group("provider"), group("broken"), group("off", on = false), group("other"),
            SubscriptionCache(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default")),
        )
        whenever(data.getSubscriptions()).thenReturn(groups)
        groups.forEach { whenever(data.getSubscriptionItem(it.guid)).thenReturn(it.subscription) }
        val asked = mutableListOf<String>()
        whenever(data.updateConfigViaSub(any())).thenAnswer {
            val id = it.getArgument<SubscriptionCache>(0).guid
            asked += id
            if (id == "broken") SubscriptionUpdateResult(failureCount = 1, failure = SubscriptionFailure.DOWNLOAD)
            else SubscriptionUpdateResult(configCount = 1, successCount = 1)
        }
        assertEquals(listOf("${R.string.update_notice_some_done}"), messages(viewModel, MainAction.UpdateAllSubscriptions))
        assertEquals(listOf("broken", "other", "provider"), asked)
        assertEquals("broken", viewModel.uiState.value.updateIssue?.groupId)
        assertNull(viewModel.uiState.value.updateProgress)
    }

    @Test
    fun aSubscriptionDeletedDuringItsUpdateShowsNoFailure() = run("provider") { viewModel ->
        prepare()
        whenever(data.getSubscriptionItem("provider"))
            .thenReturn(SubscriptionItem(remarks = "Provider", url = "https://x.y/z"), null)
        whenever(data.updateConfigViaSub(any())).thenReturn(SubscriptionUpdateResult(skipCount = 1))
        viewModel.onAction(MainAction.UpdateCard("provider"))
        testScheduler.advanceUntilIdle()
        verifyBlocking(data) { updateConfigViaSub(any()) }
        assertNull(viewModel.uiState.value.updateIssue)
    }

    @Test
    fun anUpdateFromTheServersWindowIsTold() = run("provider") { viewModel ->
        prepare()
        whenever(data.updateConfigViaSub(any())).thenThrow(IllegalStateException("synthetic"))
        mockStatic(Log::class.java).use {
            assertEquals(
                listOf("${R.string.update_notice_one_failed}"),
                messages(viewModel, MainAction.UpdateSubscriptions),
            )
        }
        assertEquals("provider", viewModel.uiState.value.updateIssue?.groupId)
    }
}
