package pro.depworks.frostmost.ui.routing

import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import pro.depworks.frostmost.handler.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoutingEditViewModelTest : MmkvStorageTestCase() {
    // ExperimentalCoroutinesApi is required until setMain/resetMain are stable in coroutines-test.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun checkEditor(block: suspend () -> Unit) {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            runBlocking { withTimeout(5000) { block() } }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private suspend fun open(id: String?): RoutingEditViewModel {
        val editor = RoutingEditViewModel()
        assertEquals(RoutingEditState.Loading, editor.state.value)
        editor.load("p", id)
        editor.state.first { it != RoutingEditState.Loading }
        return editor
    }

    @Test
    fun missingIdsNeverCreateRules() = checkEditor {
        assertEquals(RoutingEditState.Missing, open("gone").state.value)
        assertEquals(RoutingEditState.Missing, open("").state.value)
        SettingsManager.resetRoutingRulesets("p", """[{"id":"a"}]""")
        val editor = open("a")
        SettingsManager.removeRoutingRuleset("p", "a")
        editor.save(RulesetItem(remarks = "deleted"))
        editor.state.first { it == RoutingEditState.Missing }
        assertTrue(SettingsManager.getRoutingRulesets("p").isEmpty())
    }

    @Test
    fun createValidateReopenAndDelete() = checkEditor {
        val editor = open(null)
        editor.delete()
        editor.save(RulesetItem(remarks = " "))
        assertTrue(editor.state.value is RoutingEditState.Ready)
        assertTrue(SettingsManager.getRoutingRulesets("p").isEmpty())
        editor.save(RulesetItem(remarks = "new"))
        editor.state.first { it == RoutingEditState.Saved }
        val id = SettingsManager.getRoutingRulesets("p").single().id
        val reopened = open(id)
        assertEquals("new", (reopened.state.value as RoutingEditState.Ready).rule?.remarks)
        reopened.delete()
        reopened.state.first { it == RoutingEditState.Deleted }
        assertTrue(SettingsManager.getRoutingRulesets("p").isEmpty())
    }
}
