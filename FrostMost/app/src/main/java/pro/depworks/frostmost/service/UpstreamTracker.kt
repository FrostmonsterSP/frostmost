package pro.depworks.frostmost.service

import pro.depworks.frostmost.extension.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The part of a VPN's underlying network a network change can alter: transports, metered,
 * roaming and suspended. Signal strength and bandwidth estimates are left out on purpose:
 * they change many times a minute on cellular and are no reason to reset the underlying networks.
 */
internal data class UpstreamFingerprint(
    val transports: Set<Int>,
    val notMetered: Boolean,
    val notRoaming: Boolean,
    val notSuspended: Boolean,
)

/**
 * The decisions of [NetworkMonitor] without the Android callback around them, so a JVM test can
 * drive them. It has no lifetime of its own: the monitor creates it, feeds it its callbacks and
 * calls [stop] from `unregister()`.
 *
 * [N] is the network handle, `android.net.Network` in the app. [onHandover] must not throw:
 * it runs in [scope], where an exception would reach the uncaught-exception handler. It logs
 * nothing itself, so a JVM test needs neither MMKV nor `android.util.Log`.
 */
internal class UpstreamTracker<N : Any>(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val onUnderlyingNetworkChanged: (N?) -> Unit,
    private val onHandover: () -> Unit,
) {
    companion object {
        const val HANDOVER_DEBOUNCE_MS = 1000L

        /**
         * A reload rebuilds the config, resolves the servers again and drops every connection.
         * On the edge of a Wi-Fi network the upstream can flip every few seconds; this bounds
         * the reloads to one per window, and the last flip of a burst still gets its reload.
         */
        const val HANDOVER_MIN_INTERVAL_MS = 10_000L

        /** How long to wait before reloading, given when the previous reload started. */
        fun handoverDelayMillis(now: Long, lastHandoverAt: Long?): Long {
            if (lastHandoverAt == null) return HANDOVER_DEBOUNCE_MS
            return maxOf(HANDOVER_DEBOUNCE_MS, lastHandoverAt + HANDOVER_MIN_INTERVAL_MS - now)
        }
    }

    // Network callbacks arrive on the ConnectivityManager thread, stop() on the caller's.
    private val lock = Any()
    private var active = false
    private var hadUpstream = false
    private var upstream: N? = null
    private var fingerprint: UpstreamFingerprint? = null
    private var handoverJob: Job? = null
    private var lastHandoverAt: Long? = null

    /** False while the device has no network. Its return is reported as a handover. */
    val hasUpstream: Boolean get() = synchronized(lock) { upstream != null }

    fun start() = synchronized(lock) { active = true }

    /** Drops the tracked state; a pending handover is cancelled and does not run afterwards. */
    fun stop() = synchronized(lock) {
        active = false
        handoverJob = null
        scope.coroutineContext.cancelChildren()
        hadUpstream = false
        upstream = null
        fingerprint = null
        lastHandoverAt = null
    }

    fun available(network: N) {
        val needsReload = synchronized(lock) {
            if (!active || upstream == network) return
            upstream = network
            fingerprint = null
            val returning = hadUpstream
            hadUpstream = true
            returning
        }
        onUnderlyingNetworkChanged(network)
        if (needsReload) scheduleHandover(network)
    }

    fun capabilitiesChanged(network: N, newFingerprint: UpstreamFingerprint) {
        synchronized(lock) {
            if (!active || network != upstream || newFingerprint == fingerprint) return
            fingerprint = newFingerprint
        }
        onUnderlyingNetworkChanged(network)
    }

    fun lost(network: N) {
        synchronized(lock) {
            if (!active || network != upstream) return
            // Keep only the history of having had a network. Even the same handle returning
            // needs a fresh binding, and a reload while offline cannot restore connectivity.
            upstream = null
            handoverJob?.cancel()
            handoverJob = null
            fingerprint = null
        }
        onUnderlyingNetworkChanged(null)
    }

    private fun scheduleHandover(network: N) {
        synchronized(lock) {
            if (!active || upstream != network) return
            handoverJob?.cancel()
            val wait = handoverDelayMillis(clock(), lastHandoverAt)
            handoverJob = scope.launch {
                delay(wait)
                synchronized(lock) {
                    if (!active || !isActive || upstream != network) return@launch
                    lastHandoverAt = clock()
                }
                onHandover()
            }
        }
    }
}
