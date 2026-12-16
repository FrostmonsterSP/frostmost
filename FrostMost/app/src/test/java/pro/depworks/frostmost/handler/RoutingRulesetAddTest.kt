package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.entities.RulesetItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The `routing` deep link appends a downloaded ruleset to the existing ones; it must not replace the
 * unlocked sets the way `resetRoutingRulesets` does, must leave every existing set byte-for-byte
 * intact, and must enable (and unlock) only the incoming sets.
 */
class RoutingRulesetAddTest {
    private val existing = listOf(
        RulesetItem(id = "a", remarks = "locked", enabled = false, locked = true),
        RulesetItem(id = "b", remarks = "unlocked-off", enabled = false, locked = false),
        RulesetItem(id = "c", remarks = "unlocked-on", enabled = true, locked = null),
    )

    private val incoming = listOf(
        RulesetItem(remarks = "new-a", outboundTag = "direct", enabled = false, locked = false),
        RulesetItem(remarks = "new-b", outboundTag = "proxy", enabled = true, locked = true),
    )

    @Test
    fun appendsIncomingWithoutDroppingExisting() {
        val merged = RoutingRulesetAdd.merge(existing, incoming)
        assertEquals(existing.size + incoming.size, merged.size)
        // Every existing set is preserved, including the unlocked ones that reset-mode would drop.
        assertEquals(existing, merged.subList(0, existing.size))
    }

    @Test
    fun enablesAndUnlocksIncomingSets() {
        val merged = RoutingRulesetAdd.merge(existing, incoming)
        val added = merged.subList(existing.size, merged.size)
        assertTrue(added.all { it.enabled }, "every incoming set must be enabled")
        assertTrue(added.all { it.locked != true }, "every incoming set must be unlocked")
    }

    @Test
    fun assignsFreshIdsToIncomingSets() {
        val merged = RoutingRulesetAdd.merge(existing, incoming)
        val added = merged.subList(existing.size, merged.size)
        assertTrue(added.all { it.id.isNotBlank() }, "every incoming set must have an id")
        // ids must not collide with each other or with existing sets.
        val allIds = merged.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size, "ids must be unique")
    }

    @Test
    fun preservesExistingFieldValuesExactly() {
        // The remarks, enable flag, lock and rule body of an existing set must survive unchanged.
        val merged = RoutingRulesetAdd.merge(existing, incoming)
        assertEquals("locked", merged[0].remarks)
        assertEquals(true, merged[0].locked)
        assertEquals("unlocked-off", merged[1].remarks)
        assertEquals(false, merged[1].enabled)
        assertEquals("unlocked-on", merged[2].remarks)
        assertEquals(true, merged[2].enabled)
    }

    @Test
    fun incomingWithNoSetsLeavesExistingUntouched() {
        val merged = RoutingRulesetAdd.merge(existing, emptyList())
        assertEquals(existing, merged)
    }

    @Test
    fun doesNotReuseExistingIdsForIncoming() {
        val merged = RoutingRulesetAdd.merge(existing, emptyList())
        assertEquals(existing, merged)
        val incomingOnly = RoutingRulesetAdd.merge(emptyList(), incoming)
        assertNotEquals(existing[0].id, incomingOnly[0].id)
    }
}
