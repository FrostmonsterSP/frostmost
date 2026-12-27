package pro.depworks.frostmost.ui.main

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R

/** What the rail and the menu do not hold is reached from the button it belongs to. */
@Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
class HomeNavigationTest : HomeScreenTestCase() {
    @Test
    fun ownRulesOpenTheRuleEditorAndNotTheImport() {
        showHome()
        press(R.string.home_rules)
        press(R.string.home_rules_add_own)
        assertEquals(1, ownRules)
        // Neither the window of the rules nor "Add" is left over the page.
        compose.onAllNodes(isRoot()).assertCountEquals(1)
    }

    @Test
    fun rulesLeadToTheRoutingSettings() {
        showHome()
        press(R.string.home_rules)
        press(R.string.home_rules_settings)
        assertEquals(listOf(MainDestination.Routing), opened)
    }

    @Test
    fun appsLeadToTheListOfApps() {
        showHome()
        press(R.string.home_apps)
        press(R.string.home_apps_choose)
        assertEquals(listOf(MainDestination.PerAppProxy), opened)
    }

    @Test
    fun theNameOfASingleSubscriptionLeadsToTheListOfSubscriptions() {
        showHome()
        compose.onNodeWithText("Мой провайдер").performClick()
        press(R.string.home_subscriptions_manage)
        assertEquals(listOf(MainDestination.Subscriptions), opened)
    }

    private fun press(label: Int) {
        compose.onNode(hasText(text(label)) and hasClickAction()).performClick()
        compose.waitForIdle()
    }
}
