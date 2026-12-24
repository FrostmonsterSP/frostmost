package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.dto.ConnectionSpeed

class SpeedNotificationLoopTest {
    private fun runs(interactive: Boolean?, inNotification: Boolean = true, watched: Boolean = false) =
        NotificationManager.shouldRunSpeedLoop(interactive, inNotification, watched)

    @Test
    fun loopDoesNotStartWhileTheScreenIsOff() {
        assertFalse(runs(interactive = false, inNotification = true, watched = true))
    }

    @Test
    fun loopStartsWhileTheScreenIsOn() {
        assertTrue(runs(interactive = true))
    }

    @Test
    fun unknownScreenStateKeepsThePreviousBehaviour() {
        assertTrue(runs(interactive = null))
    }

    @Test
    fun loopNeedsTheNotificationOrTheVisibleHomeScreen() {
        assertTrue(runs(interactive = true, inNotification = false, watched = true))
        assertFalse(runs(interactive = true, inNotification = false, watched = false))
    }

    @Test
    fun sampleIsPerSecond() {
        assertEquals(
            ConnectionSpeed(uplinkBytesPerSecond = 100, downlinkBytesPerSecond = 2000, startedAtElapsedMillis = 7),
            NotificationManager.speedSample(uplink = 300, downlink = 6000, intervalMillis = 3000, startedAt = 7),
        )
    }

    @Test
    fun sampleAfterAPauseOrWithoutAnIntervalIsZero() {
        val zero = ConnectionSpeed(0, 0, 7)
        assertEquals(zero, NotificationManager.speedSample(300, 6000, intervalMillis = 60_000, startedAt = 7))
        assertEquals(zero, NotificationManager.speedSample(300, 6000, intervalMillis = 0, startedAt = 7))
    }
}
