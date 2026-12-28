package pro.depworks.frostmost.ui.main

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.GroupMapItem

/** The page is pulled down like a page of a browser. */
@Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
class HomePullToUpdateTest : HomeScreenTestCase() {
    private fun picture() =
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.home_card_vpn, text(R.string.home_server_none)))
    private fun card() =
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.home_card_vpn, "Мой провайдер"))
    private fun spinners() =
        compose.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).fetchSemanticsNodes().size

    private fun pull(dp: Int, node: androidx.compose.ui.test.SemanticsNodeInteraction = picture()) {
        node.performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, dp * density / 20)) }
            up()
        }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }

    /** The drag starts on a button that turns the VPN on: it must not be pressed. */
    @Test
    fun aLongPullUpdatesAllSubscriptionsAndNothingElse() {
        showHome()
        pull(300)
        pull(300, card())
        assertEquals(List(2) { MainAction.UpdateAllSubscriptions }, actions)
    }

    @Test
    fun aShortPullDoesNothing() {
        showHome()
        pull(60)
        assertEquals(emptyList<MainAction>(), actions)
    }

    @Test
    fun nothingOnThePageMoves() {
        showHome()
        fun places() = listOf(picture(), card()).map { it.fetchSemanticsNode().boundsInRoot }
        val before = places()
        picture().performTouchInput { down(center); repeat(20) { moveBy(Offset(0f, 30f)) } }
        assertEquals(before, places())
        picture().performTouchInput { cancel() }
    }

    @Test
    fun theUpdateOfAllIsShownByTheMarkAndTheButton() {
        showHome()
        assertEquals(0, spinners())
        compose.mainClock.autoAdvance = false
        state.value = state.value.copy(updateProgress = UpdateProgress(ALL_SUBSCRIPTIONS_ID, done = false))
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(1, spinners())
        compose.onNodeWithText(text(R.string.home_action_updating)).assertExists()
        state.value = state.value.copy(updateProgress = UpdateProgress(ALL_SUBSCRIPTIONS_ID, done = true))
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(0, spinners())
        compose.onNodeWithText(text(R.string.home_action_updated)).assertExists()
    }

    @Test
    fun manualServersAloneHaveNothingToUpdate() {
        showHome()
        state.value = state.value.copy(groups = listOf(GroupMapItem("g1", "Ручные")), subscriptionUrls = emptyMap())
        compose.waitForIdle()
        pull(300, compose.onNodeWithText(text(R.string.app_name)))
        assertEquals(emptyList<MainAction>(), actions)
    }
}
