package pro.depworks.frostmost.ui.main

import android.content.Context
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.RETURNS_MOCKS
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType

/** The user edits "Manual" alone: what they add goes there, and the list of a subscription stays its provider's. */
// ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelManualServersTest {
    private val data = mock<MainDataSource>()
    private val link = "socks://bG9naW46cGFzcw==@192.0.2.1:1080#Own"

    private fun run(shown: String, check: TestScope.(MainViewModel) -> Unit) = runTest {
        whenever(data.mainServiceEvent).thenReturn(emptyFlow())
        whenever(data.getSelectedSubscriptionId()).thenReturn(shown)
        whenever(data.getString(any())).thenReturn("")
        whenever(data.getString(any(), any())).thenReturn("")
        whenever(data.getSubscriptions()).thenReturn(
            listOf(
                SubscriptionCache("provider", SubscriptionItem(remarks = "Provider", url = "https://x.y/z")),
                SubscriptionCache(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Default")),
            ),
        )
        mapOf("provider" to listOf("first", "theirs"), DEFAULT_SUBSCRIPTION_ID to listOf("selected", "own")).forEach { (group, guids) ->
            whenever(data.getServerGuidList(group)).thenReturn(guids)
            guids.forEach {
                whenever(data.decodeServerConfig(it))
                    .thenReturn(ProfileItem(configType = EConfigType.SOCKS, subscriptionId = group, remarks = it, server = "$it.test"))
            }
        }
        val app = mock<FrostMostApplication>()
        val localized = mock<Context>()
        whenever(localized.getString(any())).thenReturn("")
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            // A message asks for the main thread and a toast, which the JVM does not have.
            mockStatic(Looper::class.java).use {
                mockStatic(Toast::class.java, RETURNS_MOCKS).use {
                    mockStatic(ContextCompat::class.java).use { compat ->
                        compat.`when`<Context> { ContextCompat.getContextForLanguage(app) }.thenReturn(localized)
                        val viewModel = MainViewModel(app, data, dispatcher)
                        try {
                            testScheduler.advanceUntilIdle()
                            check(viewModel)
                        } finally {
                            viewModel.viewModelScope.cancel()
                            testScheduler.runCurrent()
                        }
                    }
                }
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun anAddedServerGoesToManualAndIsShownThere() = run(shown = "provider") { viewModel ->
        kotlinx.coroutines.runBlocking {
            whenever(data.importBatchConfig(any(), any(), any())).thenReturn(1 to 0)
        }
        viewModel.onAction(MainAction.ApplyImport(link))
        testScheduler.advanceUntilIdle()

        kotlinx.coroutines.runBlocking { verify(data).importBatchConfig(link, DEFAULT_SUBSCRIPTION_ID, true) }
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
