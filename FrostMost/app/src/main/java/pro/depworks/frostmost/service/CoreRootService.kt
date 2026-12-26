package pro.depworks.frostmost.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.contracts.ServiceControl
import pro.depworks.frostmost.core.CoreServiceManager
import pro.depworks.frostmost.core.StartDecision
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.NotificationManager
import pro.depworks.frostmost.root.RootProxyManager
import pro.depworks.frostmost.util.LogUtil
import java.lang.ref.SoftReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Foreground service for the root (system-wide) run modes. Unlike [CoreVpnService] it
 * does not use Android VpnService — traffic is routed by iptables instead
 * (see [RootProxyManager]).
 *
 * The in-process core is started first (so its listener is up), then the root routing rules
 * are installed, all of it off the main thread. On teardown the rules are removed before the
 * core stops.
 */
class CoreRootService : Service(), ServiceControl {

    private companion object {
        /** Android closes a foreground service whose onDestroy takes longer than 20 seconds. */
        const val RULES_REMOVAL_TIMEOUT_MS = 10_000L
    }

    /** The installation of the rules has begun, so there may be some to remove. */
    @Volatile
    private var rulesRequested = false
    private val rulesRemoved = CountDownLatch(1)

    override fun onCreate() {
        super.onCreate()
        LogUtil.i(AppConfig.TAG, "StartCore-Root: Service created")
        CoreServiceManager.serviceControl = SoftReference(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationManager.ensureForeground()
        LogUtil.i(AppConfig.TAG, "StartCore-Root: command received")

        val decision = CoreServiceManager.acceptStart(this, intent, startId)
        if (decision == StartDecision.START) CoreServiceManager.launchStart(this, onStarted = ::installRules)
        return if (decision.sticky) START_STICKY else START_NOT_STICKY
    }

    /** Runs as the last step of the start, so a stop waits for it before it removes the rules. */
    private fun installRules(): Boolean {
        rulesRequested = true
        if (RootProxyManager.start(this)) return true
        LogUtil.e(AppConfig.TAG, "StartCore-Root: failed to start root mode, stopping")
        // The core was up and recorded the session, but without the rules it carried nothing.
        MmkvManager.encodeSessionOn(false)
        return false
    }

    override fun onDestroy() {
        super.onDestroy()
        val context = applicationContext
        // The rules go BEFORE the core so that traffic is never redirected to a dead listener.
        CoreServiceManager.stopCoreLoop(
            timeoutMs = RULES_REMOVAL_TIMEOUT_MS,
            beforeCore = {
                try {
                    RootProxyManager.stop(context)
                } finally {
                    rulesRemoved.countDown()
                }
            },
        )
        // Leak prevention: Android may kill the process as soon as the service is destroyed, and rules left
        // behind would send all traffic to a core that is gone. The wait is bounded; the removal goes on after it.
        if (rulesRequested && !rulesRemoved.await(RULES_REMOVAL_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            LogUtil.w(AppConfig.TAG, "StartCore-Root: the rules are still being removed")
        }
    }

    override fun getService(): Service = this

    override fun stopService() {
        stopSelf()
    }

    override fun vpnProtect(socket: Int): Boolean = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(newBase: Context?) {
        val context = newBase?.let(AppLocaleManager::localizedContext)
        super.attachBaseContext(context)
    }
}
