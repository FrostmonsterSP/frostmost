package pro.depworks.frostmost.ui.compose

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.ui.ComposeTestCase

/** What a row of the one list says and does, whatever Material calls it. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class FrostListTest : ComposeTestCase() {
    private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    @Test
    fun switchRowIsOneSwitch() {
        var on by mutableStateOf(false)
        var calls = 0
        compose.setContent {
            MaterialTheme {
                FrostListGroup { SettingsSwitchItem(title = "Row", checked = on, onCheckedChange = { on = it; calls++ }) }
            }
        }
        val row = compose.onNodeWithText("Row")
        row.assert(hasRole(Role.Switch)).assertIsOff().performClick()
        row.assertIsOn()
        assertEquals(1, calls)
    }

    @Test
    fun disabledChoiceKeepsItsMarkAndDoesNothing() {
        var calls = 0
        compose.setContent {
            MaterialTheme {
                FrostListGroup { FrostListItem(title = "Own", onClick = { calls++ }, selected = true, enabled = false) }
            }
        }
        val row = compose.onNodeWithText("Own")
        row.assert(hasRole(Role.RadioButton)).assertIsSelected().assertIsNotEnabled()
        row.performClick()
        assertEquals(0, calls)
    }

    @Test
    fun commandIsAButton() {
        var calls = 0
        compose.setContent {
            MaterialTheme { FrostListGroup { FrostListItem(title = "Do", onClick = { calls++ }) } }
        }
        compose.onNodeWithText("Do").assert(hasRole(Role.Button)).performClick()
        assertEquals(1, calls)
    }
}
