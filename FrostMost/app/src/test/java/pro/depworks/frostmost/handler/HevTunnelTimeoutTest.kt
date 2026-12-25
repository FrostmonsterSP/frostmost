package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig

class HevTunnelTimeoutTest : MmkvStorageTestCase() {
    @BeforeEach
    fun storeFlags() {
        whenever(settings.encode(any<String>(), any<Boolean>())).thenAnswer {
            settingsValues[it.getArgument(0)] = it.getArgument<Boolean>(1).toString()
            true
        }
        whenever(settings.decodeBool(any(), any())).thenAnswer {
            settingsValues[it.getArgument(0)]?.toBoolean() ?: it.getArgument<Boolean>(1)
        }
    }

    private fun stored() = settingsValues[AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT]

    @Test
    fun aSilentTcpConnectionLivesAsLongAsInTheCore() {
        assertEquals(1800 to 60, SettingsManager.getHevTunnelTimeouts())
    }

    @Test
    fun aStoredValueIsUsedAndAnUnreadablePartIsReplaced() {
        settingsValues[AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT] = "120, 30"
        assertEquals(120 to 30, SettingsManager.getHevTunnelTimeouts())

        settingsValues[AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT] = "abc"
        assertEquals(1800 to 60, SettingsManager.getHevTunnelTimeouts())
    }

    /** Every version up to 1.0.2rc4 wrote its default into the storage. */
    @Test
    fun theOldDefaultIsReplacedOnce() {
        settingsValues[AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT] = "300,60"
        SettingsManager.migrateHevTunnelTimeout()
        assertEquals("1800,60", stored())

        settingsValues[AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT] = "300,60"
        SettingsManager.migrateHevTunnelTimeout()
        assertEquals("300,60", stored())
    }

    @Test
    fun aValueOfTheUserIsKept() {
        settingsValues[AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT] = "600,60"
        SettingsManager.migrateHevTunnelTimeout()
        assertEquals("600,60", stored())
    }
}
