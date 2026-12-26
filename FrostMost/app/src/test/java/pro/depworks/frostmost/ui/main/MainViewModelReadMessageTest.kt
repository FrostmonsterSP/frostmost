package pro.depworks.frostmost.ui.main

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo

/** Closing the provider's message and opening it behind the "i" are the same action. */
class MainViewModelReadMessageTest {
    @Test
    fun aClosedMessageIsStoredForItsOwnSubscriptionOnly() = check("a") { data, state ->
        assertEquals(listOf("text".hashCode(), null, null), state.groups.map { it.readAnnounceHash })
        verify(data).rememberReadAnnounce("a", "text".hashCode())
    }

    @Test
    fun aSubscriptionWithoutAMessageStoresNothing() = check("silent") { data, state ->
        assertEquals(listOf(null, null, null), state.groups.map { it.readAnnounceHash })
        verify(data, never()).rememberReadAnnounce(any(), any())
    }

    // ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun check(groupId: String, verify: (MainDataSource, MainUiState) -> Unit) = runTest {
        fun subscription(id: String, text: String?) = SubscriptionCache(
            id, SubscriptionItem(remarks = id, url = "https://x.y/$id", usageInfo = SubscriptionUsageInfo(announce = text)),
        )
        val data = mock<MainDataSource>()
        whenever(data.mainServiceEvent).thenReturn(emptyFlow())
        whenever(data.getSelectedSubscriptionId()).thenReturn("a")
        whenever(data.getString(any())).thenReturn("")
        whenever(data.getSubscriptions())
            .thenReturn(listOf(subscription("a", "text"), subscription("b", "text"), subscription("silent", null)))
        val app = mock<FrostMostApplication>()
        val localized = mock<Context>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            mockStatic(ContextCompat::class.java).use { compat ->
                compat.`when`<Context> { ContextCompat.getContextForLanguage(app) }.thenReturn(localized)
                val viewModel = MainViewModel(app, data, dispatcher)
                try {
                    viewModel.onAction(MainAction.RefreshGroups)
                    testScheduler.runCurrent()
                    assertEquals(3, viewModel.uiState.value.groups.size)
                    viewModel.onAction(MainAction.ReadMessage(groupId))
                    testScheduler.runCurrent()
                    verify(data, viewModel.uiState.value)
                } finally {
                    viewModel.viewModelScope.cancel()
                    testScheduler.runCurrent()
                }
            }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
