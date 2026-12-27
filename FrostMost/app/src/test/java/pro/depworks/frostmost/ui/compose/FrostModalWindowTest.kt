package pro.depworks.frostmost.ui.compose

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeDown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.ui.ComposeTestCase

/** The forms of the one window, on a phone. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class FrostModalWindowTest : ComposeTestCase() {

    /** The reason the experimental sheet is allowed at all. */
    @Test
    fun aSwipeDownClosesTheMenu() {
        var closed = 0
        var open by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                if (open) {
                    FrostModal(title = "Menu", onDismiss = { closed++; open = false }) {
                        FrostModalGroup(title = null) { FrostModalItem("Command", onClick = {}) }
                    }
                }
            }
        }
        compose.onNodeWithText("Menu").performTouchInput { swipeDown(endY = bottom + 1500f) }
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    @Test
    fun theFirstLetterKeepsTheWindowAndTheFocus() {
        var query by mutableStateOf("")
        compose.setContent {
            MaterialTheme {
                FrostModal(title = "Servers", onDismiss = {}, keepsInput = query.isNotEmpty(), hasTextField = true) {
                    FrostTextField(value = query, onValueChange = { query = it }, label = "Search")
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        val before = field.requestFocus().fetchSemanticsNode().id
        field.performTextInput("a")
        assertEquals("a", query)
        assertEquals(before, field.assertIsFocused().fetchSemanticsNode().id)
    }

    @Test
    fun aRemoteScrollsALongMessage() {
        compose.setContent {
            MaterialTheme {
                FrostModal(title = "Message", onDismiss = {}, anchor = Rect(0f, 0f, 822f, 120f)) {
                    Text("Long text. ".repeat(600))
                }
            }
        }
        val scrolled = { compose.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() }
        assertEquals(0f, scrolled())
        compose.onNode(hasScrollAction()).requestFocus().performKeyInput { pressKey(Key.DirectionDown) }
        compose.waitForIdle()
        assertTrue(scrolled() > 0f)
    }
}
