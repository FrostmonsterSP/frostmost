package pro.depworks.frostmost.handler

import android.util.Log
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

        val added = SettingsManager.addRoutingRulesets(GROUP, """[{"remark":"n/a","outboundTag":"direct"}]""")

        assertTrue(added)
        val stored = GroupSettings.rules(GROUP).rules
        assertEquals(3, stored.size)
        assertEquals(listOf("a", "b"), stored.subList(0, 2).map { it.id })
        assertEquals("locked", stored[0].remarks)
        assertEquals("mine", stored[1].remarks)
    }

    @Test
    fun autoEnablesAndUnlocksTheNewSet() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())

        SettingsManager.addRoutingRulesets(GROUP, """[{"id":"","remarks":"new","outboundTag":"direct","enabled":false,"locked":true}]""")

        val stored = GroupSettings.rules(GROUP).rules
        val incoming = stored.last()
        assertTrue(incoming.enabled)
        assertFalse(incoming.locked == true)
        assertNotNull(incoming.id)
        assertTrue(incoming.id.isNotBlank())
    }

    @Test
    fun invalidJsonLeavesStorageUntouched() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())
        val before = settingsValues.toMap()

        mockStatic(Log::class.java).use {
            assertFalse(SettingsManager.addRoutingRulesets(GROUP, "not json {"))
        }

        assertEquals(before, settingsValues.toMap())
        assertEquals(2, GroupSettings.rules(GROUP).rules.size)
    }

    @Test
    fun emptyOrNullJsonLeavesStorageUntouched() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())
        val before = settingsValues.toMap()

        assertFalse(SettingsManager.addRoutingRulesets(GROUP, ""))
        assertFalse(SettingsManager.addRoutingRulesets(GROUP, null))
        assertFalse(SettingsManager.addRoutingRulesets(GROUP, "[]"))

        assertEquals(before, settingsValues.toMap())
    }

    @Test
    fun addsToEmptyRulesets() {
        // No stored rulesets yet: the incoming set becomes the only one.
        val result = SettingsManager.addRoutingRulesets(GROUP, """[{"remarks":"first","outboundTag":"proxy"}]""")
        assertTrue(result)
        assertEquals(1, GroupSettings.rules(GROUP).rules.size)
    }

    @Test
    fun preservesExistingFieldValuesExactly() {
        MmkvManager.encodeRoutingRulesets(existing().toMutableList())

        SettingsManager.addRoutingRulesets(GROUP, """[{"remarks":"extra","outboundTag":"direct"}]""")

        val stored = GroupSettings.rules(GROUP).rules
        assertEquals(existing(), stored.subList(0, 2))
    }

    private companion object {
        const val GROUP = "provider"
    }
}
