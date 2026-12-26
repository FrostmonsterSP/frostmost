package pro.depworks.frostmost.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Network
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.StrictMode
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.LOOPBACK
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.contracts.ServiceControl
import pro.depworks.frostmost.contracts.Tun2SocksControl
import pro.depworks.frostmost.core.CoreServiceManager
import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartDecision
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.NotificationManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.root.RootLanSharing
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import java.lang.ref.SoftReference

@SuppressLint("VpnServicePolicy")
class CoreVpnService : VpnService(), ServiceControl {
    // The start takes these two and the stop releases them after it, each off the main thread.
    @Volatile
    private var mInterface: ParcelFileDescriptor? = null
    @Volatile
    private var tun2SocksService: Tun2SocksControl? = null

    /** From an accepted start command until the stop, so a start that is under way is torn down as well. */
    @Volatile
    private var isRunning = false

    override fun onCreate() {
        super.onCreate()
        LogUtil.i(AppConfig.TAG, "StartCore-VPN: Service created")
        val policy = StrictMode.ThreadPolicy.Builder().permitAll().build()
        StrictMode.setThreadPolicy(policy)
        CoreServiceManager.serviceControl = SoftReference(this)
    }

    override fun onRevoke() {
        LogUtil.w(AppConfig.TAG, "StartCore-VPN: Permission revoked")
        // Reported before the teardown: its StopSuccess alone would read as the user's own stop.
        when {
            CoreServiceManager.isStarting -> CoreServiceManager.reportStartFailure(this, StartFailure.PERMISSION)
            isRunning -> CoreServiceManager.reportLost(this, LostReason.REVOKED)
        }
        stopAllService()
    }

//    override fun onLowMemory() {
//        stopV2Ray()
//        super.onLowMemory()
//    }

    override fun onDestroy() {
        super.onDestroy()
        LogUtil.i(AppConfig.TAG, "StartCore-VPN: Service destroyed")

        // Destroyed without a stop command: the core and the tunnel must not outlive the service.
        // stopAllService() clears isRunning first, so a stopped session is not torn down twice.
        if (isRunning) stopAllService()

        NotificationManager.cancelNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationManager.ensureForeground()
        // Always-on VPN restarts from OS deliver intent.action == SERVICE_INTERFACE or null intent.
        val isSystemVpnStart = intent == null || intent.action == SERVICE_INTERFACE
        LogUtil.i(AppConfig.TAG, "StartCore-VPN: Service command received, systemVpnStart=$isSystemVpnStart")
        // Establishing the interface again would cut the connections of a running core.
        val decision = CoreServiceManager.acceptStart(this, intent, startId)
        if (decision == StartDecision.START) {
            isRunning = true
            CoreServiceManager.launchStart(this, setUp = ::setupVpnService, tunnel = { mInterface }) {
                // Start LAN sharing if enabled in settings
                RootLanSharing.startClientSharing(this)
                true
            }
        }
        return if (decision.sticky) START_STICKY else START_NOT_STICKY
    }

    override fun getService(): Service {
        return this
    }

    override fun stopService() {
        stopAllService()
    }

    override fun vpnProtect(socket: Int): Boolean {
        return protect(socket)
    }

    override fun isTunnelReady(): Boolean = tun2SocksService?.isTun2SocksRunning() ?: true

    override fun setUnderlyingNetworks(networks: Array<Network>?): Boolean {
        return super<VpnService>.setUnderlyingNetworks(networks)
    }

    override fun attachBaseContext(newBase: Context?) {
        val context = newBase?.let(AppLocaleManager::localizedContext)
        super.attachBaseContext(context)
    }

    /**
     * Takes the VPN interface and starts the tunnel on it.
     * @return Why it failed, null when both are up. The stop that follows a failure releases them.
     */
    private fun setupVpnService(): StartFailure? {
        if (prepare(this) != null) {
            LogUtil.e(AppConfig.TAG, "StartCore-VPN: Permission not granted")
            return StartFailure.PERMISSION
        }

        val vpnInterface = configureVpnService() ?: return StartFailure.VPN_INTERFACE
        return if (runTun2socks(vpnInterface)) null else StartFailure.TUNNEL_FAILED
    }

    /**
     * Configures the VPN service.
     * @return The established interface, null when Android did not create it.
     */
    private fun configureVpnService(): ParcelFileDescriptor? {
        val builder = Builder()

        // Configure network settings (addresses, routing and DNS)
        configureNetworkSettings(builder)

        // Configure app-specific settings (session name and per-app proxy)
        configurePerAppProxy(builder)

        // Close the old interface since the parameters have been changed
        closeInterface()

        // Configure platform-specific features
        configurePlatformFeatures(builder)

        // Create a new interface using the builder and save the parameters
        return try {
            builder.establish()!!.also { mInterface = it }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to establish VPN interface", e)
            null
        }
    }

    /**
     * Configures the basic network settings for the VPN.
     * This includes IP addresses, routing rules, and DNS servers.
     *
     * @param builder The VPN Builder to configure
     */
    private fun configureNetworkSettings(builder: Builder) {
        val vpnConfig = SettingsManager.getCurrentVpnInterfaceAddressConfig()
        val bypassLan = SettingsManager.routingRulesetsBypassLan()

        // Configure IPv4 settings
        builder.setMtu(SettingsManager.getVpnMtu())
        builder.addAddress(vpnConfig.ipv4Client, 30)

        // Configure routing rules
        if (bypassLan) {
            AppConfig.ROUTED_IP_LIST.forEach {
                val addr = it.split('/')
                builder.addRoute(addr[0], addr[1].toInt())
            }
        } else {
            builder.addRoute("0.0.0.0", 0)
        }

        // Configure IPv6 if enabled
        if (MmkvManager.decodeSettingsBool(AppConfig.PREF_IPV6_ENABLED) == true) {
            builder.addAddress(vpnConfig.ipv6Client, 126)
            if (bypassLan) {
                builder.addRoute("2000::", 3) // Currently only 1/8 of total IPv6 is in use
                builder.addRoute("fc00::", 18) // Xray-core default FakeIPv6 Pool
            } else {
                builder.addRoute("::", 0)
            }
        }

        // Configure DNS servers
        //if (MmkvManager.decodeSettingsBool(AppConfig.PREF_LOCAL_DNS_ENABLED) == true) {
        //  builder.addDnsServer(PRIVATE_VLAN4_ROUTER)
        //} else {
        SettingsManager.getVpnDnsServers().forEach {
            if (Utils.isPureIpAddress(it)) {
                builder.addDnsServer(it)
            }
        }

        //builder.setSession(V2RayServiceManager.getRunningServerName())
    }

    /**
     * Configures platform-specific VPN features for different Android versions.
     *
     * @param builder The VPN Builder to configure
     */
    private fun configurePlatformFeatures(builder: Builder) {
        // Android Q (API 29) and above: Configure metering and HTTP proxy
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
            SettingsManager.prepareSystemHttpProxy(MmkvManager.decodeSettingsBool(AppConfig.PREF_APPEND_HTTP_PROXY))
                ?.let { builder.setHttpProxy(ProxyInfo.buildDirectProxy(LOOPBACK, it)) }
        }
    }

    /**
     * Configures per-app proxy rules for the VPN builder.
     *
     * - If per-app proxy is not enabled, disallow the VPN service's own package.
     * - If no apps are selected, disallow the VPN service's own package.
     * - If bypass mode is enabled, disallow all selected apps (including self).
     * - If proxy mode is enabled, only allow the selected apps (excluding self).
     *
     * @param builder The VPN Builder to configure.
     */
    private fun configurePerAppProxy(builder: Builder) {
        val selfPackageName = BuildConfig.APPLICATION_ID

        // If per-app proxy is not enabled, disallow the VPN service's own package and return
        if (MmkvManager.decodeSettingsBool(AppConfig.PREF_PER_APP_PROXY) == false) {
            builder.addDisallowedApplication(selfPackageName)
            return
        }

        // If no apps are selected, disallow the VPN service's own package and return
        val apps = MmkvManager.decodeSettingsStringSet(AppConfig.PREF_PER_APP_PROXY_SET)
        if (apps.isNullOrEmpty()) {
            builder.addDisallowedApplication(selfPackageName)
            return
        }

        val bypassApps = MmkvManager.decodeSettingsBool(AppConfig.PREF_BYPASS_APPS)
        // Handle the VPN service's own package according to the mode
        if (bypassApps) apps.add(selfPackageName) else apps.remove(selfPackageName)

        apps.forEach {
            try {
                if (bypassApps) {
                    // In bypass mode, disallow the selected apps
                    builder.addDisallowedApplication(it)
                } else {
                    // In proxy mode, only allow the selected apps
                    builder.addAllowedApplication(it)
                }
            } catch (e: PackageManager.NameNotFoundException) {
                LogUtil.e(AppConfig.TAG, "StartCore-VPN: Failed to configure app", e)
            }
        }
    }

    /**
     * Runs the tun2socks process.
     * Starts the tun2socks process with the appropriate parameters.
     * @return False when it did not start. The built-in TUN of the core has nothing to start here.
     */
    private fun runTun2socks(vpnInterface: ParcelFileDescriptor): Boolean {
        val tunnel = if (SettingsManager.isUsingHevTun()) {
            TProxyService(
                context = applicationContext,
                vpnInterface = vpnInterface,
                isRunningProvider = { isRunning },
                restartCallback = { runTun2socks(vpnInterface) }
            )
        } else {
            null
        }
        tun2SocksService = tunnel

        return tunnel?.startTun2Socks() ?: true
    }

    private fun stopAllService() {
        isRunning = false
        stopSelf()

        CoreServiceManager.stopCoreLoop(
            beforeCore = {
                stopTunnel()
                RootLanSharing.stopClientSharing(applicationContext)
            },
            // After the core: in the other order it kept its port, and the next start failed with "port in use".
            releaseInterface = {
                stopTunnel()
                closeInterface()
            },
        )
    }

    private fun stopTunnel() {
        val tunnel = synchronized(this) { tun2SocksService.also { tun2SocksService = null } } ?: return
        tunnel.stopTun2Socks()
    }

    private fun closeInterface() {
        val closing = synchronized(this) { mInterface.also { mInterface = null } } ?: return
        try {
            closing.close()
            LogUtil.i(AppConfig.TAG, "StartCore-VPN: VPN interface closed")
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "StartCore-VPN: Failed to close interface", e)
        }
    }
}
