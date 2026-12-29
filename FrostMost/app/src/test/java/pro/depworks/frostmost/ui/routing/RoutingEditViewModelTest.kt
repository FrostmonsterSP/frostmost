package pro.depworks.frostmost.ui.routing

import android.app.Application
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import pro.depworks.frostmost.handler.SettingsChangeManager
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** The editor of one rule and the list it belongs to. */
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

    // ---------- The list ----------

    @BeforeEach
    fun forgetRestarts() {
        whenever(settings.decodeString(any(), anyOrNull())).thenAnswer {
            settingsValues[it.getArgument(0)] ?: it.getArgument<String?>(1)
        }
        SettingsChangeManager.consumeRestartService()
    }

    private fun list(groupId: String) = RoutingSettingsViewModel(mock<Application>()).apply { open(groupId) }

    /** Without a selected server the rules of "Manual" are in force. */
    private val active = AppConfig.DEFAULT_SUBSCRIPTION_ID

    @Test
    fun onlyAnImportThatReplacedTheRulesRestartsTheVpn() = checkEditor {
        SettingsManager.resetRoutingRulesets(active, """[{"id":"a"}]""")
        val list = list(active)
        for (broken in listOf(null, "", "[]")) {
            list.importRules(broken)
            assertEquals(false, list.imported.first())
            assertEquals(false, SettingsChangeManager.consumeRestartService(), "restart after $broken")
        }
        assertEquals(listOf("a"), SettingsManager.getRoutingRulesets(active).map { it.id })

        list.importRules("""[{"id":"b"}]""")
        assertEquals(true, list.imported.first())
        assertEquals(true, SettingsChangeManager.consumeRestartService())
        assertEquals(listOf("b"), list.rulesetsFlow.value.map { it.id })
    }

    @Test
    fun anImportForAnotherGroupLeavesTheVpnAlone() = checkEditor {
        val list = list("p")
        list.importRules("""[{"id":"b"}]""")
        assertEquals(true, list.imported.first())
        assertEquals(false, SettingsChangeManager.consumeRestartService())
    }

    /** One strategy serves every group, so the VPN takes it over whatever group the screen shows. */
    @Test
    fun aNewDomainStrategyRestartsTheVpn() = checkEditor {
        val list = list("p")
        assertEquals("AsIs", list.domainStrategy.value)
        list.selectDomainStrategy("AsIs")
        assertEquals(false, SettingsChangeManager.consumeRestartService())

        list.selectDomainStrategy("IPOnDemand")
        assertEquals(true, SettingsChangeManager.consumeRestartService())
        assertEquals("IPOnDemand", list("p").domainStrategy.value)
    }
}
