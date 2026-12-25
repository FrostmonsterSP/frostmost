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
        val steps = generateSequence(HomeFit()) { it.next(blocksTight = true, cardTight = true) }.toList()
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
        assertEquals(HomeFit(card = HomeCardSqueeze.CONFIGURE), HomeFit().next(blocksTight = false, cardTight = true))
        val blocks = HomeFit().next(blocksTight = true, cardTight = false)!!.next(blocksTight = true, cardTight = false)
        assertEquals(HomeFit(rowsLow = true, bareActions = true), blocks)
        assertNull(HomeFit(card = HomeCardSqueeze.FIGURE).next(blocksTight = false, cardTight = true))
    }

    @Test
    fun thePictureTakesTheFreePlaceUpToItsShareOfThePage() {
        assertEquals(0.dp, homePictureHeight(39.dp, page = 640.dp))
        assertEquals(36.dp, homePictureHeight(40.dp, page = 360.dp))
        assertEquals(190.dp, homePictureHeight(200.dp, page = 640.dp))
        assertEquals(260.dp, homePictureHeight(500.dp, page = 640.dp))
        assertEquals(380.dp, homePictureHeight(700.dp, page = 1000.dp))
        assertEquals(440.dp, homePictureHeight(900.dp, page = 1300.dp))
    }

    @Test
    fun providerMessageIsShownOnlyWhole() {
        fun fits(message: Int, gap: Int, free: Int) = providerMessageFits(message, gap, free, pictureRoom = 0)
        assertTrue(fits(200, 10, 210))
        assertFalse(fits(200, 10, 209))
        assertFalse(fits(1, 0, 0))
    }

    @Test
    fun aMessageLeavesThePictureItsRoom() {
        assertTrue(providerMessageFits(messageHeight = 100, gap = 10, freeHeight = 232, pictureRoom = 122))
        assertFalse(providerMessageFits(messageHeight = 100, gap = 10, freeHeight = 231, pictureRoom = 122))
        assertEquals(HOME_PICTURE_ROOM, homePictureHeight(HOME_PICTURE_BESIDE_MESSAGE, page = 640.dp))
    }

    @Test
    fun aMessageLeavesOnlyAfterALongDragOrAFlingOutwards() {
        fun target(offset: Float, velocity: Float = 0f) = messageSwipeTarget(offset, velocity, width = 300f, fling = 400f)
        assertEquals(0f, target(0f))
        assertEquals(0f, target(100f))
        assertEquals(300f, target(101f))
        assertEquals(-300f, target(-101f))
        // A fling needs no distance.
        assertEquals(300f, target(10f, velocity = 400f))
        assertEquals(-300f, target(-10f, velocity = -400f))
        // A fling back to the middle keeps the message, however far it was dragged.
        assertEquals(0f, target(200f, velocity = -400f))
        assertEquals(0f, target(-200f, velocity = 400f))
        // Not measured yet.
        assertEquals(0f, messageSwipeTarget(50f, 900f, width = 0f, fling = 400f))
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
