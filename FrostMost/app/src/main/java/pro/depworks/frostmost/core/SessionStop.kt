package pro.depworks.frostmost.core

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Ends a session in the only safe order: the core goes down, [release] closes the interface it read
 * from, and [report] tells everyone that the VPN is off.
 *
 * A native stop cannot be interrupted. When it takes longer than [timeoutMs], the interface is released
 * anyway, because an open interface without a working core swallows all traffic; [report] then gets
 * false. The call itself returns only when the core is down, so a new start can wait for it. By then [release]
 * runs once more: a start that [stopCore] waited for may have opened the interface after the timeout.
 */
internal suspend fun finishStop(
    timeoutMs: Long,
    stopCore: suspend () -> Unit,
    release: () -> Unit,
    report: (coreStopped: Boolean) -> Unit,
) {
    var coreStopped = false
    coroutineScope {
        val stopping = launch { stopCore() }
        coreStopped = withTimeoutOrNull(timeoutMs) { stopping.join() } != null
        try {
            release()
        } finally {
            report(coreStopped)
        }
    }
    if (!coreStopped) release()
}
