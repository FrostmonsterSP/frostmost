package pro.depworks.frostmost.ui.main

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R

/** The menu of a phone: a page of the app itself, which holds every command and loses none in a small window. */
@Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
class HomeMenuTest : HomeScreenTestCase() {
    private val screens = menuModalGroups().flatMap { it.items }.mapNotNull { it.destination }

    private fun item(label: Int) = compose.onNode(hasText(text(label)) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun open() {
        showHome()
        compose.onNodeWithContentDescription(text(R.string.home_menu)).performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }

    @Test
    fun aPhoneShowsTheWholeMenuAtOnce() {
        open()
        compose.onNode(hasText(text(R.string.app_name)) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        item(R.string.home_update_all).assertIsDisplayed()
        item(R.string.home_menu_add).assertIsDisplayed()
        screens.forEach { item(it.menuLabelRes).assertIsDisplayed() }
    }

    @Test
    fun everyLineOpensItsScreen() {
        showHome()
        screens.forEach { screen ->
            compose.onNodeWithContentDescription(text(R.string.home_menu)).performClick()
            compose.mainClock.advanceTimeBy(1000)
            item(screen.menuLabelRes).performClick()
            compose.mainClock.advanceTimeBy(1000)
            compose.waitForIdle()
        }
        assertEquals(screens, opened)
    }

    @Test
    fun theTilesActAndCloseTheMenu() {
        open()
        item(R.string.home_update_all).performClick()
        compose.mainClock.advanceTimeBy(1000)
        assertTrue(actions.contains(MainAction.UpdateGroupSubscription("")))
        item(R.string.home_update_all).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h480dp-port-xhdpi", fontScale = 2f)
    fun aSmallWindowWithALargeFontScrollsToEveryCommandAndCutsNone() {
        open()
        (listOf(R.string.home_update_all, R.string.home_menu_add) + screens.map { it.menuLabelRes }).forEach { label ->
            val node = item(label).performScrollTo().assertIsDisplayed()
            assertTrue("${text(label)} has room for a finger", node.getUnclippedBoundsInRoot().run { bottom - top } >= 48.dp)
            val layouts = mutableListOf<TextLayoutResult>()
            node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action?.invoke(layouts)
            val broken = layouts.any { layout ->
                val shown = layout.layoutInput.text.text
                layout.didOverflowHeight || (1 until layout.lineCount).any { !shown[layout.getLineStart(it) - 1].isWhitespace() }
            }
            assertTrue("${text(label)} is cut or broken inside a word", layouts.isNotEmpty() && !broken)
        }
    }
}
