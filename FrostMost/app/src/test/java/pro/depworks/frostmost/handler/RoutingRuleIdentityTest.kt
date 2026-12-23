package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig.PREF_ROUTING_RULESET
import pro.depworks.frostmost.dto.entities.RulesetItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import java.util.UUID

class RoutingRuleIdentityTest : MmkvStorageTestCase() {
    @Test
    fun legacyRulesReceiveIdsInOneWriteAndKeepTheirOrderAndFields() {
        settingsValues[PREF_ROUTING_RULESET] = """
            [{"remarks":"A","locked":true,"domain":["a.test"]},
             {"id":"existing","remarks":"B","enabled":false},
             {"id":"","remarks":"C","port":"443"}]
        """.trimIndent()
        val before = MmkvManager.decodeRoutingRulesets()!!
        val rules = SettingsManager.getRoutingRulesets()
        assertEquals(3, rules.map { it.id }.distinct().size)
        UUID.fromString(rules.first().id)
        UUID.fromString(rules.last().id)
        assertEquals("existing", rules[1].id)
        assertEquals(before, rules.mapIndexed { i, rule -> rule.copy(id = before[i].id) })
        assertEquals(rules, SettingsManager.getRoutingRulesets())
        verify(settings).encode(eq(PREF_ROUTING_RULESET), any<String>())
    }

    @Test
    fun moveToggleSaveAndRemoveResolveTheLatestOrder() {
        assertTrue(SettingsManager.resetRoutingRulesets("""[{"id":"a"},{"id":"b"}]"""))
        SettingsManager.moveRoutingRule("a", "b")
        SettingsManager.setRoutingRuleEnabled("b", false)
        assertTrue(SettingsManager.saveRoutingRuleset("a", RulesetItem(id = "b", remarks = "edited")))
        assertEquals(listOf("b", "a"), SettingsManager.getRoutingRulesets().map { it.id })
        assertEquals("edited", SettingsManager.getRoutingRuleset("a")?.remarks)
        assertTrue(SettingsManager.removeRoutingRuleset("a"))
        assertNull(SettingsManager.getRoutingRuleset("a"))
        assertFalse(SettingsManager.removeRoutingRuleset("a"))
        assertFalse(SettingsManager.saveRoutingRuleset("a", RulesetItem()))
        assertEquals(listOf(RulesetItem(id = "b", enabled = false)), SettingsManager.getRoutingRulesets())
        assertTrue(SettingsManager.saveRoutingRuleset(null, RulesetItem(remarks = "new")))
        assertEquals("new", SettingsManager.getRoutingRulesets().first().remarks)
    }

    @Test
    fun importAssignsIdsBeforeOpeningListAndAvoidsCollisionsWithLockedRules() {
        assertTrue(SettingsManager.resetRoutingRulesets("""[{"id":"keep","locked":true}]"""))
        assertTrue(SettingsManager.resetRoutingRulesets("""[{"id":"keep"},{}]"""))
        assertTrue(SettingsManager.addRoutingRulesets("""[{"id":"keep"},{}]"""))
        val rules = MmkvManager.decodeRoutingRulesets()!!
        assertEquals("keep", rules.first().id)
        assertEquals(5, rules.map { it.id }.distinct().size)
        assertTrue(rules.all { it.id.isNotBlank() })
    }
}
