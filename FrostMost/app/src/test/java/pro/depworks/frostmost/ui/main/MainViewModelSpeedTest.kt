package pro.depworks.frostmost.ui.main

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.ConnectionSpeed

class MainViewModelSpeedTest {
    private val sample = ConnectionSpeed(uplinkBytesPerSecond = 1, downlinkBytesPerSecond = 2, startedAtElapsedMillis = 3)

    @Test
    fun aVisibleScreenAsksForTheSpeedAgainAfterEveryStart() = withViewModel { viewModel, dataSource, send ->
        viewModel.onAction(MainAction.WatchSpeed(visible = true))
        verify(dataSource, times(1)).sendMsg2Service(AppConfig.MSG_SPEED_WATCH, "")
        send(MainServiceEvent.StateRunning)
        verify(dataSource, times(2)).sendMsg2Service(AppConfig.MSG_SPEED_WATCH, "")
    }

    @Test
    fun aHiddenScreenStopsAskingForTheSpeed() = withViewModel { viewModel, dataSource, send ->
        viewModel.onAction(MainAction.WatchSpeed(visible = false))
        verify(dataSource).sendMsg2Service(AppConfig.MSG_SPEED_UNWATCH, "")
        send(MainServiceEvent.StateRunning)
        verify(dataSource, never()).sendMsg2Service(AppConfig.MSG_SPEED_WATCH, "")
    }

    @Test
    fun theSpeedLivesAsLongAsTheConnection() = withViewModel { viewModel, _, send ->
        assertNull(viewModel.speed.value)
        send(MainServiceEvent.Speed(sample))
        assertNull(viewModel.speed.value)
        send(MainServiceEvent.StateRunning)
        send(MainServiceEvent.Speed(sample))
        assertEquals(2L, viewModel.speed.value?.downlink)
        send(MainServiceEvent.StateStopSuccess)
        assertNull(viewModel.speed.value)
    }

    // ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withViewModel(check: (MainViewModel, MainDataSource, send: (MainServiceEvent) -> Unit) -> Unit) = runTest {
        val dataSource = mock<MainDataSource>()
        val events = Channel<MainServiceEvent>(Channel.UNLIMITED)
        whenever(dataSource.mainServiceEvent).thenReturn(events.receiveAsFlow())
        whenever(dataSource.getSelectedSubscriptionId()).thenReturn("")
        val app = mock<FrostMostApplication>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            mockStatic(ContextCompat::class.java).use { compat ->
                compat.`when`<Context> { ContextCompat.getContextForLanguage(app) }.thenReturn(mock<Context>())
                val viewModel = MainViewModel(app, dataSource, dispatcher)
                try {
                    testScheduler.runCurrent()
                    check(viewModel, dataSource) { event ->
                        events.trySend(event)
                        testScheduler.runCurrent()
                    }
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
