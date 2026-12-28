package pro.depworks.frostmost.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.ComposeTestCase

/** The one button beside the field of the first run pastes an address and then adds it. */
@Config(qualifiers = "ru-w360dp-h740dp-port-xhdpi")
class HomeFirstRunTest : ComposeTestCase() {
    private val address = "https://panel.example/sub/abcdef"

    @Test
    fun theButtonPastesThenAddsAndPastesAgainAfterClearing() {
        val actions = mutableListOf<MainAction>()
        compose.activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", address))
        compose.setContent { MaterialTheme { HomeFirstRun(null, { actions += it }, {}) } }

        compose.onNodeWithContentDescription(text(R.string.home_first_paste)).performClick()
        settle()
        compose.onNodeWithText(address).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.home_add)).performClick()
        assertEquals(listOf<MainAction>(MainAction.ApplyImport(address)), actions)

        compose.onNodeWithContentDescription(text(R.string.acc_clear_field)).performClick()
        compose.onNodeWithContentDescription(text(R.string.home_first_paste)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.home_add_rules_note)).assertIsDisplayed()
    }

    /** A subscription starts with rules that let Russian sites past the VPN; whoever adds it is told so before. */
    @Test
    fun theConfirmationOfALinkNamesTheStartingRules() {
        compose.setContent { MaterialTheme { HomeLinkConfirm(HomeImportState.Confirm(address, "Panel")) {} } }
        compose.onNodeWithText(text(R.string.home_add_rules_note), substring = true).assertIsDisplayed()
    }

    @Test
    fun theAddWindowNamesTheStartingRulesOfASubscriptionOnly() {
        var draft by mutableStateOf(address)
        compose.setContent {
            MaterialTheme { HomeSheetHost(HomeSheet.Add, {}, null, draft, null, {}, {}) }
        }
        settle()
        compose.onNodeWithText(text(R.string.home_add_rules_note)).assertExists()
        draft = "vless://00000000-0000-4000-8000-000000000001@example.com:443?type=tcp#one"
        settle()
        compose.onNodeWithText(text(R.string.home_add_rules_note)).assertDoesNotExist()
    }

    /** The address is recognized on a background thread. */
    private fun settle() = repeat(10) {
        Thread.sleep(50)
        compose.waitForIdle()
    }
}
