package pro.depworks.frostmost.ui.main

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R

/** "Add" of the top bar and "Add" of its window are both icons in a narrow window and both written out in a wide one. */
class HomeAddButtonTest : HomeScreenTestCase() {
    private fun assertBothAdd(labelled: Boolean) {
        showHome()
        val name = text(R.string.home_add)
        val shown = (if (labelled) hasText(name) else hasContentDescription(name)) and hasClickAction()
        val other = (if (labelled) hasContentDescription(name) else hasText(name)) and hasClickAction()
        compose.onAllNodes(other).assertCountEquals(0)
        compose.onNode(shown).performClick()
        compose.waitForIdle()
        compose.onNode(shown and hasAnyAncestor(isDialog())).assertExists()
        compose.onAllNodes(other).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
    fun anUprightPhoneHasIcons() = assertBothAdd(labelled = false)

    @Test
    @Config(qualifiers = "ru-w640dp-h360dp-land-xhdpi")
    fun aSmallPhoneOnItsSideHasIcons() = assertBothAdd(labelled = false)

    @Test
    @Config(qualifiers = "ru-w843dp-h411dp-land-xhdpi", fontScale = 1.5f)
    fun largeTextOnItsSideHasIcons() = assertBothAdd(labelled = false)

    @Test
    @Config(qualifiers = "ru-w960dp-h540dp-land-xhdpi")
    fun aWideWindowHasLabels() = assertBothAdd(labelled = true)
}
