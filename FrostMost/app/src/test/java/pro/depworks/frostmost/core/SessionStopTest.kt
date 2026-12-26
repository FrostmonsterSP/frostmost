package pro.depworks.frostmost.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionStopTest {
    private val steps = mutableListOf<String>()

    @Test
    fun theInterfaceIsReleasedAndTheStopReportedOnlyAfterTheCoreIsDown() = runTest {
        val coreDown = CompletableDeferred<Unit>()
        val job = launch {
            finishStop(
                timeoutMs = 2_000,
                stopCore = { coreDown.await(); steps += "core" },
                release = { steps += "release" },
                report = { steps += "report:$it" },
            )
        }
        runCurrent()
        assertEquals(emptyList<String>(), steps)

        coreDown.complete(Unit)
        job.join()
        assertEquals(listOf("core", "release", "report:true"), steps)
        assertEquals(0, currentTime)
    }

    @Test
    fun aCoreThatHangsKeepsNeitherTheInterfaceNorTheUserWaiting() = runTest {
        val coreDown = CompletableDeferred<Unit>()
        val job = launch {
            finishStop(
                timeoutMs = 2_000,
                stopCore = { coreDown.await() },
                release = { steps += "release" },
                report = { steps += "report:$it" },
            )
        }
        advanceTimeBy(1_999)
        assertEquals(emptyList<String>(), steps)
        advanceTimeBy(2)
        assertEquals(listOf("release", "report:false"), steps)
        // The next start waits for this job, so it must last as long as the old core does.
        assertTrue(job.isActive)

        coreDown.complete(Unit)
        job.join()
        // A start that hung as well may have opened the interface since. The user hears about the stop once.
        assertEquals(listOf("release", "report:false", "release"), steps)
        assertFalse(job.isActive)
    }

    @Test
    fun aFailedReleaseDoesNotSwallowTheReport() {
        assertThrows(IllegalStateException::class.java) {
            runTest {
                finishStop(
                    timeoutMs = 2_000,
                    stopCore = {},
                    release = { error("close failed") },
                    report = { steps += "report:$it" },
                )
            }
        }
        assertEquals(listOf("report:true"), steps)
    }
}
