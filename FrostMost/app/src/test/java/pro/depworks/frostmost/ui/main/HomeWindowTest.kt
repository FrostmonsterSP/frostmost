package pro.depworks.frostmost.ui.main

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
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
    fun addIsWrittenOutOnlyInAWideWindowWithNormalText() {
        for (upright in listOf(320, 360, 411, 600)) assertFalse(homeAddIsLabelled(upright.dp, 1f))
        // On its side: a small screen and large text are narrow too.
        assertFalse(homeAddIsLabelled(640.dp, 1f))
        assertFalse(homeAddIsLabelled(843.dp, 1.3f))
        assertTrue(homeAddIsLabelled(843.dp, 1f))
        assertTrue(homeAddIsLabelled(960.dp, 1f))
        assertTrue(homeAddIsLabelled(1280.dp, 1.3f))
    }

    @Test
    fun onlyAWideWindowTooLowForTheColumnAndThePicturePutsTheBlocksBesideTheCard() {
        fun beside(wide: Boolean, column: Int) = homeBesideCard(wide, column, pictureRoom = 112, pageHeight = 400)
        assertTrue(beside(wide = true, column = 289))
        assertFalse(beside(wide = true, column = 288))
        // Not measured yet.
        assertFalse(beside(wide = true, column = 0))
        // An upright window gives up other things instead.
        assertFalse(beside(wide = false, column = 900))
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
    fun thingsGiveWayInTheirOrderUntilOnlyTheScaleIsLeft() {
        val steps = generateSequence(HomeFit()) { it.next(rowsTight = true, cardTight = true) }.toList()
        assertEquals(
            listOf(
                HomeFit(),
                HomeFit(rowsLow = true),
                HomeFit(rowsLow = true, card = HomeCardSqueeze.CONFIGURE),
                HomeFit(rowsLow = true, card = HomeCardSqueeze.FIGURE),
                HomeFit(rowsLow = true, card = HomeCardSqueeze.FIGURE, bareActions = true),
            ),
            steps,
        )
    }

    @Test
    fun onlyTheTightHalfGivesWay() {
        assertEquals(HomeFit(card = HomeCardSqueeze.CONFIGURE), HomeFit().next(rowsTight = false, cardTight = true))
        val rows = HomeFit().next(rowsTight = true, cardTight = false)
        assertEquals(HomeFit(rowsLow = true), rows)
        assertNull(rows!!.next(rowsTight = true, cardTight = false))
        // The actions stand under the card, so they give way with it.
        val card = HomeFit(card = HomeCardSqueeze.FIGURE).next(rowsTight = false, cardTight = true)
        assertEquals(HomeFit(card = HomeCardSqueeze.FIGURE, bareActions = true), card)
        assertNull(card!!.next(rowsTight = false, cardTight = true))
    }

    @Test
    fun thePictureTakesTheFreePlaceUpToItsShareOfThePage() {
        assertEquals(0.dp, homePictureHeight(39.dp, page = 640.dp))
        assertEquals(36.dp, homePictureHeight(40.dp, page = 360.dp))
        assertEquals(190.dp, homePictureHeight(200.dp, page = 640.dp))
        assertEquals(260.dp, homePictureHeight(500.dp, page = 640.dp))
        assertEquals(380.dp, homePictureHeight(700.dp, page = 1000.dp))
        assertEquals(440.dp, homePictureHeight(900.dp, page = 1300.dp))
        // Beside the card it takes the whole place but the gap over the rows, so both halves are equally high.
        assertEquals(356.dp, homePictureHeight(360.dp, page = 540.dp, beside = true))
        assertEquals(440.dp, homePictureHeight(600.dp, page = 800.dp, beside = true))
        assertEquals(0.dp, homePictureHeight(39.dp, page = 360.dp, beside = true))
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
