package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SelectedProfileResolverTest : MmkvStorageTestCase() {
    @Test
    fun resolvesThePersistedProfileByGuid() {
        val profile = ProfileItem.create(EConfigType.VLESS).apply {
            remarks = "Saved test server"
            server = "selected.example.invalid"
            serverPort = "443"
        }
        MmkvManager.encodeServerConfig("selected", profile)
        MmkvManager.encodeServerConfig("other", ProfileItem.create(EConfigType.VMESS))
        val indexBefore = mainValues.toMap()

        assertEquals(SelectedProfileResolver.Result.Found("selected", profile), SelectedProfileResolver.resolve())
        assertEquals(indexBefore, mainValues)
    }

    @Test
    fun missingOrBlankSelectionDoesNotSelectAnIndexedProfile() {
        MmkvManager.encodeServerConfig("other", ProfileItem.create(EConfigType.VMESS))
        mainValues.remove("SELECTED_SERVER")
        val indexBefore = mainValues.toMap()

        assertEquals(SelectedProfileResolver.Result.MissingSelection, SelectedProfileResolver.resolve())
        assertEquals(indexBefore, mainValues)

        for (blank in listOf("", "   ")) {
            mainValues["SELECTED_SERVER"] = blank

            assertEquals(SelectedProfileResolver.Result.MissingSelection, SelectedProfileResolver.resolve())
            assertEquals(indexBefore + ("SELECTED_SERVER" to blank), mainValues)
        }
    }

    @Test
    fun danglingSelectionKeepsTheOriginalGuid() {
        MmkvManager.setSelectServer("missing")
        val indexBefore = mainValues.toMap()

        assertEquals(SelectedProfileResolver.Result.MissingProfile("missing"), SelectedProfileResolver.resolve())
        assertEquals(indexBefore, mainValues)
    }
}
