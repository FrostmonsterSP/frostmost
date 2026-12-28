package pro.depworks.frostmost.ui.main

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R

/** Where the blocks of the page stand in windows of different shapes. */
class HomePageLayoutTest : HomeScreenTestCase() {
    private fun button(label: Int): Rect =
        compose.onNode((hasText(text(label)) or hasContentDescription(text(label))) and hasClickAction()).fetchSemanticsNode().boundsInRoot

    private fun update(): Rect = button(R.string.home_action_update)
    private fun configure(): Rect = compose.onNodeWithContentDescription(
        compose.activity.getString(R.string.home_configure_named, "Мой провайдер"),
    ).fetchSemanticsNode().boundsInRoot

    @Test
    @Config(qualifiers = "ru-w892dp-h412dp-land-xhdpi")
    fun aPhoneOnItsSideHasTheCardWithItsActionsAtTheRight() = halves()

    @Test
    @Config(qualifiers = "ru-w640dp-h360dp-land-xhdpi")
    fun aSmallPhoneOnItsSideToo() = halves()

    private fun halves() {
        showHome()
        val rules = button(R.string.home_rules)
        val apps = button(R.string.home_apps)
        assertTrue("the card is right of the rows", configure().left > apps.right)
        assertTrue("the actions are under the card", update().left > apps.right && update().top > configure().bottom)
        assertEquals("both halves end together", rules.bottom, update().bottom, 1.5f)
        // The top bar goes over both halves.
        val name = compose.onNodeWithText(text(R.string.app_name)).fetchSemanticsNode().boundsInRoot
        assertEquals("the name is over the left half", rules.left, name.left, 1.5f)
        val add = button(R.string.home_add)
        assertEquals("Add is over the right half", update().right, add.right, 1.5f)
    }

    @Test
    @Config(qualifiers = "ru-w960dp-h540dp-land-television-xhdpi")
    fun aTelevisionHasTheColumnOfATablet() = column()

    @Test
    @Config(qualifiers = "ru-w1280dp-h800dp-land-xhdpi")
    fun aTabletHasOneColumn() = column()

    private fun column() {
        showHome()
        assertTrue(button(R.string.home_rules).bottom < configure().top && configure().bottom < update().top)
        assertEquals(button(R.string.home_rules).left, update().left, 1.5f)
        val picture = compose.onNodeWithContentDescription(compose.activity.getString(R.string.home_card_vpn, text(R.string.home_server_none)))
        assertTrue("the picture is over the rows", picture.fetchSemanticsNode().boundsInRoot.run { height > 0 && bottom <= button(R.string.home_rules).top })
    }
}
