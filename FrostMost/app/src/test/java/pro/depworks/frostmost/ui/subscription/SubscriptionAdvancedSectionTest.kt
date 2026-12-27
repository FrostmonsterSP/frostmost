package pro.depworks.frostmost.ui.subscription

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.ComposeTestCase

/** The proxy chain of a subscription waits behind one folded row. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class SubscriptionAdvancedSectionTest : ComposeTestCase() {
    @Test
    fun chainIsFoldedUntilAsked() {
        compose.setContent {
            MaterialTheme {
                SubscriptionAdvancedSection(
                    prevProfile = "Entry",
                    nextProfile = "",
                    profileSuggestions = emptyList(),
                    onPrevProfileChange = {},
                    onNextProfileChange = {},
                )
            }
        }
        compose.onNodeWithText("Entry").assertDoesNotExist()

        compose.onNodeWithText(text(R.string.sub_section_advanced)).performClick()

        compose.onNodeWithText("Entry").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sub_setting_next_profile)).assertIsDisplayed()

        compose.onNodeWithText(text(R.string.sub_section_advanced)).performClick()

        compose.onNodeWithText("Entry").assertDoesNotExist()
    }
}
