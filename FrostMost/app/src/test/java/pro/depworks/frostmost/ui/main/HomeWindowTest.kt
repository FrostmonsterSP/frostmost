package pro.depworks.frostmost.ui.main

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.ui.compose.FrostWindowClass
import pro.depworks.frostmost.ui.compose.frostWindowClass
import pro.depworks.frostmost.ui.settings.settingsColumns

class HomeWindowTest {
    @Test
    fun windowControlsNavigationAndHomeLayout() {
        assertEquals(FrostWindowClass.Compact, frostWindowClass(599.dp))
        assertEquals(FrostWindowClass.Medium, frostWindowClass(600.dp))
        assertEquals(FrostWindowClass.Medium, frostWindowClass(839.dp))
        assertEquals(FrostWindowClass.Expanded, frostWindowClass(840.dp))
    }

    @Test
    fun onlyAPhoneHeldUprightKeepsTheBlocksAtTheBottom() {
        fun atBottom(width: Int, height: Int) = homeBlocksAtBottom(width.dp, height.dp)
        assertTrue(atBottom(360, 592))
        assertTrue(atBottom(411, 891))
        assertTrue(atBottom(599, 960))
        // A phone on its side, the smallest included.
        assertFalse(atBottom(568, 320))
        assertFalse(atBottom(640, 360))
        assertFalse(atBottom(891, 411))
        // A television, and a tablet either way up.
        assertFalse(atBottom(960, 540))
        assertFalse(atBottom(1200, 800))
        assertFalse(atBottom(600, 960))
        assertFalse(atBottom(800, 1280))
    }

    @Test
    fun onlyAWideWindowTooLowForTheColumnPutsTheBlocksBesideTheCard() {
        assertTrue(homeBesideCard(wide = true, columnHeight = 401, pageHeight = 400))
        assertFalse(homeBesideCard(wide = true, columnHeight = 400, pageHeight = 400))
        // Not measured yet.
        assertFalse(homeBesideCard(wide = true, columnHeight = 0, pageHeight = 400))
        // An upright window scrolls instead.
        assertFalse(homeBesideCard(wide = false, columnHeight = 900, pageHeight = 400))
    }

    @Test
    fun theCardStandsBesideTheBlocksOnlyWhereBothHaveRoom() {
        assertTrue(homeHasTwoHalves(480.dp))
        assertFalse(homeHasTwoHalves(360.dp))
    }

    @Test
    fun aPageTooTallForTheWindowShrinksUntilItFits() {
        assertEquals(1f, homeShrink(current = 1f, neededHeight = 400, pageHeight = 400))
        assertEquals(0.885f, homeShrink(current = 1f, neededHeight = 500, pageHeight = 400), 0.001f)
        // A second pass goes on from the scale of the first.
        assertTrue(homeShrink(current = 0.784f, neededHeight = 401, pageHeight = 400) < 0.784f)
        assertEquals(0.784f, homeShrink(current = 0.784f, neededHeight = 399, pageHeight = 400))
        // Not measured yet.
        assertEquals(1f, homeShrink(current = 1f, neededHeight = 500, pageHeight = 0))
    }

    @Test
    fun theRowsAreCompactOnlyInAPageThatWouldScroll() {
        assertTrue(homeRowsCompact(neededHeight = 401, pageHeight = 400))
        assertFalse(homeRowsCompact(neededHeight = 400, pageHeight = 400))
    }

    @Test
    fun providerMessageIsShownOnlyWhole() {
        assertTrue(providerMessageFits(messageHeight = 200, gap = 10, freeHeight = 210))
        assertFalse(providerMessageFits(messageHeight = 200, gap = 10, freeHeight = 209))
        assertFalse(providerMessageFits(messageHeight = 1, gap = 0, freeHeight = 0))
    }

    @Test
    fun gapsShrinkWithTheRoomForThem() {
        assertEquals(0f, homeTightness(900.dp, fontScale = 1f))
        assertEquals(0f, homeTightness(760.dp, fontScale = 1f))
        assertEquals(0.5f, homeTightness(680.dp, fontScale = 1f), 0.001f)
        assertEquals(1f, homeTightness(600.dp, fontScale = 1f))
        assertEquals(1f, homeTightness(360.dp, fontScale = 1f))
        assertEquals(1f, homeTightness(900.dp, fontScale = 1.5f))
    }

    @Test
    fun settingsUseActualInnerWidth() {
        assertEquals(1, settingsColumns(735.dp))
        assertEquals(2, settingsColumns(736.dp))
    }
}
