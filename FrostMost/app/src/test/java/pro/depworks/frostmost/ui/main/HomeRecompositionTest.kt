package pro.depworks.frostmost.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The page is built again only for what it shows, and an animated colour is a matter of drawing alone. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class HomeRecompositionTest : HomeScreenTestCase() {
    @Test
    fun theProgressOfAServerCheckDoesNotBuildThePageAgain() {
        showHome()
        state.value = state.value.copy(isTesting = true, status = MainStatus.TestProgress("9 / 9"))
        compose.waitForIdle()
        val before = stackReads
        for (left in 8 downTo 1) {
            state.value = state.value.copy(status = MainStatus.TestProgress("$left / 9"))
            compose.waitForIdle()
        }
        assertEquals(before, stackReads)
    }

    @Test
    fun aColourTransitionDoesNotBuildThePageOnEveryFrame() {
        showHome()
        compose.mainClock.autoAdvance = false
        state.value = state.value.copy(isRunning = true, serverCheck = ServerCheck.OK)
        var built = 0
        repeat(FRAMES) {
            val before = stackReads
            compose.mainClock.advanceTimeByFrame()
            if (stackReads != before) built++
        }
        println("frames that built the page: $built of $FRAMES")
        assertTrue("$built of $FRAMES frames built the page", built <= 6)
    }

    private companion object {
        const val FRAMES = 60
    }
}
