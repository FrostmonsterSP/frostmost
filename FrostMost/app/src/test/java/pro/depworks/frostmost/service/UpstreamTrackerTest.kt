package pro.depworks.frostmost.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.service.UpstreamTracker.Companion.HANDOVER_DEBOUNCE_MS
import pro.depworks.frostmost.service.UpstreamTracker.Companion.HANDOVER_MIN_INTERVAL_MS

@OptIn(ExperimentalCoroutinesApi::class)
class UpstreamTrackerTest {
    private val wifi = UpstreamFingerprint(setOf(1), notMetered = true, notRoaming = true, notSuspended = true)
    private val cellular = UpstreamFingerprint(setOf(0), notMetered = false, notRoaming = true, notSuspended = true)

    private class Fixture(test: TestScope) {
        val underlying = mutableListOf<String?>()
        val handovers = mutableListOf<Long>()
        private val scheduler = test.testScheduler
        val tracker = UpstreamTracker<String>(
            scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler)),
            clock = { scheduler.currentTime },
            onUnderlyingNetworkChanged = { underlying += it },
            onHandover = { handovers += scheduler.currentTime },
        ).also { it.start() }
    }

    @Test
    fun firstUpstreamIsPassedOnWithoutReload() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        advanceUntilIdle()
        assertEquals(listOf<String?>("A"), f.underlying)
        assertEquals(emptyList<Long>(), f.handovers)
    }

    @Test
    fun repeatedAvailableForTheSameUpstreamIsIgnored() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.available("A")
        advanceUntilIdle()
        assertEquals(listOf<String?>("A"), f.underlying)
        assertEquals(emptyList<Long>(), f.handovers)
    }

    @Test
    fun newUpstreamReloadsAfterTheDebounce() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.available("B")
        assertEquals(listOf<String?>("A", "B"), f.underlying)

        advanceTimeBy(HANDOVER_DEBOUNCE_MS - 1)
        runCurrent()
        assertEquals(emptyList<Long>(), f.handovers)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(HANDOVER_DEBOUNCE_MS), f.handovers)
    }

    @Test
    fun capabilityUpdatesArePassedOnOnlyWhenWhatTheVpnInheritsChanges() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.capabilitiesChanged("A", wifi)
        // Signal strength or bandwidth only: same fingerprint.
        f.tracker.capabilitiesChanged("A", wifi)
        f.tracker.capabilitiesChanged("A", wifi)
        f.tracker.capabilitiesChanged("A", wifi.copy(notMetered = false))
        assertEquals(listOf<String?>("A", "A", "A"), f.underlying)
    }

    @Test
    fun capabilityUpdatesOfAnotherNetworkAreIgnored() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.capabilitiesChanged("B", cellular)
        assertEquals(listOf<String?>("A"), f.underlying)
    }

    @Test
    fun aNewUpstreamGetsItsCapabilitiesPassedOnAgain() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.capabilitiesChanged("A", wifi)
        f.tracker.available("B")
        f.tracker.capabilitiesChanged("B", wifi)
        assertEquals(listOf<String?>("A", "A", "B", "B"), f.underlying)
    }

    @Test
    fun onlyTheUpstreamsLossClearsTheUnderlyingNetwork() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.lost("B")
        assertEquals(listOf<String?>("A"), f.underlying)

        f.tracker.lost("A")
        assertEquals(listOf("A", null), f.underlying)
    }

    @Test
    fun theFirstUpstreamAfterALossStillReloads() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.lost("A")
        f.tracker.available("B")
        advanceUntilIdle()
        assertEquals(listOf(HANDOVER_DEBOUNCE_MS), f.handovers)
    }

    @Test
    fun losingThePendingUpstreamCancelsReloadAndIgnoresLateCallbacks() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.available("B")
        advanceTimeBy(500)
        f.tracker.lost("B")
        f.tracker.capabilitiesChanged("B", wifi)
        f.tracker.lost("B")
        advanceUntilIdle()
        assertEquals(emptyList<Long>(), f.handovers)
        assertEquals(listOf("A", "B", null), f.underlying)
    }

    @Test
    fun sameNetworkReturningAfterLossIsRestoredAndReloaded() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.lost("A")
        f.tracker.available("A")
        advanceUntilIdle()
        assertEquals(listOf("A", null, "A"), f.underlying)
        assertEquals(listOf(HANDOVER_DEBOUNCE_MS), f.handovers)
    }

    @Test
    fun losingTheOldNetworkKeepsTheNewNetworksPendingReload() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.available("B")
        f.tracker.lost("A")
        advanceUntilIdle()
        assertEquals(listOf("A", "B"), f.underlying)
        assertEquals(listOf(HANDOVER_DEBOUNCE_MS), f.handovers)
    }

    @Test
    fun flappingUpstreamReloadsAtMostOncePerWindowAndOnceAfterTheBurst() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.available("B") // t = 0
        advanceTimeBy(HANDOVER_DEBOUNCE_MS)
        runCurrent()
        assertEquals(listOf(HANDOVER_DEBOUNCE_MS), f.handovers)

        advanceTimeBy(1000)
        f.tracker.available("A") // t = 2000
        advanceTimeBy(1000)
        f.tracker.available("B") // t = 3000, replaces the pending reload
        advanceTimeBy(1000)
        f.tracker.available("A") // t = 4000, replaces it again

        val windowEnd = HANDOVER_DEBOUNCE_MS + HANDOVER_MIN_INTERVAL_MS
        advanceTimeBy(windowEnd - testScheduler.currentTime - 1)
        runCurrent()
        assertEquals(listOf(HANDOVER_DEBOUNCE_MS), f.handovers)

        advanceUntilIdle()
        assertEquals(listOf(HANDOVER_DEBOUNCE_MS, windowEnd), f.handovers)
    }

    @Test
    fun stopCancelsThePendingReloadAndIgnoresLaterCallbacks() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.available("B")
        f.tracker.stop()
        f.tracker.available("C")
        f.tracker.lost("B")
        advanceUntilIdle()
        assertEquals(listOf<String?>("A", "B"), f.underlying)
        assertEquals(emptyList<Long>(), f.handovers)
    }

    @Test
    fun aRestartedTrackerStartsWithoutHistory() = runTest {
        val f = Fixture(this)
        f.tracker.available("A")
        f.tracker.stop()
        f.tracker.start()
        f.tracker.available("B")
        advanceUntilIdle()
        assertEquals(listOf<String?>("A", "B"), f.underlying)
        assertEquals(emptyList<Long>(), f.handovers)
    }

    @Test
    fun delayIsTheDebounceUntilTheWindowLimitsIt() {
        assertEquals(HANDOVER_DEBOUNCE_MS, UpstreamTracker.handoverDelayMillis(now = 5_000, lastHandoverAt = null))
        assertEquals(9_500L, UpstreamTracker.handoverDelayMillis(now = 500, lastHandoverAt = 0))
        assertEquals(HANDOVER_DEBOUNCE_MS, UpstreamTracker.handoverDelayMillis(now = 9_500, lastHandoverAt = 0))
        assertEquals(HANDOVER_DEBOUNCE_MS, UpstreamTracker.handoverDelayMillis(now = 60_000, lastHandoverAt = 0))
    }
}
