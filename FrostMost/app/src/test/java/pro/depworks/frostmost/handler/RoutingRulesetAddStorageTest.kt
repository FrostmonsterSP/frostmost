package pro.depworks.frostmost.handler

import android.util.Log
import pro.depworks.frostmost.AppConfig.PREF_ROUTING_RULESET
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.util.JsonUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic

/**
 * `fmost://routing/…` appends its downloaded set to the stored rulesets. Unlike the clipboard/qr
 * import (`resetRoutingRulesets`), it keeps the user's unlocked sets, and it validates the JSON
 * before touching storage so a bad payload leaves the rules exactly as they were.
 *
 * Storage comes from [MmkvStorageTestCase] (static handles, one shared stub).
 */
class RoutingRulesetAddStorageTest : MmkvStorageTestCase() {
    private fun existing(): List<RulesetItem> = listOf(
        RulesetItem(id = "a", remarks = "locked", enabled = false, locked = true),
        RulesetItem(id = "b", remarks = "mine", enabled = false, locked = false),
    )

    @Test
    fun appendsNewSetWithoutDroppingUnlockedOnes() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())

        val added = SettingsManager.addRoutingRulesets(
            """[{"remark":"n/a","outboundTag":"direct"}]""",
        )

        assertTrue(added)
        val stored = MmkvManager.decodeRoutingRulesets()!!
        assertEquals(3, stored.size)
        assertEquals(listOf("a", "b"), stored.subList(0, 2).map { it.id })
        assertEquals("locked", stored[0].remarks)
        assertEquals("mine", stored[1].remarks)
    }

    @Test
    fun autoEnablesAndUnlocksTheNewSet() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())

        SettingsManager.addRoutingRulesets(
            """[{"id":"","remarks":"new","outboundTag":"direct","enabled":false,"locked":true}]""",
        )

        val stored = MmkvManager.decodeRoutingRulesets()!!
        val incoming = stored.last()
        assertTrue(incoming.enabled)
        assertFalse(incoming.locked == true)
        assertNotNull(incoming.id)
        assertTrue(incoming.id.isNotBlank())
    }

    @Test
    fun invalidJsonLeavesStorageUntouched() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())
        val before = settingsValues[PREF_ROUTING_RULESET]

        mockStatic(Log::class.java).use {
            assertFalse(SettingsManager.addRoutingRulesets("not json {"))
        }

        assertEquals(before, settingsValues[PREF_ROUTING_RULESET])
        assertEquals(2, MmkvManager.decodeRoutingRulesets()!!.size)
    }

    @Test
    fun emptyOrNullJsonLeavesStorageUntouched() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())
        val before = settingsValues[PREF_ROUTING_RULESET]

        assertFalse(SettingsManager.addRoutingRulesets(""))
        assertFalse(SettingsManager.addRoutingRulesets(null))
        assertFalse(SettingsManager.addRoutingRulesets("[]"))

        assertEquals(before, settingsValues[PREF_ROUTING_RULESET])
    }

    @Test
    fun addsToEmptyRulesets() {
        // No stored rulesets yet: the incoming set becomes the only one.
        val result = SettingsManager.addRoutingRulesets(
            """[{"remarks":"first","outboundTag":"proxy"}]""",
        )
        assertTrue(result)
        assertEquals(1, MmkvManager.decodeRoutingRulesets()!!.size)
    }

    @Test
    fun preservesExistingFieldValuesExactly() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())

        SettingsManager.addRoutingRulesets("""[{"remarks":"extra","outboundTag":"direct"}]""")

        val stored = MmkvManager.decodeRoutingRulesets()!!
        assertEquals(existing(), stored.subList(0, 2))
    }
}
