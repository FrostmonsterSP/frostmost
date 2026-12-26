package pro.depworks.frostmost.handler

import android.content.Context
import android.content.Intent
import android.util.Log
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.mock
import pro.depworks.frostmost.core.LauncherManager

class SessionRecordTest : MmkvStorageTestCase() {
    @Test
    fun aVersionThatRecordedNothingIsToldFromASessionThatIsOff() {
        assertNull(MmkvManager.decodeSessionOn())
        MmkvManager.encodeSessionOn(true)
        assertEquals(true, MmkvManager.decodeSessionOn())
        MmkvManager.encodeSessionOn(false)
        assertEquals(false, MmkvManager.decodeSessionOn())
        MmkvManager.encodeSessionOn(null)
        assertNull(MmkvManager.decodeSessionOn())
    }

    /** The daemon can be dead by then, and nobody else would record the user's decision. */
    @Test
    fun aStopByTheUserIsRecordedBeforeTheServiceAnswers() {
        MmkvManager.encodeSessionOn(true)
        mockStatic(Log::class.java).use {
            mockConstruction(Intent::class.java).use { LauncherManager.stopService(mock<Context>()) }
        }
        assertEquals(false, MmkvManager.decodeSessionOn())
    }

    @Test
    fun aRestartKeepsTheSessionOn() {
        MmkvManager.encodeSessionOn(true)
        mockStatic(Log::class.java).use {
            mockConstruction(Intent::class.java).use { LauncherManager.restartService(mock<Context>()) }
        }
        assertEquals(true, MmkvManager.decodeSessionOn())
    }

    @Test
    fun aResetOfTheSettingsKeepsTheRecord() {
        MmkvManager.encodeSessionOn(true)
        SettingsManager.resetSettings()
        assertEquals(true, MmkvManager.decodeSessionOn())
    }
}
