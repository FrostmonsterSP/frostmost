package pro.depworks.frostmost.ui.subscription

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.robolectric.annotation.Config
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.handler.InMemoryStorage
import pro.depworks.frostmost.handler.SubscriptionStore
import pro.depworks.frostmost.ui.ComposeTestCase

/** A subscription needs its address; "Manual" has none, and nothing about it can be removed. */
@Config(qualifiers = "w411dp-h843dp-port-xhdpi")
class SubscriptionScreensTest : ComposeTestCase() {
    private val saved = mutableListOf<SubscriptionItem>()

    @Before
    fun storage() = InMemoryStorage.install()

    private fun edit(id: String, item: SubscriptionItem) {
        compose.setContent {
            MaterialTheme {
                SubEditScreen(id, item, emptyList(), {}, { saved.add(it) }, {})
            }
        }
    }

    private fun save() = compose.onNodeWithText(text(R.string.acc_save)).performClick()

    @Test
    fun aSubscriptionIsNotSavedWithoutItsAddress() {
        edit("", SubscriptionItem(remarks = "Provider"))

        save()
        compose.onNodeWithText(text(R.string.server_field_required)).assertIsDisplayed()
        assertTrue(saved.isEmpty())

        compose.onNodeWithText(text(R.string.sub_setting_url)).performTextInput("https://panel.example/sub")
        save()
        assertEquals(listOf("https://panel.example/sub"), saved.map { it.url })
    }

    @Test
    fun manualHasANameAndAChainOnly() {
        edit(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Mine"))

        listOf(R.string.sub_setting_url, R.string.sub_auto_update, R.string.sub_setting_enable).forEach {
            compose.onNodeWithText(text(it)).assertDoesNotExist()
        }
        compose.onAllNodesWithContentDescription(text(R.string.acc_delete)).assertCountEquals(0)
        compose.onNodeWithText(text(R.string.sub_section_advanced)).performClick()
        compose.onNodeWithText(text(R.string.sub_setting_filter)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.sub_setting_pre_profile)).assertIsDisplayed()

        save()
        assertEquals(listOf("Mine"), saved.map { it.remarks })
    }

    @Test
    fun theRowOfManualOnlyOpensItsEditor() {
        SubscriptionStore.encodeSubscription("provider", SubscriptionItem(remarks = "Provider", url = "https://panel.example/sub"))
        SubscriptionStore.encodeSubscription(DEFAULT_SUBSCRIPTION_ID, SubscriptionItem(remarks = "Mine"))
        val viewModel = SubscriptionsViewModel(mock<Application>())
        val edited = mutableListOf<String>()
        compose.setContent {
            MaterialTheme { SubSettingScreen(viewModel, false, {}, {}, {}, { edited += it }, {}, {}, {}) }
        }

        compose.onAllNodes(isToggleable()).assertCountEquals(1)
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.home_server_actions_named, "Provider")).assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.home_server_actions_named, "Mine")).assertDoesNotExist()
        compose.onNodeWithText("Mine").performClick()
        assertEquals(listOf(DEFAULT_SUBSCRIPTION_ID), edited)

        SubscriptionStore.encodeSubscription("second", SubscriptionItem(remarks = "Second", url = "https://panel.example/2"))
        viewModel.reload()
        viewModel.move(0, 2)
        viewModel.move(2, 0)
        assertEquals(listOf("provider", "second", DEFAULT_SUBSCRIPTION_ID), viewModel.getAll().map { it.guid })
        viewModel.move(0, 1)
        assertEquals(listOf("second", "provider", DEFAULT_SUBSCRIPTION_ID), SubscriptionStore.decodeSubsList())
    }
}
