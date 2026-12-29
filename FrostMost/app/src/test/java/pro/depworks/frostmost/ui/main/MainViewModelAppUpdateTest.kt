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
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.AppUpdateOffer

class MainViewModelAppUpdateTest {
    private val offer = AppUpdateOffer("1.0.2")
    private val events = Channel<MainServiceEvent>(Channel.UNLIMITED)

    @Test
    fun theOfferIsReadWhenTheAppComesToTheForeground() = withViewModel { viewModel, dataSource, settle ->
        assertNull(viewModel.uiState.value.appUpdate)
        viewModel.onAction(MainAction.RefreshAppUpdate)
        settle()
        assertEquals(offer, viewModel.uiState.value.appUpdate)

        // The notification was dismissed meanwhile, so the next entry shows nothing.
        whenever(dataSource.pendingAppUpdate()).thenReturn(null)
        viewModel.onAction(MainAction.RefreshAppUpdate)
        settle()
        assertNull(viewModel.uiState.value.appUpdate)
    }

    /** The check runs in the background while the app is open; its notification does not come then. */
    @Test
    fun aReleaseFoundWhileTheAppIsOpenIsOfferedAtOnce() = withViewModel { viewModel, dataSource, settle ->
        viewModel.onAction(MainAction.Visible(true))
        verify(dataSource).setVisible(true)
        assertNull(viewModel.uiState.value.appUpdate)
        events.trySend(MainServiceEvent.AppUpdateFound)
        settle()
        assertEquals(offer, viewModel.uiState.value.appUpdate)
        viewModel.onAction(MainAction.Visible(false))
        verify(dataSource).setVisible(false)
    }

    @Test
    fun aRefusalClosesTheWindowAndIsStored() = withViewModel { viewModel, dataSource, settle ->
        viewModel.onAction(MainAction.RefreshAppUpdate)
        settle()
        viewModel.onAction(MainAction.DismissAppUpdate(offer.version))
        assertNull(viewModel.uiState.value.appUpdate)
        settle()
        verify(dataSource).dismissAppUpdate(offer.version)
    }

    @Test
    fun startingTheUpdateIsNotARefusal() = withViewModel { viewModel, dataSource, settle ->
        viewModel.onAction(MainAction.RefreshAppUpdate)
        settle()
        viewModel.onAction(MainAction.StartAppUpdate)
        settle()
        assertNull(viewModel.uiState.value.appUpdate)
        verify(dataSource, never()).dismissAppUpdate(any())
    }

    // ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withViewModel(check: (MainViewModel, MainDataSource, settle: () -> Unit) -> Unit) = runTest {
        val dataSource = mock<MainDataSource>()
        whenever(dataSource.mainServiceEvent).thenReturn(events.receiveAsFlow())
        whenever(dataSource.getSelectedSubscriptionId()).thenReturn("")
        whenever(dataSource.pendingAppUpdate()).thenReturn(offer)
        val app = mock<FrostMostApplication>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            mockStatic(ContextCompat::class.java).use { compat ->
                compat.`when`<Context> { ContextCompat.getContextForLanguage(app) }.thenReturn(mock<Context>())
                val viewModel = MainViewModel(app, dataSource, dispatcher)
                try {
                    check(viewModel, dataSource) { testScheduler.runCurrent() }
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
