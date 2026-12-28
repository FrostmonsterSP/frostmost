package pro.depworks.frostmost.ui.main

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Before
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import pro.depworks.frostmost.handler.InMemoryStorage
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
    /** The groups the rule editor was asked for. */
    protected val ownRules = mutableListOf<String>()
    /** The groups the screens of rules and apps were opened for. */
    protected val openedFor = mutableListOf<String>()
    protected val actions = mutableListOf<MainAction>()
    protected lateinit var state: MutableStateFlow<MainUiState>
    /** How often the page was built: it reads the open screens every time. */
    protected var stackReads = 0
        private set

    /** The chosen picture is read once for the process, by whichever test comes first. */
    @Before
    fun storage() = InMemoryStorage.install()

    protected fun showHome(settings: HomeGroupSettings? = null) {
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
        state = MainViewModel::class.java.getDeclaredField("_uiState")
            .apply { isAccessible = true }.get(viewModel) as MutableStateFlow<MainUiState>
        compose.setContent {
            val snackbar = AppSnackbarController(remember { SnackbarHostState() }, rememberCoroutineScope())
            CompositionLocalProvider(LocalAppSnackbar provides snackbar) {
                MaterialTheme {
                    val saved = rememberSaveableStateHolder()
                    val stack = remember {
                        val screens = mutableStateOf<List<Intent>>(emptyList())
                        object : MutableState<List<Intent>> by screens {
                            override var value: List<Intent>
                                get() = screens.value.also { stackReads++ }
                                set(new) { screens.value = new }
                        }
                    }
                    HomeScreen(
                        remember { FrostNavigator(mock(), SectionStores(), stack, saved) {} },
                        viewModel, { actions += it }, { opened += it }, {}, { screen, group -> opened += screen; openedFor += group }, { ownRules += it },
                    )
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
            groupSettings = if (settings == null) emptyMap() else mapOf("g1" to settings),
        )
        compose.waitForIdle()
    }

    /** Below the fold of a low window the button is scrolled to first, as a finger would. */
    protected fun press(label: Int) {
        val button = compose.onNode(hasText(text(label)) and hasClickAction())
        runCatching { button.performScrollTo() }
        button.performClick()
        compose.waitForIdle()
    }
}
