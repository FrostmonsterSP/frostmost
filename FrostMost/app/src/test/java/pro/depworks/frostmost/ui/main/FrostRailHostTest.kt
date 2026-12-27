package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.ComposeTestCase
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.LocalFrostWindowColors
import pro.depworks.frostmost.ui.compose.frostNeutralWindowColors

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

    /** The closed rail does not scroll, so on the lowest phone all of its buttons share the height. */
    @Test
    fun theLastButtonsStandAtTheBottomOfTheClosedRail() {
        show(selected = null)
        val height = compose.onRoot().fetchSemanticsNode().size.height
        val nodes = listOf(R.string.settings_section_view, R.string.title_logcat, R.string.title_about)
            .map { compose.onNodeWithContentDescription(text(it)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        assertEquals("in one column, in order", nodes.sortedBy { it.top }, nodes)
        assertEquals("the last one is at the edge", true, height - nodes.last().bottom < 20 * compose.activity.resources.displayMetrics.density)
        val settings = compose.onNodeWithContentDescription(text(R.string.title_settings)).fetchSemanticsNode().boundsInRoot
        assertEquals("clear of the first ones", true, settings.bottom < nodes.first().top)

        compose.onNodeWithContentDescription(text(R.string.title_logcat)).performClick()
        assertEquals(listOf<MainDestination?>(MainDestination.Logcat), opened)
    }

    /** The items jumped up when a section added a button under them, and again when the menu opened. */
    @Test
    fun noItemMovesInASectionOrInTheOpenMenu() {
        val selected = mutableStateOf<MainDestination?>(null)
        show { selected.value }
        val home = places()
        selected.value = MainDestination.Settings
        compose.waitForIdle()
        assertEquals("a section", home, places())
        openMenu()
        assertEquals("the open menu", home, places())
    }

    /** On the lowest phone the added items are below the fold of the upper group. */
    @Test
    fun everyItemOfTheOpenMenuCanBeReached() {
        show(selected = null)
        openMenu()
        compose.onNodeWithContentDescription(text(MainDestination.CheckUpdate.labelRes)).performScrollTo().performClick()
        assertEquals(listOf<MainDestination?>(MainDestination.CheckUpdate), opened)
    }

    @Test
    fun theOpenMenuOverANeutralPageHasTheAccentInItsHeadOnly() {
        show(selected = null, page = FrostSurfaceColors(Color.White, Color.Black), onAccent = false)
        openMenu()
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        assertEquals(accent, pixels[4, 4])
        assertNotEquals(accent, pixels[4, pixels.height / 2])
    }

    private fun places() = (railPrimary + railBottom).map { destination ->
        val label = text(destination?.labelRes ?: R.string.rail_home)
        compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.top
    }

    private fun openMenu() {
        compose.onNodeWithContentDescription(text(R.string.home_menu)).performClick()
        compose.waitForIdle()
    }

    private val opened = mutableListOf<MainDestination?>()

    private fun show(
        selected: MainDestination?,
        page: FrostSurfaceColors = FrostSurfaceColors(accent, Color.White),
        onAccent: Boolean = true,
    ) = show(page, onAccent) { selected }

    private fun show(
        page: FrostSurfaceColors = FrostSurfaceColors(accent, Color.White),
        onAccent: Boolean = true,
        selected: () -> MainDestination?,
    ) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    CompositionLocalProvider(
                        LocalFrostWindowColors provides frostNeutralWindowColors(MaterialTheme.colorScheme, accent, dark = false),
                    ) {
                        FrostRailHost(
                            wide = true,
                            selected = selected(),
                            page = page,
                            onAccent = onAccent,
                            onNavigate = { opened += it },
                        ) {}
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val CUTOUT = 90
    }
}
