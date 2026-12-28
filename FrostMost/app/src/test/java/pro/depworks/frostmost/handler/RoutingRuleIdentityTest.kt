package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig.PREF_ROUTING_RULESET
import pro.depworks.frostmost.dto.entities.RulesetItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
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
        val rules = SettingsManager.getRoutingRulesets(GROUP)
        assertEquals(3, rules.map { it.id }.distinct().size)
        UUID.fromString(rules.first().id)
        UUID.fromString(rules.last().id)
        assertEquals("existing", rules[1].id)
        assertEquals(before, rules.mapIndexed { i, rule -> rule.copy(id = before[i].id) })
        assertEquals(rules, SettingsManager.getRoutingRulesets(GROUP))
        verify(settings).encode(any<String>(), any<String>())
    }

    @Test
    fun moveToggleSaveAndRemoveResolveTheLatestOrder() {
        assertTrue(SettingsManager.resetRoutingRulesets(GROUP, """[{"id":"a"},{"id":"b"}]"""))
        SettingsManager.moveRoutingRule(GROUP, "a", "b")
        SettingsManager.setRoutingRuleEnabled(GROUP, "b", false)
        assertTrue(SettingsManager.saveRoutingRuleset(GROUP, "a", RulesetItem(id = "b", remarks = "edited")))
        assertEquals(listOf("b", "a"), SettingsManager.getRoutingRulesets(GROUP).map { it.id })
        assertEquals("edited", SettingsManager.getRoutingRuleset(GROUP, "a")?.remarks)
        assertTrue(SettingsManager.removeRoutingRuleset(GROUP, "a"))
        assertNull(SettingsManager.getRoutingRuleset(GROUP, "a"))
        assertFalse(SettingsManager.removeRoutingRuleset(GROUP, "a"))
        assertFalse(SettingsManager.saveRoutingRuleset(GROUP, "a", RulesetItem()))
        assertEquals(listOf(RulesetItem(id = "b", enabled = false)), SettingsManager.getRoutingRulesets(GROUP))
        assertTrue(SettingsManager.saveRoutingRuleset(GROUP, null, RulesetItem(remarks = "new")))
        assertEquals("new", SettingsManager.getRoutingRulesets(GROUP).first().remarks)
    }

    @Test
    fun importAssignsIdsBeforeOpeningListAndAvoidsCollisionsWithLockedRules() {
        assertTrue(SettingsManager.resetRoutingRulesets(GROUP, """[{"id":"keep","locked":true}]"""))
        assertTrue(SettingsManager.resetRoutingRulesets(GROUP, """[{"id":"keep"},{}]"""))
        assertTrue(SettingsManager.addRoutingRulesets(GROUP, """[{"id":"keep"},{}]"""))
        val rules = GroupSettings.rules(GROUP).rules
        assertEquals("keep", rules.first().id)
        assertEquals(5, rules.map { it.id }.distinct().size)
        assertTrue(rules.all { it.id.isNotBlank() })
    }

    private companion object {
        const val GROUP = "provider"
    }
}
