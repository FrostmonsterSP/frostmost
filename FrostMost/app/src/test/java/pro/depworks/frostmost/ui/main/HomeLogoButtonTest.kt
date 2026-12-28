package pro.depworks.frostmost.ui.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.ThemeManager
import pro.depworks.frostmost.ui.main.scene.HOME_SCENE_NONE
import pro.depworks.frostmost.ui.main.scene.HomeSceneKind
import pro.depworks.frostmost.ui.main.scene.sceneBreath

/** Without a picture the logo stands in its place and works as the picture does. */
@Config(qualifiers = "w411dp-h843dp-port-mdpi")
class HomeLogoButtonTest : HomeScreenTestCase() {
    private val accent = Color(accentColor(0, dark = false))
    private val button
        get() = compose.onNode(
            hasContentDescription(compose.activity.getString(R.string.home_card_vpn, text(R.string.home_server_none))) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick),
        )

    @After
    fun defaultPicture() = ThemeManager.setHomeScene(HomeSceneKind.BRIDGE.stored)

    /** The button beside its mark: the mark takes the middle two thirds. */
    private fun plate(): Color = button.captureToImage().toPixelMap().run { this[width / 2 - (height * 0.19f).toInt(), height / 2] }

    @Test
    fun theLogoIsAButtonThatSwitchesTheVpnAndLightsUpWithIt() {
        ThemeManager.setHomeScene(HOME_SCENE_NONE)
        showHome()
        assertEquals(accent, plate())
        button.performClick()
        assertEquals(listOf<MainAction>(MainAction.ToggleService), actions)

        state.value = state.value.copy(isRunning = true, serverCheck = ServerCheck.OK)
        compose.mainClock.advanceTimeBy(3000)
        assertEquals(Color.White, plate())
    }

    @Test
    fun aLongPressOpensTheServers() {
        ThemeManager.setHomeScene(HOME_SCENE_NONE)
        showHome()
        compose.onNode(isDialog()).assertDoesNotExist()
        button.performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNode(isDialog()).assertExists()
        assertTrue(actions.none { it == MainAction.ToggleService })
    }

    @Test
    fun theLightBreathesFromTheHalfItRestsAt() {
        assertEquals(0.5f, sceneBreath(0f))
        val breath = (0..4_200 step 100).map { sceneBreath(it.toFloat()) }
        assertTrue(breath.all { it in 0f..1f })
        assertEquals(1f, breath.max(), 0.01f)
        assertEquals(0f, breath.min(), 0.01f)
        assertNotEquals(breath[3], breath[4])
    }
}
