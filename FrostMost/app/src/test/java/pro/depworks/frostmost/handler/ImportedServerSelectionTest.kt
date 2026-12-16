package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ImportedServerSelectionTest : MmkvStorageTestCase() {
    @Test
    fun firstImportSelectsTheFirstPublishedServer() {
        val profiles = linkedMapOf(
            "last" to ProfileItem.create(EConfigType.VMESS),
            "middle" to ProfileItem.create(EConfigType.VMESS),
            "first" to ProfileItem.create(EConfigType.VMESS),
        )

        MmkvManager.saveServerProfiles(profiles, emptyMap(), "subscription", append = false)

        assertEquals(listOf("first", "middle", "last"), MmkvManager.decodeServerList("subscription"))
        assertEquals("first", MmkvManager.getSelectServer())
    }
}
