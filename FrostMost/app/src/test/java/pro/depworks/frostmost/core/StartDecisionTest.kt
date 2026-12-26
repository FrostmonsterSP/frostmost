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
        assertEquals(StartDecision.STARTING, startDecision(coreRunning = false, startInFlight = true, recovering = false))
        assertEquals(StartDecision.STARTING, startDecision(coreRunning = true, startInFlight = true, recovering = false))
    }

    @Test
    fun aRecoveryIsNotInterrupted() {
        // The core is down between two attempts, which must not read as "nothing runs".
        assertEquals(StartDecision.RECOVERING, startDecision(coreRunning = false, startInFlight = false, recovering = true))
        assertEquals(StartDecision.RECOVERING, startDecision(coreRunning = true, startInFlight = false, recovering = true))
    }

    @Test
    fun theServicesOwnConfirmationNeverStartsAnything() {
        assertEquals(StartDecision.CONFIRMED, startDecision(coreRunning = true, startInFlight = false, recovering = false, confirmation = true))
        assertEquals(StartDecision.STALE, startDecision(coreRunning = false, startInFlight = false, recovering = false, confirmation = true))
        assertEquals(StartDecision.STARTING, startDecision(coreRunning = false, startInFlight = true, recovering = false, confirmation = true))
        assertEquals(StartDecision.RECOVERING, startDecision(coreRunning = false, startInFlight = false, recovering = true, confirmation = true))
    }

    @Test
    fun androidMayRestartOnlyASessionThatIsUp() {
        assertEquals(
            setOf(StartDecision.ALREADY_RUNNING, StartDecision.RECOVERING, StartDecision.CONFIRMED),
            StartDecision.entries.filter { it.sticky }.toSet(),
        )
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
