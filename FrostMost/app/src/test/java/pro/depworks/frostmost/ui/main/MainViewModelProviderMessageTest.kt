package pro.depworks.frostmost.ui.main

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo

/** A background update runs in another process: the open screen has to be told to read the message again. */
class MainViewModelProviderMessageTest {
    // ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aChangedMessageReachesTheOpenScreen() = runTest {
        fun subscriptions(text: String) = listOf(
            SubscriptionCache("a", SubscriptionItem(remarks = "a", url = "https://x.y/a", usageInfo = SubscriptionUsageInfo(announce = text))),
        )
        val events = MutableSharedFlow<MainServiceEvent>()
        val data = mock<MainDataSource>()
        whenever(data.mainServiceEvent).thenReturn(events)
        whenever(data.getSelectedSubscriptionId()).thenReturn("a")
        whenever(data.getString(any())).thenReturn("")
        whenever(data.getSubscriptions()).thenReturn(subscriptions("old"))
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
                    whenever(data.getSubscriptions()).thenReturn(subscriptions("new"))
                    events.emit(MainServiceEvent.ProviderMessageChanged)
                    testScheduler.runCurrent()
                    assertEquals(listOf("new"), viewModel.uiState.value.groups.map { it.usageInfo?.announce })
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
