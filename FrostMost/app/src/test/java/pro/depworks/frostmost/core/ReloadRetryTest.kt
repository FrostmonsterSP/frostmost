package pro.depworks.frostmost.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReloadRetryTest {
    private var attempts = 0

    @Test
    fun theFirstSuccessEndsIt() = runTest {
        val outcome = retryReload(stillCurrent = { true }, hasNetwork = { true }, reload = { attempts++; true })
        assertEquals(ReloadOutcome.RELOADED, outcome)
        assertEquals(1, attempts)
        assertEquals(0, currentTime)
    }

    @Test
    fun theThirdAttemptComesAfterTwoAndFiveSeconds() = runTest {
        val at = mutableListOf<Long>()
        val outcome = retryReload(stillCurrent = { true }, hasNetwork = { true }, reload = { at += currentTime; at.size == 3 })
        assertEquals(ReloadOutcome.RELOADED, outcome)
        assertEquals(listOf(0L, 2_000L, 7_000L), at)
    }

    @Test
    fun threeFailuresGiveUp() = runTest {
        val outcome = retryReload(stillCurrent = { true }, hasNetwork = { true }, reload = { attempts++; false })
        assertEquals(ReloadOutcome.GAVE_UP, outcome)
        assertEquals(3, attempts)
    }

    @Test
    fun aStopBetweenAttemptsLeavesTheCoreDown() = runTest {
        val outcome = retryReload(stillCurrent = { attempts == 0 }, hasNetwork = { true }, reload = { attempts++; false })
        assertEquals(ReloadOutcome.ABANDONED, outcome)
        assertEquals(1, attempts)
    }

    @Test
    fun aStopDuringTheReloadIsNotReportedAsSuccess() = runTest {
        val outcome = retryReload(stillCurrent = { attempts == 0 }, hasNetwork = { true }, reload = { attempts++; true })
        assertEquals(ReloadOutcome.ABANDONED, outcome)
    }

    @Test
    fun withoutANetworkNoAttemptIsSpentAndNothingIsLost() = runTest {
        assertEquals(
            ReloadOutcome.OFFLINE,
            retryReload(stillCurrent = { true }, hasNetwork = { false }, reload = { attempts++; false }),
        )
        assertEquals(0, attempts)
        // The network went away during the last attempt: that is not the reason to turn the VPN off.
        assertEquals(
            ReloadOutcome.OFFLINE,
            retryReload(stillCurrent = { true }, hasNetwork = { attempts < 3 }, reload = { attempts++; false }),
        )
        assertEquals(3, attempts)
    }

    @Test
    fun aNewerHandoverCancelsTheWait() = runTest {
        val job = async { retryReload(stillCurrent = { true }, hasNetwork = { true }, reload = { attempts++; false }) }
        runCurrent()
        job.cancelAndJoin()
        testScheduler.advanceUntilIdle()
        assertTrue(job.isCancelled)
        assertEquals(1, attempts)
    }
}
