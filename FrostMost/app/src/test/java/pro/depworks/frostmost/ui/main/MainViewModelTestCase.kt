package pro.depworks.frostmost.ui.main

import android.content.Context
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.mockito.Mockito.RETURNS_MOCKS
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.anyVararg
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType

/** The real view model over a mocked data source: one subscription and "Manual", two servers in each. */
// ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
@OptIn(ExperimentalCoroutinesApi::class)
abstract class MainViewModelTestCase {
    protected val data = mock<MainDataSource>()
    private val events = MutableSharedFlow<MainServiceEvent>()

    /** The service tells that it runs, as it does when the screen opens over a running VPN. */
    protected fun TestScope.serviceRuns() {
        launch { events.emit(MainServiceEvent.StateRunning) }
        testScheduler.advanceUntilIdle()
    }

    protected fun run(shown: String, check: TestScope.(MainViewModel) -> Unit) = runTest {
        whenever(data.mainServiceEvent).thenReturn(events)
        whenever(data.getSelectedSubscriptionId()).thenReturn(shown)
        whenever(data.getString(any())).thenReturn("")
        whenever(data.getString(any(), anyVararg())).thenReturn("")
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
}
