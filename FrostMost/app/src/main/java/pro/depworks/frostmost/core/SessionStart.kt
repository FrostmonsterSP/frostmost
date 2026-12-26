package pro.depworks.frostmost.core

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Starts a session off the main thread: waits for the previous one, takes the resources of the run mode ([setUp]),
 * then starts the core and leads the traffic to it ([routeTraffic]). Every step returns why it failed, or null.
 *
 * A step blocks and cannot be interrupted, so a stop is noticed between two of them: the call then ends with a
 * cancellation and neither [commit] nor [fail] runs. Whoever cancelled releases the resources after this has ended.
 * A stop can still come right before [commit] or [fail], so both check for it themselves.
 */
internal suspend fun runStart(
    awaitPrevious: suspend () -> Boolean,
    setUp: () -> StartFailure?,
    startCore: () -> StartFailure?,
    routeTraffic: () -> StartFailure?,
    commit: () -> Unit,
    fail: (StartFailure) -> Unit,
) {
    var failure = if (awaitPrevious()) null else StartFailure.CORE_FAILED
    currentCoroutineContext().ensureActive()
    if (failure == null) failure = setUp()
    currentCoroutineContext().ensureActive()
    if (failure == null) failure = startCore()
    currentCoroutineContext().ensureActive()
    if (failure == null) failure = routeTraffic()
    currentCoroutineContext().ensureActive()
    if (failure == null) commit() else fail(failure)
}
