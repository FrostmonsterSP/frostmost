package pro.depworks.frostmost.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionStartTest {
    private val steps = mutableListOf<String>()
    private lateinit var job: Job

    private fun TestScope.start(
        awaitPrevious: suspend () -> Boolean = { true },
        setUp: () -> StartFailure? = { null },
        startCore: () -> StartFailure? = { null },
    ) {
        job = launch {
            runStart(
                awaitPrevious = { awaitPrevious().also { steps += "waited" } },
                setUp = { steps += "setUp"; setUp() },
                startCore = { steps += "core"; startCore() },
                commit = { steps += "commit" },
                fail = { steps += "fail:$it" },
            )
        }
        runCurrent()
    }

    @Test
    fun nothingIsSetUpWhileThePreviousSessionStillStops() = runTest {
        val stopped = CompletableDeferred<Unit>()
        start(awaitPrevious = { stopped.await(); true })
        assertEquals(emptyList<String>(), steps)

        stopped.complete(Unit)
        runCurrent()
        assertEquals(listOf("waited", "setUp", "core", "commit"), steps)
    }

    @Test
    fun aPreviousSessionThatDoesNotEndFailsTheStart() = runTest {
        start(awaitPrevious = { false })
        assertEquals(listOf("waited", "fail:CORE_FAILED"), steps)
    }

    @Test
    fun theFirstFailureEndsTheStartAndKeepsItsReason() = runTest {
        start(setUp = { StartFailure.PERMISSION })
        assertEquals(listOf("waited", "setUp", "fail:PERMISSION"), steps)

        steps.clear()
        start(startCore = { StartFailure.CONFIG_INVALID })
        assertEquals(listOf("waited", "setUp", "core", "fail:CONFIG_INVALID"), steps)
    }

    @Test
    fun aStopDuringTheWaitTakesNothing() = runTest {
        start(awaitPrevious = { CompletableDeferred<Unit>().await(); true })
        job.cancel()
        runCurrent()
        assertEquals(emptyList<String>(), steps)
    }

    @Test
    fun aStopDuringTheSetUpDoesNotStartTheCore() = runTest {
        start(setUp = { job.cancel(); null })
        assertEquals(listOf("waited", "setUp"), steps)
    }

    @Test
    fun aStopDuringTheNativeStartReportsNeitherSuccessNorFailure() = runTest {
        start(startCore = { job.cancel(); null })
        assertEquals(listOf("waited", "setUp", "core"), steps)

        steps.clear()
        start(startCore = { job.cancel(); StartFailure.CORE_FAILED })
        assertEquals(listOf("waited", "setUp", "core"), steps)
    }
}
