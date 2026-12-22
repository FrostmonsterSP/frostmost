package pro.depworks.frostmost.ui.main

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.AppSnackbarManager
import pro.depworks.frostmost.ui.compose.AppSnackbarMessage
import pro.depworks.frostmost.ui.compose.ToastType
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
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

class MainViewModelSplitTest {
    @Test
    fun downloadFailureShowsErrorAndDoesNotRestartService() = checkRejectedList(null)

    @Test
    fun emptyOrInvalidListShowsErrorAndDoesNotRestartService() = checkRejectedList("# only comments\n")

    // ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun checkRejectedList(content: String?) = runTest {
        val url = "https://example.com/list"
        val dataSource = mock<MainDataSource>()
        whenever(dataSource.mainServiceEvent).thenReturn(emptyFlow())
        whenever(dataSource.getSelectedSubscriptionId()).thenReturn("")
        whenever(dataSource.downloadTextContent(url)).thenReturn(content)
        val app = mock<FrostMostApplication>()
        val localized = mock<Context>()
        whenever(localized.getString(R.string.home_split_failed)).thenReturn("split failed")
        val messages = mutableListOf<AppSnackbarMessage>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            AppSnackbarManager.messages.collect { messages += it }
        }

        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            mockStatic(ContextCompat::class.java).use { compat ->
                compat.`when`<Context> { ContextCompat.getContextForLanguage(app) }.thenReturn(localized)
                val viewModel = MainViewModel(app, dataSource, dispatcher)
                try {
                    viewModel.onAction(MainAction.OpenSplitLink(url))
                    testScheduler.runCurrent()
                    assertEquals(listOf(AppSnackbarMessage("split failed", ToastType.ERROR)), messages)
                    verify(dataSource).downloadTextContent(url)
                    verify(dataSource, never()).restartService(any())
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
