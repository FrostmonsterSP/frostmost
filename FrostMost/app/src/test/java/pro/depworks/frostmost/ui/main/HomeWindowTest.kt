package pro.depworks.frostmost.ui.main

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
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
    fun homeLayoutFollowsTheWindow() {
        assertEquals(HomeLayout.Stacked, homeLayout(411.dp, 891.dp))
        assertEquals(HomeLayout.Stacked, homeLayout(411.dp, 400.dp))
        assertEquals(HomeLayout.Side, homeLayout(640.dp, 360.dp))
        assertEquals(HomeLayout.Side, homeLayout(891.dp, 411.dp))
        assertEquals(HomeLayout.Side, homeLayout(960.dp, 540.dp))
        assertEquals(HomeLayout.Side, homeLayout(1024.dp, 639.dp))
        assertEquals(HomeLayout.Centred, homeLayout(1024.dp, 640.dp))
        assertEquals(HomeLayout.Centred, homeLayout(1200.dp, 800.dp))
        assertEquals(HomeLayout.Stacked, homeLayout(600.dp, 630.dp))
        assertEquals(HomeLayout.Stacked, homeLayout(800.dp, 800.dp))
        assertEquals(HomeLayout.Stacked, homeLayout(800.dp, 1280.dp))
    }

    @Test
    fun optionalBlocksAreShownWholeInOrderOfPriority() {
        assertEquals(listOf(true, true, false), shownExtras(listOf(100, 50, 50), gap = 10, free = 220))
        assertEquals(listOf(true, true, true), shownExtras(listOf(100, 50, 50), gap = 10, free = 230))
        assertEquals(listOf(false, true, false), shownExtras(listOf(300, 50, 50), gap = 10, free = 110))
        assertEquals(listOf(false, true), shownExtras(listOf(null, 50), gap = 10, free = 60))
        assertEquals(listOf(false), shownExtras(listOf(1), gap = 0, free = 0))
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
