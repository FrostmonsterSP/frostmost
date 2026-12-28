package pro.depworks.frostmost.ui.main

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppUpdateOffer

/** A release found while the app is open is offered in a window under the top bar, like the message of a provider. */
@Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
class HomeAppUpdateTest : HomeScreenTestCase() {
    private val offer = AppUpdateOffer("1.3", "Что нового")
    private val title get() = compose.activity.getString(R.string.update_available, "1.3")

    private fun find() {
        state.value = state.value.copy(appUpdate = offer)
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }

    private fun isShown() = compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theWindowComesOutFromUnderTheTopBarAndIsAnswered() {
        showHome()
        val bar = compose.onNodeWithContentDescription(text(R.string.home_announce_title)).fetchSemanticsNode().boundsInRoot.bottom
        find()
        assertTrue(compose.onNodeWithText(title).fetchSemanticsNode().boundsInRoot.top >= bar)
        compose.onNodeWithText(offer.notes!!).assertExists()

        // "Update" of the page under the window has the same name.
        compose.onNode(hasText(text(R.string.update_now)) and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText(text(R.string.update_not_now)).performClick()
        assertEquals(listOf(MainAction.StartAppUpdate, MainAction.DismissAppUpdate("1.3")), actions)
        state.value = state.value.copy(appUpdate = null)
        compose.waitForIdle()
        assertEquals(false, isShown())
    }

    @Test
    fun itWaitsForAWindowTheUserOpened() {
        showHome()
        press(R.string.home_rules)
        find()
        assertEquals(false, isShown())
        compose.onNodeWithContentDescription(text(R.string.action_close)).performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        assertTrue(isShown())
    }
}
