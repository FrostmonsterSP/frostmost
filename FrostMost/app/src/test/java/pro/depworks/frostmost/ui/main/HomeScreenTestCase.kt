package pro.depworks.frostmost.ui.main

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.dto.GroupMapItem
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import pro.depworks.frostmost.ui.ComposeTestCase
import pro.depworks.frostmost.ui.compose.AppSnackbarController
import pro.depworks.frostmost.ui.compose.LocalAppSnackbar

/** The home screen with one subscription, on a data source that has no storage behind it. */
abstract class HomeScreenTestCase : ComposeTestCase() {
    protected val message = "Плановые работы в ночь на 25 декабря: возможны обрывы связи. ".repeat(12).trim()

    /** The screens the page asked for, in order. */
    protected val opened = mutableListOf<MainDestination>()
    protected var ownRules = 0

    protected fun showHome() {
        val data = mock<MainDataSource>()
        whenever(data.mainServiceEvent).thenReturn(emptyFlow())
        whenever(data.getSelectedSubscriptionId()).thenReturn("g1")
        val app = mock<FrostMostApplication>()
        val viewModel = mockStatic(ContextCompat::class.java).use { compat ->
            compat.`when`<Context> { ContextCompat.getContextForLanguage(app) }.thenReturn(mock<Context>())
            MainViewModel(app, data)
        }
        // The first load ends on background threads and would replace the state of the test.
        repeat(10) {
            Thread.sleep(50)
            shadowOf(Looper.getMainLooper()).idle()
        }
        val usage = SubscriptionUsageInfo(
            download = 13_314_398_617,
            total = 107_374_182_400,
            expire = 1_800_000_000,
            announce = message,
        )
        // The state is loaded from the storage, which the JVM does not have, so the test puts it in place.
        @Suppress("UNCHECKED_CAST")
        val state = MainViewModel::class.java.getDeclaredField("_uiState")
            .apply { isAccessible = true }.get(viewModel) as MutableStateFlow<MainUiState>
        compose.setContent {
            val snackbar = AppSnackbarController(remember { SnackbarHostState() }, rememberCoroutineScope())
            CompositionLocalProvider(LocalAppSnackbar provides snackbar) {
                MaterialTheme {
                    val saved = rememberSaveableStateHolder()
                    val stack = remember { mutableStateOf<List<Intent>>(emptyList()) }
                    HomeScreen(remember { FrostNavigator(mock(), SectionStores(), stack, saved) {} }, viewModel, {}, { opened += it }, {}, { ownRules++ })
                }
            }
        }
        compose.waitForIdle()
        state.value = MainUiState(
            groups = listOf(GroupMapItem("g1", "Мой провайдер", usageInfo = usage)),
            subscriptionUrls = mapOf("g1" to "https://a.example/c"),
            selectedGroupId = "g1",
            selectedGuid = "s1",
            serverCount = 4,
        )
        compose.waitForIdle()
    }
}
