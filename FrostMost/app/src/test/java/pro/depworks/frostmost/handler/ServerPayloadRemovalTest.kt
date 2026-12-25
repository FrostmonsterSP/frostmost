package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ServerPayloadRemovalTest : MmkvStorageTestCase() {

    private fun store(vararg guids: String) {
        mainValues["SUB_SERVERS_group"] = guids.joinToString(",", "[", "]") { "\"$it\"" }
        guids.forEach {
            profileValues[it] = """{"configType":"CUSTOM","subscriptionId":"group"}"""
            affiliationValues[it] = """{"testDelayMillis":5}"""
            rawValues[it] = "{}"
        }
    }

    @Test
    fun deletingAServerRemovesItsRawConfigurationToo() {
        store("a", "b")

        MmkvManager.removeServer("a")

        assertEquals(setOf("b"), profileValues.keys)
        assertEquals(setOf("b"), affiliationValues.keys)
        assertEquals(setOf("b"), rawValues.keys)
        assertEquals("""["b"]""", mainValues["SUB_SERVERS_group"])
    }

    @Test
    fun deletingAGroupRemovesEveryPayloadAndTheSelection() {
        store("a", "b")
        mainValues["SELECTED_SERVER"] = "b"

        MmkvManager.removeServerViaSubid("group")

        assertEquals(emptySet<String>(), profileValues.keys + affiliationValues.keys + rawValues.keys)
        assertNull(mainValues["SELECTED_SERVER"])
    }

    @Test
    fun deletingAGroupKeepsASelectionFromAnotherGroup() {
        store("a")
        mainValues["SELECTED_SERVER"] = "other"

        MmkvManager.removeServerViaSubid("group")

        assertEquals("other", mainValues["SELECTED_SERVER"])
    }

    @Test
    fun cleanupRemovesRawConfigurationsLeftByOlderVersions() {
        store("a")
        rawValues["deleted-earlier"] = "{}"

        assertEquals(0, MmkvManager.removeOrphanedServerProfiles())

        assertEquals(setOf("a"), rawValues.keys)
    }

    @Test
    fun cleanupKeepsRawConfigurationsWhenNoProfileCanBeRead() {
        rawValues["a"] = "{}"

        MmkvManager.removeOrphanedServerProfiles()

        assertEquals(setOf("a"), rawValues.keys)
    }
}
