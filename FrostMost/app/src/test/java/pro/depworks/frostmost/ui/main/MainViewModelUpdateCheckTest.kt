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
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.dto.entities.SubscriptionItem

/** "Update" of the card and "Update all subscriptions" look for a new version of the app too. */
class MainViewModelUpdateCheckTest : MainViewModelTestCase() {
    private val offer = AppUpdateOffer("1.3")

    private fun prepare() {
        whenever(data.getSubscriptionItem("provider")).thenReturn(SubscriptionItem(remarks = "Provider", url = "https://x.y/z"))
        whenever(data.updateConfigViaSub(any())).thenReturn(SubscriptionUpdateResult(configCount = 1, successCount = 1))
        whenever(data.updateConfigViaSubAll()).thenReturn(SubscriptionUpdateResult())
    }

    @Test
    fun anUpdateOfASubscriptionOffersTheNewVersion() = run("provider") { viewModel ->
        prepare()
        whenever(data.pendingAppUpdate()).thenReturn(offer)
        for (action in listOf(MainAction.UpdateCard("provider"), MainAction.UpdateGroupSubscription(""))) {
            clearInvocations(data)
            viewModel.onAction(action)
            testScheduler.advanceUntilIdle()
            verifyBlocking(data) { checkAppUpdate() }
            assertEquals(offer, viewModel.uiState.value.appUpdate)
        }
    }

    /** The subscription is updated all the same, and nothing speaks of an error. */
    @Test
    fun aFailedCheckChangesNothing() = run("provider") { viewModel ->
        prepare()
        wheneverBlocking { data.checkAppUpdate() }.thenThrow(IllegalStateException("synthetic"))
        mockStatic(Log::class.java).use {
            viewModel.onAction(MainAction.UpdateCard("provider"))
            testScheduler.advanceUntilIdle()
        }
        assertNull(viewModel.uiState.value.appUpdate)
        assertNull(viewModel.uiState.value.updateIssue)
    }
}
