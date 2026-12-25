package pro.depworks.frostmost.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.AppConfig

class TileStateTest {
    @Test
    fun theTileFollowsTheDaemon() {
        assertEquals(TileState.ON, tileState(TileState.CONNECTING, AppConfig.MSG_STATE_START_SUCCESS))
        assertEquals(TileState.ON, tileState(TileState.OFF, AppConfig.MSG_STATE_RUNNING))
        assertEquals(TileState.FAILED, tileState(TileState.CONNECTING, AppConfig.MSG_STATE_START_FAILURE))
        assertEquals(TileState.RECOVERING, tileState(TileState.ON, AppConfig.MSG_STATE_RELOADING))
        assertEquals(TileState.ON, tileState(TileState.RECOVERING, AppConfig.MSG_STATE_RELOADED))
        assertEquals(TileState.LOST, tileState(TileState.RECOVERING, AppConfig.MSG_STATE_LOST))
        assertEquals(TileState.OFF, tileState(TileState.ON, AppConfig.MSG_STATE_STOP_SUCCESS))
    }

    @Test
    fun theStopAfterAFailureKeepsTheReason() {
        for (reason in listOf(TileState.FAILED, TileState.LOST)) {
            assertNull(tileState(reason, AppConfig.MSG_STATE_STOP_SUCCESS))
            assertNull(tileState(reason, AppConfig.MSG_STATE_NOT_RUNNING))
        }
    }

    @Test
    fun otherMessagesChangeNothing() {
        assertNull(tileState(TileState.ON, AppConfig.MSG_MEASURE_DELAY_RESULT))
        assertNull(tileState(TileState.ON, 0))
    }

    @Test
    fun aTapStopsWhateverIsRunningOrStarting() {
        assertTrue(TileState.CONNECTING.active && TileState.ON.active && TileState.RECOVERING.active)
        assertFalse(TileState.OFF.active || TileState.FAILED.active || TileState.LOST.active)
    }
}
