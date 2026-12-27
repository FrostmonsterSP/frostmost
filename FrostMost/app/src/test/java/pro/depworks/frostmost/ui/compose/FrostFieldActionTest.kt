package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.ComposeTestCase

/** The button of a field never leaves its line: when its name has no room, the name gives way and not the place. */
@Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
class FrostFieldActionTest : ComposeTestCase() {
    private var clicks = 0

    private fun show(width: Dp, fontScale: Float = 1f, value: String = "https://lists.test/rules", note: String? = null) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MaterialTheme {
                    Box(Modifier.width(width)) {
                        FrostTextField(
                            value, {}, "Адрес", supportingText = note,
                            action = FrostFieldAction("Обновить", R.drawable.ic_refresh_24dp) { clicks++ },
                        )
                    }
                }
            }
        }
    }

    private val field get() = compose.onNode(hasSetTextAction()).getBoundsInRoot()
    private val button = (hasText("Обновить") or hasContentDescription("Обновить"))

    /** Beside the field, with one top and one bottom edge for the two. */
    private fun assertOneLine() {
        val place = compose.onNode(button and hasClickAction()).getBoundsInRoot()
        assertTrue("$place beside $field", place.left >= field.right)
        assertEquals(field.top.value, place.top.value, 1f)
        assertEquals(field.bottom.value, place.bottom.value, 1f)
    }

    @Test
    fun theNamedButtonStandsBesideTheField() {
        show(312.dp, note = "Список обновлён")
        compose.onNodeWithText("Обновить").assertHasClickAction().performClick()
        assertEquals(1, clicks)
        assertOneLine()
        assertTrue(compose.onNodeWithText("Список обновлён").getBoundsInRoot().top >= field.bottom)
    }

    @Test
    fun aNarrowLineKeepsTheButtonAsAnIcon() {
        show(200.dp)
        compose.onNodeWithContentDescription("Обновить").assertHasClickAction().performClick()
        assertEquals(1, clicks)
        assertOneLine()
    }

    @Test
    fun largeTextDoesNotMoveTheButton() {
        show(312.dp, fontScale = 2f)
        assertOneLine()
    }

    @Test
    fun theButtonIsAsHighAsAFieldOfSeveralLines() {
        show(312.dp, value = "https://lists.test/rules\n".repeat(4))
        assertOneLine()
    }
}
