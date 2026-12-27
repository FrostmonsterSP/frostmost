package pro.depworks.frostmost.ui.main

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import pro.depworks.frostmost.R
import pro.depworks.frostmost.enums.RoutingType

/** "Rules" and "Apps" show at once where their list comes from, and speak of the shown group alone. */
@Config(qualifiers = "ru-w411dp-h843dp-port-xhdpi")
class HomeGroupListsTest : HomeScreenTestCase() {
    private val settings = HomeGroupSettings(
        preset = RoutingType.WHITE_RUSSIA,
        apps = HomeApps.Bypass(3),
        rulesSource = HomeListSource("https://lists.test/rules"),
        appsSource = HomeListSource("https://lists.test/apps", isProtected = true),
    )

    private val address get() = compose.onNode(hasSetTextAction())
    private val update get() = button(R.string.home_list_update)
    private val save get() = button(R.string.acc_save)
    private val protection get() = compose.onNode(isToggleable() and hasText(text(R.string.home_list_protect)))

    private fun button(label: Int) = compose.onNode(hasText(text(label)) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun open(window: Int) {
        press(window)
        actions.clear()
    }

    @Test
    fun theWindowOfTheRulesShowsTheAddressTheButtonAndTheProtectionAtOnce() {
        showHome(settings)
        open(R.string.home_rules)

        address.assertIsDisplayed()
        compose.onNodeWithText("https://lists.test/rules").assertIsDisplayed()
        update.assertIsDisplayed().assertIsEnabled()
        protection.assertIsDisplayed().assertIsOff()

        update.performClick()
        press(R.string.home_list_protect)
        assertEquals(
            listOf(
                MainAction.UpdateList("g1", HomeList.RULES),
                MainAction.ProtectList("g1", HomeList.RULES, true),
            ),
            actions,
        )
    }

    @Test
    fun theProtectionStopsNeitherTheAddressNorTheUpdate() {
        showHome(settings)
        open(R.string.home_apps)

        address.assertIsDisplayed()
        compose.onNodeWithText("https://lists.test/apps").assertIsDisplayed()
        protection.assertIsDisplayed().assertIsOn()
        update.assertIsDisplayed().assertIsEnabled().performClick()

        address.performTextReplacement("https://mine.test/a")
        update.assertDoesNotExist()
        save.assertIsDisplayed().assertIsEnabled().performClick()
        address.performImeAction()
        press(R.string.home_apps_all)
        assertEquals(
            listOf(
                MainAction.UpdateList("g1", HomeList.APPS),
                MainAction.SaveListAddress("g1", HomeList.APPS, "https://mine.test/a"),
                MainAction.SaveListAddress("g1", HomeList.APPS, "https://mine.test/a"),
                MainAction.ApplyAppsMode("g1", HomeAppsMode.ALL),
            ),
            actions,
        )
    }

    @Test
    fun anErasedAddressIsSavedAndNothingIsLeftToUpdate() {
        showHome(settings)
        open(R.string.home_apps)

        address.performTextReplacement("")
        save.performClick()
        assertEquals(listOf(MainAction.SaveListAddress("g1", HomeList.APPS, "")), actions)

        val erased = settings.copy(appsSource = HomeListSource(isProtected = true))
        state.value = state.value.copy(groupSettings = mapOf("g1" to erased))
        update.assertIsDisplayed().assertIsNotEnabled()
        protection.assertIsOn()
    }

    @Test
    fun theResultIsToldUnderTheAddressOfItsOwnList() {
        showHome(settings)
        open(R.string.home_rules)

        state.value = state.value.copy(listUpdate = HomeListUpdate("g1", HomeList.RULES, null))
        compose.onNodeWithText(text(R.string.home_list_loading)).assertIsDisplayed()
        update.assertIsNotEnabled()

        state.value = state.value.copy(listUpdate = HomeListUpdate("g1", HomeList.RULES, HomeListResult.REJECTED))
        compose.onNodeWithText(text(R.string.home_list_rejected)).assertIsDisplayed()
        update.assertIsEnabled()

        state.value = state.value.copy(listUpdate = HomeListUpdate("g1", HomeList.APPS, HomeListResult.APPLIED))
        compose.onAllNodes(hasText(text(R.string.home_list_applied))).assertCountEquals(0)
    }

    @Test
    fun theButtonsShowTheValuesOfTheShownGroup() {
        showHome(settings)
        compose.onNodeWithText(text(R.string.home_rules_russia)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.home_apps_bypass_count, 3)).assertIsDisplayed()
    }
}
