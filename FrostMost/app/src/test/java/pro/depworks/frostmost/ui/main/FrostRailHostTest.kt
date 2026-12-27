package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.ComposeTestCase
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors

/** The rail of a phone on its side. */
@Config(qualifiers = "ru-w800dp-h360dp-land-xhdpi")
class FrostRailHostTest : ComposeTestCase() {
    private val accent = Color(0xFF3550B8)

    /** The strip beside the camera was left to the background of the window: a black bar along a blue page. */
    @Test
    fun theRailPaintsThePartOfThePageBesideTheCutout() {
        show(selected = null)
        compose.runOnUiThread {
            val cutout = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(CUTOUT, 0, 0, 0))
                .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, cutout)
        }
        compose.waitForIdle()

        val menu = compose.onNodeWithContentDescription(text(R.string.home_menu)).fetchSemanticsNode()
        assertEquals("the buttons keep clear of the camera", true, menu.boundsInRoot.left >= CUTOUT)
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        assertEquals(accent, pixels[CUTOUT / 2, pixels.height / 2])
    }

    /** A screen opened from a button of the page has no item of its own in the rail. */
    @Test
    fun theRailOpensOverAScreenItDoesNotList() {
        show(selected = MainDestination.PerAppProxy)
        compose.onNodeWithContentDescription(text(R.string.home_menu)).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.rail_home)).assertIsDisplayed().assertIsSelected()
    }

    private fun show(selected: MainDestination?) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    FrostRailHost(
                        wide = true,
                        selected = selected,
                        connection = HomeConnection(HomeStatus.DISCONNECTED, serverName = null, delayMillis = null),
                        page = FrostSurfaceColors(accent, Color.White),
                        accent = accent,
                        undoMillis = 0,
                        onAction = {},
                        onNavigate = {},
                    ) {}
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val CUTOUT = 90
    }
}
