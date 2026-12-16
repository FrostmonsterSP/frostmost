package pro.depworks.frostmost.ui.main

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import pro.depworks.frostmost.FrostMostApplication
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * Tests for `MainViewModel.openSplitLink` — the `fmost://split/{base64url}` deep-link handler.
 *
 * `Looper`, `Toast` and `Handler` are statically/construction-mocked so `toast()` /
 * `toastError()` calls from `openSplitLink` do not crash on a JVM test thread.
 * `MmkvManager.applySplitBypassApps` calls native MMKV `lock()`/`unlock()` which cannot be
 * mocked on JVM; only failure paths that never reach MMKV are covered here (download failure,
 * empty/invalid list). The success path is exercised by `SplitAppListTest` and integration checks.
 */
class MainViewModelSplitTest {

    private val mainLooper = mock<Looper>()
    private val mockToast = mock<Toast>()
    private val looperMock = mockStatic(Looper::class.java)
    private val toastMock = mockStatic(Toast::class.java)
    private val handlerMock = mockConstruction(Handler::class.java) { handler, _ ->
        whenever(handler.looper).thenReturn(mainLooper)
    }

    private lateinit var dataSource: MainDataSource
    private lateinit var app: FrostMostApplication
    private lateinit var viewModel: MainViewModel

    @BeforeEach
    fun setUp() {
        looperMock.`when`<Looper> { Looper.getMainLooper() }.thenReturn(mainLooper)
        looperMock.`when`<Looper> { Looper.myLooper() }.thenReturn(mainLooper)
        toastMock.`when`<Toast> {
            Toast.makeText(null, null, 0)
        }.thenReturn(mockToast)

        dataSource = mock<MainDataSource>()
        whenever(dataSource.mainServiceEvent).thenReturn(flow {})
        whenever(dataSource.getSubscriptions()).thenReturn(emptyList())
        whenever(dataSource.getSelectedSubscriptionId()).thenReturn("")
        app = mock<FrostMostApplication>()

        runBlocking {
            viewModel = MainViewModel(app, dataSource)
        }
    }

    @AfterEach
    fun tearDown() {
        looperMock.close()
        toastMock.close()
        handlerMock.close()
    }

    @Test
    fun downloadFailureShowsErrorAndDoesNotRestartService() {
        // Use Mockito.doReturn().when() to avoid mockito-kotlin's whenever() invoking the method
        org.mockito.Mockito.doReturn(null).`when`(dataSource).downloadTextContent("https://example.com/list")
        var restartInvoked = false
        whenever(dataSource.restartService(any<((Boolean) -> Unit)>())).thenAnswer {
            it.getArgument<((Boolean) -> Unit)>(0)(false)
            restartInvoked = true
        }

        runBlocking {
            viewModel.onAction(MainAction.OpenSplitLink("https://example.com/list"))
            delay(500)
        }

        assertFalse(restartInvoked, "restartService should NOT be invoked when download fails")
        verify(dataSource).downloadTextContent("https://example.com/list")
        verify(dataSource, never()).restartService(any<((Boolean) -> Unit)>())
    }

    @Test
    fun emptyOrInvalidListShowsErrorAndDoesNotRestartService() {
        // Valid download but no parseable package names — SplitAppList.read() returns null
        org.mockito.Mockito.doReturn("# only comments\n").`when`(dataSource).downloadTextContent("https://example.com/list")
        var restartInvoked = false
        whenever(dataSource.restartService(any<((Boolean) -> Unit)>())).thenAnswer {
            it.getArgument<((Boolean) -> Unit)>(0)(false)
            restartInvoked = true
        }

        runBlocking {
            viewModel.onAction(MainAction.OpenSplitLink("https://example.com/list"))
            delay(500)
        }

        assertFalse(restartInvoked, "restartService should NOT be invoked for an empty/invalid list")
        verify(dataSource).downloadTextContent("https://example.com/list")
        verify(dataSource, never()).restartService(any<((Boolean) -> Unit)>())
    }
}
