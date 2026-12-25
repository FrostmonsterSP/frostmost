package pro.depworks.frostmost.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StartDecisionTest {
    @Test
    fun anIdleServiceStarts() {
        assertEquals(StartDecision.START, startDecision(coreRunning = false, startInFlight = false, recovering = false))
    }

    @Test
    fun aRunningCoreIsLeftAlone() {
        assertEquals(StartDecision.ALREADY_RUNNING, startDecision(coreRunning = true, startInFlight = false, recovering = false))
    }

    @Test
    fun aSecondStartWaitsForTheFirst() {
        assertEquals(StartDecision.IGNORE, startDecision(coreRunning = false, startInFlight = true, recovering = false))
        assertEquals(StartDecision.IGNORE, startDecision(coreRunning = true, startInFlight = true, recovering = false))
    }

    @Test
    fun aRecoveryIsNotInterrupted() {
        // The core is down between two attempts, which must not read as "nothing runs".
        assertEquals(StartDecision.IGNORE, startDecision(coreRunning = false, startInFlight = false, recovering = true))
        assertEquals(StartDecision.IGNORE, startDecision(coreRunning = true, startInFlight = false, recovering = true))
    }

    @Test
    fun reasonsSurviveTheTripAndUnknownOnesAreNamedSo() {
        StartFailure.entries.forEach { assertEquals(it, StartFailure.fromCode(it.name)) }
        LostReason.entries.forEach { assertEquals(it, LostReason.fromCode(it.name)) }
        assertEquals(StartFailure.UNKNOWN, StartFailure.fromCode(null))
        assertEquals(StartFailure.UNKNOWN, StartFailure.fromCode(""))
        assertEquals(StartFailure.UNKNOWN, StartFailure.fromCode("vless://secret"))
    }

    @Test
    fun onlyAFailureThatNamesItsReasonKeepsIt() {
        assertEquals(StartFailure.CONFIG_INVALID, startFailureOf(CoreStartException(StartFailure.CONFIG_INVALID, "x")))
        assertEquals(StartFailure.CORE_FAILED, startFailureOf(IllegalStateException("native")))
    }
}
