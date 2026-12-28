package pro.depworks.frostmost.ui.compose

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource.Companion.UserInput
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The large title folds before the content scrolls down and comes back only at the top of the content. */
class FrostHeadTest {
    private val head = FrostHead().apply { range = 100f }

    private fun down(by: Float) = head.onPreScroll(Offset(0f, -by), UserInput).y
    private fun up(left: Float) = head.onPostScroll(Offset.Zero, Offset(0f, left), UserInput).y

    @Test
    fun scrollingDownFoldsTheTitleFirstAndLeavesTheRestToTheContent() {
        assertEquals(-60f, down(60f))
        assertEquals(0.6f, head.share)
        assertEquals(-40f, down(60f))
        assertEquals(1f, head.share)
        assertEquals(0f, down(60f))
    }

    @Test
    fun scrollingUpBelongsToTheContentUntilItsTop() {
        down(100f)
        assertEquals(0f, head.onPreScroll(Offset(0f, 30f), UserInput).y)
        assertEquals(30f, up(30f))
        assertEquals(0.7f, head.share)
        assertEquals(70f, up(500f))
        assertEquals(0f, head.share)
    }

    @Test
    fun theKeyboardTakesThePlaceOfTheTitleWithoutAScroll() {
        assertEquals(0, head.hidden(imeShare = 0f))
        assertEquals(100, head.hidden(imeShare = 1f))
        down(40f)
        assertEquals(40, head.hidden(imeShare = 0.1f))
    }

    @Test
    fun aBarWithoutALargeTitleTakesNothingFromTheScroll() {
        head.range = 0f
        assertEquals(0f, down(60f))
        assertEquals(0f, up(60f))
        assertEquals(1f, head.share)
    }
}
