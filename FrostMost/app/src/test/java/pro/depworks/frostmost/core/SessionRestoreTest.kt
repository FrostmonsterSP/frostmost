package pro.depworks.frostmost.core

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SessionRestoreTest {
    private fun restores(
        enabled: Boolean = true,
        wasOn: Boolean?,
        appUpdated: Boolean = false,
        choseAutoStart: Boolean = false,
    ) = shouldRestoreSession(enabled, wasOn, appUpdated, choseAutoStart)

    @Test
    fun aSessionThatWasOnComesBackAfterARebootAndAnUpdate() {
        assertTrue(restores(wasOn = true))
        assertTrue(restores(wasOn = true, appUpdated = true))
    }

    @Test
    fun aSessionThatWasOffStaysOff() {
        for (updated in listOf(false, true)) {
            assertFalse(restores(wasOn = false, appUpdated = updated, choseAutoStart = true))
        }
    }

    @Test
    fun theSettingTurnsItOff() {
        assertFalse(restores(enabled = false, wasOn = true))
        assertFalse(restores(enabled = false, wasOn = true, appUpdated = true))
    }

    /** The versions before this one recorded nothing, and the first event after their update must not lose the VPN. */
    @Test
    fun anUpdateFromAVersionWithoutARecordFollowsTheOldSetting() {
        assertTrue(restores(wasOn = null, appUpdated = true, choseAutoStart = true))
        assertFalse(restores(wasOn = null, appUpdated = true, choseAutoStart = false))
    }

    @Test
    fun aRebootWithoutARecordStartsNothing() {
        assertFalse(restores(wasOn = null, choseAutoStart = true))
    }
}
