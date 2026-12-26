package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig

/** The interface, the daemon with the core and the background tasks are three processes with one proxy port. */
class RuntimeSocksPortTest : MmkvStorageTestCase() {
    @BeforeEach
    fun chooseTheDynamicPort() {
        whenever(settings.decodeBool(eq(AppConfig.PREF_DYNAMIC_SOCKS_PORT), any())).thenReturn(true)
    }

    @Test
    fun aPortChosenByAnotherProcessIsTheOneUsedHere() {
        SettingsManager.getSocksPort()
        // What the daemon does at its next start of the core.
        settingsValues[KEY] = "23456"
        assertEquals(23456, SettingsManager.getSocksPort())
    }

    @Test
    fun aNewPortIsKeptForTheOtherProcesses() {
        SettingsManager.refreshRuntimeSocksPort()
        val stored = settingsValues.getValue(KEY).toInt()
        assertTrue(stored in 10000 until 65535)
        assertEquals(stored, SettingsManager.getSocksPort())
        assertEquals(stored, SettingsManager.getSocksPort())
    }

    @Test
    fun beforeTheFirstStartThePortIsStillOneForEveryone() {
        val first = SettingsManager.getSocksPort()
        assertEquals(first.toString(), settingsValues[KEY])
    }

    private companion object {
        const val KEY = "runtime_socks_port"
    }
}
