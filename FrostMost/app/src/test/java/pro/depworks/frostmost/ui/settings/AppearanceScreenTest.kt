package pro.depworks.frostmost.ui.settings

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.handler.InMemoryStorage
import pro.depworks.frostmost.ui.ComposeTestCase

/** "Appearance" of the menu and the rail is the section of the settings alone. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class AppearanceScreenTest : ComposeTestCase() {
    @Before
    fun storage() = InMemoryStorage.install()

    @Test
    fun onlyTheRowsOfTheSectionAreShown() {
        val viewModel = SettingsViewModel(mock<Application>())
        compose.setContent {
            MaterialTheme { SettingsScreen(viewModel, {}, {}, {}, {}, {}, appearanceOnly = true) }
        }

        listOf(R.string.settings_section_view, R.string.title_pref_ui_mode_night, R.string.settings_scene, R.string.title_language)
            .forEach { compose.onNodeWithText(text(it)).assertIsDisplayed() }
        compose.onNodeWithText(text(R.string.settings_section_connection)).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
    }
}
