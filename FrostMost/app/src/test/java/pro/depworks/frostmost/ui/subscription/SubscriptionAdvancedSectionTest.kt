package pro.depworks.frostmost.ui.subscription

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.ComposeTestCase

/** What few subscriptions need waits behind one folded row. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class SubscriptionAdvancedSectionTest : ComposeTestCase() {
    @Test
    fun rareFieldsAreFoldedUntilAsked() {
        compose.setContent {
            MaterialTheme {
                SubscriptionAdvancedSection(
                    filter = "NL",
                    userAgent = "Agent",
                    requestHeaders = "",
                    prevProfile = "Entry",
                    nextProfile = "",
                    profileSuggestions = emptyList(),
                    onFilterChange = {},
                    onUserAgentChange = {},
                    onRequestHeadersChange = {},
                    onPrevProfileChange = {},
                    onNextProfileChange = {},
                )
            }
        }
        listOf("Entry", "NL", "Agent").forEach { compose.onNodeWithText(it).assertDoesNotExist() }

        compose.onNodeWithText(text(R.string.sub_section_advanced)).performClick()

        listOf("NL", "Agent", text(R.string.sub_setting_request_headers)).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Entry").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sub_setting_next_profile)).assertIsDisplayed()

        compose.onNodeWithText(text(R.string.sub_section_advanced)).performClick()

        compose.onNodeWithText("Entry").assertDoesNotExist()
    }
}
