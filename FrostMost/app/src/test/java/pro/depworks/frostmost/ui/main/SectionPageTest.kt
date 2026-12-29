package pro.depworks.frostmost.ui.main

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.handler.InMemoryStorage
import pro.depworks.frostmost.ui.ComposeTestCase
import pro.depworks.frostmost.ui.base.EXTRA_GROUP_ID
import pro.depworks.frostmost.ui.base.EXTRA_SUBSCRIPTION_ID
import pro.depworks.frostmost.ui.compose.FrostBackdropPlace
import pro.depworks.frostmost.ui.compose.DarkColor
import pro.depworks.frostmost.ui.compose.FrostTypography
import pro.depworks.frostmost.ui.compose.FrostWindowColors
import pro.depworks.frostmost.ui.compose.LightColor
import pro.depworks.frostmost.ui.compose.LightStatusDanger
import pro.depworks.frostmost.ui.compose.ThemeManager
import pro.depworks.frostmost.ui.compose.frostBackdrop
import pro.depworks.frostmost.ui.compose.frostNeutralWindowColors
import pro.depworks.frostmost.ui.main.scene.BACKDROP_FOOT_LIGHT
import pro.depworks.frostmost.ui.main.scene.BACKDROP_HEAD_LIGHT
import pro.depworks.frostmost.ui.main.scene.HOME_SCENE_NONE
import pro.depworks.frostmost.ui.main.scene.HomeSceneKind
import pro.depworks.frostmost.ui.settings.SettingsScreen
import pro.depworks.frostmost.ui.settings.SettingsViewModel

/** Every screen behind the home one has the ground of the home page and carries the picture chosen for the home screen. */
@Config(qualifiers = "w411dp-h843dp-port-mdpi")
class SectionPageTest : ComposeTestCase() {
    private val accent = Color(accentColor(0, dark = false))
    private val lit = FrostWindowColors(homeWindowScheme(LightColor, accent, LightStatusDanger), accent, onAccent = true)
    private val light = frostNeutralWindowColors(LightColor, accent, dark = false)
    private val dark = frostNeutralWindowColors(DarkColor, Color(accentColor(0, dark = true)), dark = true)
    private val choices = HomeSceneKind.entries.map { it.stored }

    @Before
    fun storage() = InMemoryStorage.install()

    /** The setting lives as long as the process, and the tests share one. */
    @After
    fun defaultPicture() = ThemeManager.setHomeScene(HomeSceneKind.BRIDGE.stored)

    private fun choose(stored: String) {
        compose.runOnUiThread { ThemeManager.setHomeScene(stored) }
        compose.waitForIdle()
    }

    private fun pixels(): PixelMap = compose.onRoot().captureToImage().toPixelMap()
    private fun PixelMap.all() = (0 until height).flatMap { y -> (0 until width).map { x -> this[x, y] } }

    @Test
    fun everyPictureIsDrawnAndNoneIsLighterThanATextAllows() {
        val place = mutableStateOf(FrostBackdropPlace.Head)
        compose.setContent {
            MaterialTheme { SectionPage(lit) { Box(Modifier.fillMaxSize().frostBackdrop(place.value)) } }
        }
        for ((where, light) in listOf(FrostBackdropPlace.Head to BACKDROP_HEAD_LIGHT, FrostBackdropPlace.Foot to BACKDROP_FOOT_LIGHT)) {
            compose.runOnUiThread { place.value = where }
            val seen = choices.map { stored ->
                choose(stored)
                val all = pixels().all()
                // One step of a channel is the rounding of the canvas.
                val most = accent.green + (1f - accent.green) * light + 1.5f / 255f
                assertTrue("$stored at $where", all.maxOf { it.green } <= most)
                assertTrue("$stored at $where is not drawn", all.count { it != accent } > 1000)
                all
            }
            assertEquals("the pictures differ at $where", choices.size, seen.distinct().size)
            choose(HOME_SCENE_NONE)
            assertTrue("no picture leaves $where plain", pixels().all().all { it == accent })
        }
    }

    /** A title stands on the picture of a neutral page too. */
    @Test
    fun everyPictureLeavesTheTextOfANeutralPageReadable() {
        val colors = mutableStateOf(light)
        val place = mutableStateOf(FrostBackdropPlace.Head)
        compose.setContent {
            MaterialTheme { SectionPage(colors.value) { Box(Modifier.fillMaxSize().frostBackdrop(place.value)) } }
        }
        for (page in listOf(light, dark)) for (where in FrostBackdropPlace.entries) for (stored in choices) {
            compose.runOnUiThread { colors.value = page; place.value = where }
            choose(stored)
            val seen = pixels().all().distinct()
            assertTrue("$stored at $where is not drawn", seen.size > 3)
            val text = page.head.content.luminance()
            val least = seen.minOf { (maxOf(text, it.luminance()) + 0.05f) / (minOf(text, it.luminance()) + 0.05f) }
            assertTrue("$least:1 for $stored at $where", least >= 4.5f)
        }
    }

    /** The connection changes while a screen is open: its ground does, and what was typed there stays. */
    @Test
    fun aScreenFollowsTheConnectionAndTheTheme() {
        val colors = mutableStateOf(light)
        compose.setContent {
            MaterialTheme { SectionPage(colors.value) { var text by remember { mutableStateOf("") }; BasicTextField(text, { text = it }) } }
        }
        compose.onNode(hasSetTextAction()).performTextInput("typed")
        for ((page, ground) in listOf(light to LightColor.background, lit to accent, dark to DarkColor.background)) {
            compose.runOnUiThread { colors.value = page }
            compose.waitForIdle()
            assertEquals(ground, pixels()[4, 420])
            compose.onNodeWithText("typed").assertExists()
        }
    }

    @Test
    fun theSettingsAreFilledWithTheAccentAndTheirTitleFoldsIntoTheBar() {
        val viewModel = SettingsViewModel(mock<Application>())
        compose.setContent {
            MaterialTheme(typography = FrostTypography) { SectionPage(lit) { SettingsScreen(viewModel, {}, {}, {}, {}, {}) } }
        }
        val title = hasText(text(R.string.title_settings)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val large = compose.onNode(title).fetchSemanticsNode().boundsInRoot
        assertEquals(accent, pixels()[4, 420])

        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        // Still one heading, now in the bar.
        val small = compose.onNode(title).fetchSemanticsNode().boundsInRoot
        assertTrue("$small is above $large", small.top < large.top && small.height < large.height)
    }

    @Test
    fun aScreenKnowsTheGroupItIsAbout() {
        val stack = mutableStateOf<List<Intent>>(emptyList())
        val navigator = FrostNavigator(mock(), mock(), stack, mock()) {}
        assertTrue(navigator.isHome)
        assertNull(navigator.group)

        stack.value = listOf(Intent())
        assertEquals(false, navigator.isHome)
        assertNull(navigator.group)
        stack.value = listOf(Intent(), Intent().putExtra(EXTRA_SUBSCRIPTION_ID, ""))
        assertNull("a new subscription", navigator.group)
        stack.value = listOf(Intent(), Intent().putExtra(EXTRA_SUBSCRIPTION_ID, "g2"))
        assertEquals("g2", navigator.group)
        stack.value = listOf(Intent().putExtra(EXTRA_GROUP_ID, "g3"), Intent())
        assertEquals("a picker opened from the rules of a group", "g3", navigator.group)
    }
}
