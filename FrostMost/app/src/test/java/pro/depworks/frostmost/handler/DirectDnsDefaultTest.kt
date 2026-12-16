package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DirectDnsDefaultTest : MmkvStorageTestCase() {

    @Test
    fun directDnsIsCloudflareUntilTheUserSetsAnother() {
        assertEquals(listOf("1.1.1.1"), SettingsManager.getDomesticDnsServers())
    }

    @Test
    fun aStoredServerIsKept() {
        settingsValues[AppConfig.PREF_DOMESTIC_DNS] = "223.5.5.5"

        assertEquals(listOf("223.5.5.5"), SettingsManager.getDomesticDnsServers())
    }
}
