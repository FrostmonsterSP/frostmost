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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.GroupMapItem
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import pro.depworks.frostmost.ui.ComposeTestCase
import pro.depworks.frostmost.ui.compose.AppSnackbarController
import pro.depworks.frostmost.ui.compose.LocalAppSnackbar

/**
 * The provider's message is a window over the page. It was once a block of the page and pushed the picture down, so the
 * whole page is compared here, node by node.
 */
class HomeMessageWindowTest : ComposeTestCase() {
    private val message = "Плановые работы в ночь на 25 декабря: возможны обрывы связи. ".repeat(12).trim()

    @Test
    @Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
    fun phoneUpright() = messageLeavesThePageAlone()

    @Test
    @Config(qualifiers = "ru-w800dp-h360dp-land-xhdpi")
    fun phoneOnItsSide() = messageLeavesThePageAlone()

    @Test
    @Config(qualifiers = "ru-w1200dp-h800dp-land-hdpi")
    fun tablet() = messageLeavesThePageAlone()

    private fun messageLeavesThePageAlone() {
        showHome()
        val before = pageBounds()
        val bell = compose.onNodeWithContentDescription(text(R.string.home_announce_title))
        val barBottom = bell.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("the page is drawn", before.size > 5)

        bell.performClick()
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).assertCountEquals(2)
        compose.onNodeWithText(message).assertExists()
        assertEquals(before, pageBounds())
        val close = compose.onNodeWithContentDescription(text(R.string.action_close))
        assertTrue("under the top bar", close.fetchSemanticsNode().boundsInRoot.top >= barBottom)

        close.performClick()
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).assertCountEquals(1)
        assertEquals(before, pageBounds())
    }

    private fun pageBounds(): Map<Int, Rect> = buildMap {
        fun visit(node: SemanticsNode) {
            put(node.id, node.boundsInRoot)
            node.children.forEach(::visit)
        }
        visit(compose.onAllNodes(isRoot())[0].fetchSemanticsNode())
    }

    private fun showHome() {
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
                    HomeScreen(remember { FrostNavigator(mock(), SectionStores(), stack, saved) {} }, viewModel, {}, {}, {})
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
