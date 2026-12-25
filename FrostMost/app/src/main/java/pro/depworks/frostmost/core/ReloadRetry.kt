package pro.depworks.frostmost.core

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import pro.depworks.frostmost.extension.delay

internal enum class ReloadOutcome {
    RELOADED,

    /** Every attempt failed with a network present. */
    GAVE_UP,

    /** The network is gone. Its return is a new handover, which starts over with all attempts. */
    OFFLINE,

    /** The VPN was stopped meanwhile, so there is nothing left to bring back. */
    ABANDONED,
}

/** The waits before the second and the third attempt. */
internal val RELOAD_RETRY_DELAYS_MS = listOf(2_000L, 5_000L)

/**
 * Brings the core back after a network change: one attempt at once and one after each of [delays].
 * Cancellation means that a newer handover took over; it is noticed between attempts and right
 * after [reload], which blocks and cannot be interrupted.
 */
internal suspend fun retryReload(
    delays: List<Long> = RELOAD_RETRY_DELAYS_MS,
    stillCurrent: () -> Boolean,
    hasNetwork: () -> Boolean,
    reload: () -> Boolean,
): ReloadOutcome {
    for (attempt in 0..delays.size) {
        if (attempt > 0) delay(delays[attempt - 1])
        if (!stillCurrent()) return ReloadOutcome.ABANDONED
        if (!hasNetwork()) return ReloadOutcome.OFFLINE
        val reloaded = reload()
        currentCoroutineContext().ensureActive()
        if (reloaded) return if (stillCurrent()) ReloadOutcome.RELOADED else ReloadOutcome.ABANDONED
    }
    return when {
        !stillCurrent() -> ReloadOutcome.ABANDONED
        !hasNetwork() -> ReloadOutcome.OFFLINE
        else -> ReloadOutcome.GAVE_UP
    }
}
