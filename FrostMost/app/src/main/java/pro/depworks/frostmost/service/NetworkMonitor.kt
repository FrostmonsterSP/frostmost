package pro.depworks.frostmost.service

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.SystemClock
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Watches the network that carries the tunnel and reports topology changes.
 *
 * Cellular -> Wi-Fi is a make-before-break handover: the new network is announced while the old one
 * is still connected, so the socket to the server is never reset and the core keeps using a dead
 * connection. Deciding that a handover happened is what this class is for, acting on it is not.
 *
 * Only used from Android P and above, see CoreServiceManager.startNetworkMonitor().
 * [onHandover] is invoked on a background thread after the debounce window and may block.
 */
class NetworkMonitor(
    private val connectivity: ConnectivityManager,
    onUnderlyingNetworksChanged: (Array<Network>?) -> Unit,
    onHandover: () -> Unit,
    clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private companion object {
        // NetworkCapabilities.TRANSPORT_* from CELLULAR (0) to USB (8); unknown values read as absent.
        val TRANSPORTS = 0..8

        fun fingerprintOf(caps: NetworkCapabilities): UpstreamFingerprint {
            // NOT_ROAMING and NOT_SUSPENDED arrive with API 28, the level the monitor starts at.
            val hasP = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            return UpstreamFingerprint(
                transports = TRANSPORTS.filter(caps::hasTransport).toSet(),
                notMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                notRoaming = hasP && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING),
                notSuspended = hasP && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED),
            )
        }
    }

    @Volatile
    private var registered = false

    // Owns the pending handover; tracker.stop() in unregister() cancels it.
    private val tracker = UpstreamTracker<Network>(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        clock = clock,
        onUnderlyingNetworkChanged = { network ->
            onUnderlyingNetworksChanged(network?.let { arrayOf(it) })
        },
        onHandover = {
            try {
                onHandover()
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "NetworkMonitor: Failed to handle upstream change", e)
            }
        },
    )

    /** See [UpstreamTracker.hasUpstream]. */
    val hasUpstream: Boolean get() = tracker.hasUpstream

    /**
     * Unfortunately registerDefaultNetworkCallback is going to return our VPN interface:
     * https://android.googlesource.com/platform/frameworks/base/+/dda156ab0c5d66ad82bdcf76cda07cbc0a9c8a2e
     *
     * This makes doing a requestNetwork with REQUEST necessary so that we don't get ALL possible networks that
     * satisfies default network capabilities but only THE default network. Unfortunately we need to have
     * android.permission.CHANGE_NETWORK_STATE to be able to call requestNetwork.
     *
     * Source: https://android.googlesource.com/platform/frameworks/base/+/2df4c7d/services/core/java/com/android/server/ConnectivityService.java#887
     */
    private val request by lazy {
        NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
            .build()
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            LogUtil.i(AppConfig.TAG, "NetworkMonitor: Upstream available: $network")
            tracker.available(network)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            // Signal strength and bandwidth updates arrive here many times a minute; the tracker
            // passes on only a change in what the VPN takes over from its upstream.
            tracker.capabilitiesChanged(network, fingerprintOf(networkCapabilities))
        }

        override fun onLost(network: Network) {
            tracker.lost(network)
        }
    }

    /**
     * Starts watching. Safe to call more than once, only the first call registers.
     */
    fun register() {
        if (registered) return
        try {
            tracker.start()
            connectivity.requestNetwork(request, callback)
            registered = true
        } catch (e: Exception) {
            tracker.stop()
            LogUtil.e(AppConfig.TAG, "NetworkMonitor: Failed to request network", e)
        }
    }

    /**
     * Stops watching and drops the tracked state. Safe to call more than once.
     * A pending handover is cancelled. One that already passed its check can still call
     * onHandover; CoreServiceManager refuses that call because this monitor is no longer its own.
     */
    fun unregister() {
        tracker.stop()
        if (!registered) return
        registered = false
        try {
            connectivity.unregisterNetworkCallback(callback)
        } catch (e: Exception) {
            LogUtil.w(AppConfig.TAG, "NetworkMonitor: Failed to unregister callback", e)
        }
    }
}
