package pro.depworks.frostmost.ui.main

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID

/** The user edits "Manual" alone: what they add goes there, and the list of a subscription stays its provider's. */
class MainViewModelManualServersTest : MainViewModelTestCase() {
    private val link = "socks://bG9naW46cGFzcw==@192.0.2.1:1080#Own"

    @Test
    fun anAddedServerGoesToManualAndIsShownThere() = run(shown = "provider") { viewModel ->
        runBlocking {
            whenever(data.importBatchConfig(any(), any(), any())).thenReturn(1 to 0)
        }
        viewModel.onAction(MainAction.ApplyImport(link))
        testScheduler.advanceUntilIdle()

        runBlocking { verify(data).importBatchConfig(link, DEFAULT_SUBSCRIPTION_ID, true) }
        assertEquals(DEFAULT_SUBSCRIPTION_ID, viewModel.uiState.value.selectedGroupId)
    }

    private val listActions = listOf(
        MainAction.RemoveAllServers, MainAction.RemoveDuplicateServers, MainAction.RemoveInvalidServers, MainAction.SortByTestResults,
    )

    @Test
    fun theListOfASubscriptionIsNotChanged() = run(shown = "provider") { viewModel ->
        (listActions + MainAction.RemoveServer("theirs")).forEach { viewModel.onAction(it) }
        testScheduler.advanceUntilIdle()

        verify(data, never()).removeServer(any())
        verify(data, never()).removeInvalidServerByGuid(any())
        verify(data, never()).sortByTestResultsForSub(any())
    }

    @Test
    fun theListOfManualIs() = run(shown = DEFAULT_SUBSCRIPTION_ID) { viewModel ->
        (listActions + MainAction.RemoveServer("own")).forEach {
            viewModel.onAction(it)
            testScheduler.advanceUntilIdle()
        }
        // With all of them, and the one asked for.
        verify(data, times(2)).removeServer("own")
        verify(data).removeInvalidServerByGuid("own")
        verify(data).sortByTestResultsForSub(eq(DEFAULT_SUBSCRIPTION_ID))
    }
}
