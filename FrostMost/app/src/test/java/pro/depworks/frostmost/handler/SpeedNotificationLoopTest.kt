package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SpeedNotificationLoopTest {
    @Test
    fun loopDoesNotStartWhileTheScreenIsOff() {
        assertFalse(NotificationManager.shouldRunSpeedLoop(interactive = false))
    }

    @Test
    fun loopStartsWhileTheScreenIsOn() {
        assertTrue(NotificationManager.shouldRunSpeedLoop(interactive = true))
    }

    @Test
    fun unknownScreenStateKeepsThePreviousBehaviour() {
        assertTrue(NotificationManager.shouldRunSpeedLoop(interactive = null))
    }
}
