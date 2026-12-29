package pro.depworks.frostmost.root

import android.content.Context
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible


object RootLanSharing {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lanShareJob: Job? = null

    /** Written by the job and read after it has ended. */
    @Volatile
    private var rulesRequested = false

    /**
     * Optional root feature: share the proxy with tethered LAN/USB clients while the
     * device itself stays on the VpnService. Runs a dedicated client hev-socks5-tunnel
     * off the main thread so the su calls don't block service startup.
     * The cheap, usually-false preference is checked first so the common path
     * short-circuits before touching root state.
     */
    fun startClientSharing(context: Context) {
        if (!MmkvManager.decodeSettingsBool(AppConfig.PREF_ROOT_LAN_SHARING) || lanShareJob != null) return

        lanShareJob = scope.launch {
            // Asked here: the answer is kept per process, and nobody else asks for root in the one of the service.
            // An earlier "no" is not trusted, because the user may have allowed root since. The question can stay on
            // the screen, so a stop interrupts it.
            val hasRoot = runInterruptible { RootManager.isRootAvailable(forceRefresh = !RootManager.cachedRoot()) }
            if (!hasRoot) {
                LogUtil.w(AppConfig.TAG, "RootLanSharing: VPN start, no root, the VPN is not shared")
                return@launch
            }
            rulesRequested = true
            RootProxyManager.startClientSharing(context)
        }
    }

    /**
     * Remove LAN/tethering sharing rules + helper before stopping the core. Wait for the
     * async setup to finish first, otherwise a stop during setup tears down before the
     * rules are installed and they leak (orphan FORWARD/policy-routing rules + client tun).
     * The wait is bounded: [RootShell] ends a setup that takes too long.
     */
    fun stopClientSharing(context: Context) {
        val job = lanShareJob ?: return
        lanShareJob = null
        runBlocking { job.cancelAndJoin() }
        if (!rulesRequested) return

        rulesRequested = false
        RootProxyManager.stop(context)
    }
}
