package pro.depworks.frostmost.ui.main

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import pro.depworks.frostmost.R

/** A window over the page of a connected subscription is filled with the same accent, over any other page it is not. */
@Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
class HomeWindowAccentTest : HomeScreenTestCase() {
    private val accent = Color(accentColor(0, dark = false)).toArgb()

    /** The left edge of the open window, halfway between its rows and its side, near the bottom of the screen. */
    private fun edgeOfTheWindow(): Int = pictureOfTheWindow().run { getPixel(width / 40, height * 9 / 10) }

    private fun pictureOfTheWindow(): Bitmap {
        compose.mainClock.advanceTimeBy(1000)
        val view = ShadowDialog.getShownDialogs().last { it.isShowing }.window!!.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(picture)) }
        return picture
    }

    private fun openMenu() {
        compose.onNodeWithContentDescription(text(R.string.home_menu)).performClick()
        compose.waitForIdle()
    }

    private fun connect() {
        state.value = state.value.copy(isRunning = true, serverCheck = ServerCheck.OK)
        compose.mainClock.advanceTimeBy(3000)
    }

    @Test
    fun aSheetTakesTheAccentOfTheConnectedPage() {
        showHome()
        connect()
        openMenu()
        assertEquals(accent, edgeOfTheWindow())
    }

    @Test
    fun aWindowWithAFieldTakesTheAccentToo() {
        showHome()
        connect()
        press(R.string.home_rules)
        assertEquals(accent, edgeOfTheWindow())
    }

    @Test
    fun aWindowOfADisconnectedPageStaysNeutral() {
        showHome()
        openMenu()
        assertNotEquals(accent, edgeOfTheWindow())
    }

    /** Its head is the accent all the same: that is what ties the window to the card. */
    @Test
    fun theHeadOfAWindowIsTheAccentWithoutAConnectionToo() {
        showHome()
        openMenu()
        val picture = pictureOfTheWindow()
        assertEquals(true, (0 until picture.height).any { picture.getPixel(picture.width / 4, it) == accent })
    }

    @Test
    fun theMenuOpensTheAppearance() {
        showHome()
        openMenu()
        press(R.string.settings_section_view)
        assertEquals(listOf(MainDestination.Appearance), opened)
    }
}
