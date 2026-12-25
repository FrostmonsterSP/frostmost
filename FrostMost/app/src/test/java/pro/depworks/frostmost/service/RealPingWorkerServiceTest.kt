package pro.depworks.frostmost.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import pro.depworks.frostmost.dto.RealPingEvent
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RealPingWorkerServiceTest : MmkvStorageTestCase() {
    private val executor = Executors.newFixedThreadPool(1)
    private val guids = List(20) { "missing-$it" }

    @Test
    fun aFinishedBatchReportsEveryResultAndReleasesItsThreads() {
        val events = Collections.synchronizedList(mutableListOf<RealPingEvent>())

        RealPingWorkerService(mock(), guids, true, executor) { events += it }.start()

        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(guids, events.filterIsInstance<RealPingEvent.Result>().map { it.guid })
        assertTrue(events.last() is RealPingEvent.Finish)
    }

    @Test
    fun aBatchCancelledWhileServersAreQueuedReleasesItsThreads() {
        val firstResult = CountDownLatch(1)
        val release = CountDownLatch(1)
        val worker = RealPingWorkerService(mock(), guids, true, executor) {
            firstResult.countDown()
            release.await()
        }
        worker.start()
        assertTrue(firstResult.await(5, TimeUnit.SECONDS))

        worker.cancel()
        release.countDown()

        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
    }

    @Test
    fun progressIsReportedAtMostOncePerInterval() {
        val throttle = ProgressThrottle(intervalNanos = 300)

        assertTrue(throttle.tryReport(-50))
        assertFalse(throttle.tryReport(249))
        assertTrue(throttle.tryReport(250))
        assertFalse(throttle.tryReport(549))
    }
}
