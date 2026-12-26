package pro.depworks.frostmost.core

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import androidx.core.content.ContextCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.contracts.IDialerService
import pro.depworks.frostmost.contracts.ServiceControl
import pro.depworks.frostmost.dto.ConnectionTestResult
import pro.depworks.frostmost.dto.OutboundTrafficStat
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.BrowserDialerMode
import pro.depworks.frostmost.enums.VpnNotificationState
import pro.depworks.frostmost.extension.delay
import pro.depworks.frostmost.extension.isNotNullEmpty
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.NotificationManager
import pro.depworks.frostmost.handler.SelectedProfileResolver
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.SpeedtestManager
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.service.DialerNativeService
import pro.depworks.frostmost.service.DialerWebviewService
import pro.depworks.frostmost.service.NetworkMonitor
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.ProcessFinder
import java.lang.ref.SoftReference
import java.net.InetSocketAddress

object CoreServiceManager {

    // Creating the controller loads the Go library. The widget, the quick settings tile and the
    // shortcuts only ask isRunning(), and that question must not load it into an idle daemon.
    private val coreControllerHolder = lazy { CoreNativeManager.newCoreController(CoreCallback()) }
    private val coreController: CoreController by coreControllerHolder
    private val mMsgReceive = ReceiveMessageHandler()
    private var currentConfig: ProfileItem? = null
    private var processFinder: XrayProcessFinder? = null
    private var browserDialer: IDialerService? = null
    @Volatile
    private var networkMonitor: NetworkMonitor? = null
    private val connectionTestScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * How long a stop waits for the core before it closes the VPN interface anyway, and how long a start
     * waits on the main thread for the previous core to release its port.
     */
    private const val CORE_STOP_TIMEOUT_MS = 2_000L

    // Owns the work that must outlive one service instance: stopping the core and restarting the service.
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // The recovery after a network change. stopCoreLoop() cancels it, a newer handover replaces it.
    private val reloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reloadLock = Any()
    private var reloadJob: Job? = null

    @Volatile
    private var stopJob: Job? = null

    /** True from a network change until the core runs again; the core itself is down in between. */
    @Volatile
    private var isRecovering = false

    /** The UI's id of the start being executed, null for a start by the system, the tile or a restart. */
    @Volatile
    private var startAttempt: String? = null

    /** The last start failed and nothing was started since. The tile says so when it is looked at later. */
    @Volatile
    var lastStartFailed = false
        private set

    /** Tun descriptor the core was started with, null in the proxy only and root run modes. */
    private var currentVpnInterface: ParcelFileDescriptor? = null

    var serviceControl: SoftReference<ServiceControl>? = null
        set(value) {
            field = value
            val service = value?.get()?.getService()
            CoreNativeManager.initCoreEnv(service)
            if (service != null && processFinder == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                processFinder = XrayProcessFinder(service)
                coreController.registerProcessFinder(processFinder)
            }
        }

    /**
     * Checks if the V2Ray service is running.
     * A controller that was never created cannot run anything, so it is not created to answer this.
     * @return True if the service is running, false otherwise.
     */
    fun isRunning(): Boolean = coreControllerHolder.isInitialized() && coreController.isRunning

    /**
     * Gets the name of the currently running server.
     * @return The name of the running server.
     */
    fun getRunningServerName() = currentConfig?.remarks.orEmpty()

    /**
     * Decides what [service] does with a start command and answers one that must not start: a second
     * command leaves exactly one core, one VPN interface and one set of root rules.
     * @return True when the service has to start; the id of the attempt is then remembered for the reply.
     */
    fun acceptStart(service: Service, intent: Intent?, startInFlight: Boolean = false): Boolean {
        // In this order: while the core is stopping, isRunning() blocks until it is down.
        val coreRunning = stopJob?.isActive != true && isRunning()
        return when (startDecision(coreRunning, startInFlight, isRecovering)) {
            StartDecision.START -> {
                // Here and not in the launcher: the system starts the VPN without it, and before the
                // interface and HEV are set up is the last moment to choose.
                SettingsManager.refreshRuntimeSocksPort()
                startAttempt = intent?.getStringExtra(MessageHelper.EXTRA_REQUEST_ID)
                lastStartFailed = false
                true
            }

            StartDecision.ALREADY_RUNNING -> {
                LogUtil.i(AppConfig.TAG, "${service.javaClass.simpleName}: core is already running")
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_RUNNING, "")
                false
            }

            StartDecision.IGNORE -> {
                LogUtil.i(AppConfig.TAG, "${service.javaClass.simpleName}: start ignored, recovering=$isRecovering")
                if (isRecovering) MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_RELOADING, "")
                false
            }
        }
    }

    /** Tells the UI why the current start failed. Only the reason travels, never an exception text. */
    fun reportStartFailure(service: Service, reason: StartFailure) {
        lastStartFailed = true
        MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_FAILURE, reason.name, startAttempt)
    }

    /** Tells the user that the VPN went down by itself. The caller stops the service afterwards. */
    fun reportLost(service: Service, reason: LostReason) {
        LogUtil.w(AppConfig.TAG, "${service.javaClass.simpleName}: VPN lost, reason=$reason")
        MmkvManager.encodeSessionOn(false)
        MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_LOST, reason.name)
        NotificationManager.showLost(service, reason)
    }

    /**
     * Refer to the official documentation for [registerReceiver](https://developer.android.com/reference/androidx/core/content/ContextCompat#registerReceiver(android.content.Context,android.content.BroadcastReceiver,android.content.IntentFilter,int):
     * `registerReceiver(Context, BroadcastReceiver, IntentFilter, int)`.
     * Starts the V2Ray core service.
     */
    fun startCoreLoop(vpnInterface: ParcelFileDescriptor?): Boolean {
        val service = getService()
        if (service == null) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: Service is null")
            return false
        }

        if (!awaitCoreStop() || isRunning()) {
            LogUtil.w(AppConfig.TAG, "StartCore-Manager: Core already running")
            reportStartFailure(service, StartFailure.CORE_FAILED)
            return false
        }

        var selected: SelectedProfileResolver.Result.Found? = null
        try {
            val profile = resolveLaunchProfile()
            selected = profile
            doStartCoreLoop(service, vpnInterface, profile)
            return true
        } catch (e: Exception) {
            logLaunchFailure(service, "start", selected?.guid, e)
            reportStartFailure(service, startFailureOf(e))
            NotificationManager.cancelNotification()
            return false
        }
    }

    /**
     * A restart starts again while the previous core may still be closing its port, and a core started
     * then would fail. The wait blocks the calling service on purpose and is bounded.
     * @return False when the previous core is still there.
     */
    private fun awaitCoreStop(): Boolean {
        val pending = synchronized(reloadLock) { listOfNotNull(stopJob, reloadJob) }.filter { it.isActive }
        if (pending.isEmpty()) return true
        if (runBlocking { withTimeoutOrNull(CORE_STOP_TIMEOUT_MS) { pending.joinAll() } } != null) return true
        LogUtil.w(AppConfig.TAG, "StartCore-Manager: previous core is still stopping")
        return false
    }

    private fun resolveLaunchProfile(): SelectedProfileResolver.Result.Found {
        return when (val selection = SelectedProfileResolver.resolve()) {
            is SelectedProfileResolver.Result.Found -> selection
            SelectedProfileResolver.Result.MissingSelection ->
                throw CoreStartException(StartFailure.NO_SERVER, "No server selected")

            is SelectedProfileResolver.Result.MissingProfile ->
                throw CoreStartException(StartFailure.NO_SERVER, "Failed to load profile ${selection.guid}")
        }
    }

    private fun logLaunchFailure(service: Service, phase: String, guid: String?, exception: Exception) {
        // Parser and native failures can include configuration data in exception messages.
        val message = (exception as? CoreStartException)?.message ?: exception.javaClass.name
        val safeException = IllegalStateException(message).apply {
            stackTrace = exception.stackTrace
        }
        val profile = guid?.let { " for profile $it" }.orEmpty()
        LogUtil.e(AppConfig.TAG, "${service.javaClass.simpleName}: $phase failed to launch core$profile", safeException)
    }

    @Throws(Exception::class)
    private fun doStartCoreLoop(
        service: Service,
        vpnInterface: ParcelFileDescriptor?,
        selection: SelectedProfileResolver.Result.Found,
    ) {
        val mFilter = IntentFilter(AppConfig.BROADCAST_ACTION_SERVICE)
        mFilter.addAction(Intent.ACTION_SCREEN_ON)
        mFilter.addAction(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(service, mMsgReceive, mFilter, Utils.receiverFlags())

        currentVpnInterface = vpnInterface
        launchCore(service, vpnInterface, selection, VpnNotificationState.CONNECTING)
        MmkvManager.encodeSessionOn(true)
        NotificationManager.showNotification(currentConfig, VpnNotificationState.CONNECTED)
        NotificationManager.cancelLost(service)
        MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_SUCCESS, "", startAttempt)
        startNetworkMonitor(service)
    }

    @Throws(Exception::class)
    private fun launchCore(
        service: Service,
        vpnInterface: ParcelFileDescriptor?,
        selection: SelectedProfileResolver.Result.Found,
        state: VpnNotificationState,
    ) {
        val (guid, config) = selection
        LogUtil.i(AppConfig.TAG, "StartCore-Manager: Starting core loop for profile $guid")
        val result = CoreConfigManager.getV2rayConfig(service, guid, config)
        if (!result.status) {
            throw CoreStartException(StartFailure.CONFIG_INVALID, "Failed to build core configuration")
        }

        currentConfig = config
        var tunFd = vpnInterface?.fd ?: 0
        val dialerMode = BrowserDialerMode.from(config.browserDialerMode)
        val dialerAddr = if (dialerMode != null) {
            "127.0.0.1:${Utils.findRandomFreePort()}"
        } else {
            ""
        }
        if (SettingsManager.isUsingHevTun()) {
            tunFd = 0
        }

        NotificationManager.showNotification(currentConfig, state)
        if (dialerAddr.isNotNullEmpty()) {
            CoreNativeManager.reconcileBrowserDialer(dialerAddr)
        }
        coreController.startLoop(result.content, tunFd)

        if (!isRunning()) {
            throw CoreStartException(StartFailure.CORE_FAILED, "Core failed to start")
        }
        // The tunnel was launched before the core. It gives no sign when it is ready, only when it has
        // died, so this finds a setup that failed while the core was starting, not a later failure.
        if (serviceControl?.get()?.isTunnelReady() == false) {
            throw CoreStartException(StartFailure.TUNNEL_FAILED, "Tunnel is not running")
        }

        if (browserDialer != null) {
            browserDialer!!.stop()
            browserDialer = null
        }
        when (dialerMode) {
            BrowserDialerMode.OKHTTP -> {
                browserDialer = DialerNativeService()
                browserDialer!!.start(service, dialerAddr)
            }

            BrowserDialerMode.WEBVIEW -> {
                browserDialer = DialerWebviewService()
                browserDialer!!.start(service, dialerAddr)
            }

            else -> {}
        }

        NotificationManager.startSpeedNotification()
        LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core started successfully")
    }

    /**
     * Stops the V2Ray core service.
     * Unregisters broadcast receivers, stops notifications, and shuts down plugins.
     * The core itself stops in the background; "stopped" is reported when that is done.
     * @param releaseInterface Closes the VPN interface the core was started with. It runs off the main thread.
     * @return True if the stop was started, false when there is no service to stop.
     */
    fun stopCoreLoop(releaseInterface: () -> Unit = {}): Boolean {
        connectionTestScope.coroutineContext.cancelChildren()
        val service = getService()
        if (service == null) {
            releaseInterface()
            return false
        }

        networkMonitor?.unregister()
        synchronized(reloadLock) {
            networkMonitor = null
            isRecovering = false
            reloadJob?.cancel()
        }
        currentVpnInterface = null

        // The service may be destroyed before the core is down.
        requestStop(service.applicationContext, releaseInterface)

        // Close existing browser dialer
        CoreNativeManager.reconcileBrowserDialer("")
        if (browserDialer != null) {
            browserDialer!!.stop()
            browserDialer = null
        }

        NotificationManager.cancelNotification()

        try {
            service.unregisterReceiver(mMsgReceive)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to unregister receiver", e)
        }

        return true
    }

    private fun requestStop(context: Context, releaseInterface: () -> Unit): Unit = synchronized(reloadLock) {
        val pending = listOfNotNull(stopJob, reloadJob)
        stopJob = lifecycleScope.launch(Dispatchers.IO) {
            finishStop(
                timeoutMs = CORE_STOP_TIMEOUT_MS,
                stopCore = {
                    // A cancelled reload can still be starting a core on the interface to be closed.
                    pending.joinAll()
                    if (isRunning()) stopLoop()
                },
                release = releaseInterface,
                report = { coreStopped ->
                    if (!coreStopped) LogUtil.w(AppConfig.TAG, "StartCore-Manager: core is still stopping, interface released")
                    MessageHelper.sendMsg2UI(context, AppConfig.MSG_STATE_STOP_SUCCESS, "")
                },
            )
        }
    }

    private fun stopLoop() {
        try {
            coreController.stopLoop()
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to stop V2Ray loop", e)
        }
    }

    /**
     * Subscribes to upstream network changes for whichever run mode is active.
     * All three services share this manager, so the tunnel recovers from a handover in proxy only
     * and root mode as well, not just behind the VPN interface.
     */
    private fun startNetworkMonitor(service: Service) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (networkMonitor != null) return

        val connectivity = service.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        lateinit var monitor: NetworkMonitor
        monitor = NetworkMonitor(
            connectivity = connectivity,
            onUnderlyingNetworksChanged = { networks -> serviceControl?.get()?.setUnderlyingNetworks(networks) },
            // A stop clears networkMonitor before it stops the core, so a handover scheduled by a
            // monitor that is no longer the current one must not reload.
            onHandover = { requestReload(monitor) },
        )
        networkMonitor = monitor
        monitor.register()
    }

    /** Starts a recovery for [monitor]; one that is already running gives way to it. */
    private fun requestReload(monitor: NetworkMonitor): Unit = synchronized(reloadLock) {
        if (networkMonitor !== monitor) return
        val previous = reloadJob
        previous?.cancel()
        reloadJob = reloadScope.launch {
            // A native start cannot be interrupted, and two of them must not overlap. The wait must
            // outlive a cancellation too: a stop joins only the newest job.
            withContext(NonCancellable) { previous?.join() }
            ensureActive()
            recover(monitor)
        }
    }

    /**
     * Brings the core back after the upstream network changed. When that fails for good the service
     * stops: a VPN interface without a core would only swallow the traffic.
     */
    private suspend fun recover(monitor: NetworkMonitor) {
        val service = getService() ?: return
        synchronized(reloadLock) {
            if (networkMonitor !== monitor) return
            isRecovering = true
        }
        connectionTestScope.coroutineContext.cancelChildren()
        MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_RELOADING, "")

        val outcome = try {
            retryReload(
                stillCurrent = { networkMonitor === monitor },
                hasNetwork = { monitor.hasUpstream },
                reload = { reloadCore(service) },
            )
        } finally {
            // A stop that came while the core was starting found nothing to stop.
            if (networkMonitor == null && isRunning()) stopLoop()
        }
        LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core reload outcome=$outcome")

        when (outcome) {
            ReloadOutcome.RELOADED -> {
                synchronized(reloadLock) {
                    if (networkMonitor !== monitor) return
                    isRecovering = false
                }
                NotificationManager.showNotification(currentConfig, VpnNotificationState.CONNECTED)
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_RELOADED, "")
            }

            // stopService() runs on the main thread, as it does for a stop command.
            ReloadOutcome.GAVE_UP -> withContext(Dispatchers.Main) {
                if (networkMonitor === monitor) {
                    reportLost(service, LostReason.RELOAD_FAILED)
                    serviceControl?.get()?.stopService()
                }
            }

            ReloadOutcome.OFFLINE, ReloadOutcome.ABANDONED -> Unit
        }
    }

    /**
     * Restarts the core in place: the service, the notification and the VPN interface all stay up.
     *
     * The config is rebuilt on purpose, outbound server domains are resolved while building it and
     * an address resolved on a network that is gone can be unusable on the new one.
     *
     * @return True if the core is running again.
     */
    private fun reloadCore(service: Service): Boolean {
        var selected: SelectedProfileResolver.Result.Found? = null
        return try {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core reload start...")

            if (isRunning()) coreController.stopLoop()
            val profile = resolveLaunchProfile()
            selected = profile
            launchCore(service, currentVpnInterface, profile, VpnNotificationState.RECOVERING)

            LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core reload finished")
            true
        } catch (e: Exception) {
            logLaunchFailure(service, "reload", selected?.guid, e)
            false
        }
    }

    /**
     * Queries and resets all outbound traffic counters in one core call.
     * Go side format: tag,direction,value;tag,direction,value;
     */
    fun queryAllOutboundTrafficStats(): List<OutboundTrafficStat> {
        // The stats manager is gone once the core stops, querying it then reaches into freed state.
        if (!isRunning()) return emptyList()

        val payload = coreController.queryAllOutboundTrafficStats()

        val result = ArrayList<OutboundTrafficStat>()

        payload.split(';').forEach { entry ->
            if (entry.isBlank()) return@forEach

            val parts = entry.split(',', limit = 3)
            if (parts.size != 3) return@forEach

            val value = parts[2].toLongOrNull() ?: return@forEach

            result.add(
                OutboundTrafficStat(
                    tag = parts[0],
                    direction = parts[1],
                    value = value,
                )
            )
        }
//        LogUtil.d(AppConfig.TAG, "Queried outbound traffic stats: $result")
        return result
    }

    /**
     * Measures the connection delay for the current V2Ray configuration.
     * Tests with primary URL first, then falls back to alternative URL if needed.
     * Also fetches remote IP information if the delay test was successful.
     */
    private fun measureV2rayDelay(requestId: String) {
        val service = getService() ?: return
        if (!isRunning() || isRecovering) {
            MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_CANCEL, "", requestId)
            return
        }

        connectionTestScope.coroutineContext.cancelChildren()
        connectionTestScope.launch {
            var time = -1L
            var errorStr = ""

            try {
                time = coreController.measureDelay(SettingsManager.getDelayTestUrl())
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to measure delay", e)
                errorStr = e.message?.substringAfter("\":").orEmpty()
            }
            if (time == -1L) {
                ensureActive()
                try {
                    time = coreController.measureDelay(SettingsManager.getDelayTestUrl(true))
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to measure delay", e)
                    errorStr = e.message?.substringAfter("\":").orEmpty()
                }
            }

            ensureActive()
            val endpoint = if (time >= 0) SpeedtestManager.getRemoteIPInfo() else null
            val result = ConnectionTestResult(
                delayMillis = time,
                errorMessage = errorStr,
                country = endpoint?.country,
                ipAddress = endpoint?.ipAddress,
            )
            withContext(Dispatchers.Main.immediate) {
                if (isRunning()) {
                    MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_RESULT, result, requestId)
                } else {
                    MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_CANCEL, "", requestId)
                }
            }
        }.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_CANCEL, "", requestId)
            }
        }
    }

    /**
     * Gets the current service instance.
     * @return The current service instance, or null if not available.
     */
    private fun getService(): Service? {
        return serviceControl?.get()?.getService()
    }

    /**
     * Core callback handler implementation for handling V2Ray core events.
     * Handles startup, shutdown, socket protection, and status emission.
     */
    private class CoreCallback : CoreCallbackHandler {
        /**
         * Called when V2Ray core starts up.
         * @return 0 for success, any other value for failure.
         */
        override fun startup(): Long {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: CoreCallback startup")
            return 0
        }

        /**
         * Called when V2Ray core shuts down.
         * @return 0 for success, any other value for failure.
         */
        override fun shutdown(): Long {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: CoreCallback shutdown")
            return 0
        }

        /**
         * Called when V2Ray core emits status information.
         * @param l Status code.
         * @param s Status message.
         * @return Always returns 0.
         */
        override fun onEmitStatus(l: Long, s: String?): Long {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: CoreCallback onEmitStatus $s")
            return 0
        }
    }

    /**
     * Process finder implementation for Xray core.
     * Uses ConnectivityManager to find the owning UID of a connection based on network parameters.
     */
    private class XrayProcessFinder(context: Context) : ProcessFinder {
        private val cm: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)

        override fun findProcessByConnection(network: String, srcIP: String, srcPort: Long, destIP: String, destPort: Long): Long {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return -1L
            if (cm == null) return -1L
            val proto = when (network) {
                "tcp" -> OsConstants.IPPROTO_TCP
                "udp" -> OsConstants.IPPROTO_UDP
                else -> return -1L
            }

            if (destIP.isBlank() || destPort == 0L) {
                LogUtil.d(AppConfig.TAG, "ProcessFinder: Find $network connection from $srcIP:$srcPort to :$destPort, (no dest)")
                return -1L
            }

            return try {
                val uid = cm.getConnectionOwnerUid(
                    proto,
                    InetSocketAddress(srcIP, srcPort.toInt()),
                    InetSocketAddress(destIP, destPort.toInt())
                ).toLong()
                LogUtil.d(AppConfig.TAG, "ProcessFinder: Find $network connection from $srcIP:$srcPort to $destIP:$destPort, uid=$uid")
                //LogUtil.d(AppConfig.TAG, "ProcessFinder: Find $network connection from $srcIP:$srcPort to $destIP:$destPort, uid=$uid,${PackageUidResolver.uidToPackageName(uid.toString())}")

                uid
            } catch (_: Exception) {
                -1L
            }
        }
    }

    /**
     * Broadcast receiver for handling messages sent to the service.
     * Handles registration, service control, and screen events.
     */
    private class ReceiveMessageHandler : BroadcastReceiver() {
        /**
         * Handles received broadcast messages.
         * Processes service control messages and screen state changes.
         * @param ctx The context in which the receiver is running.
         * @param intent The intent being received.
         */
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val serviceControl = serviceControl?.get() ?: return
            when (intent?.getIntExtra("key", 0)) {
                AppConfig.MSG_REGISTER_CLIENT -> {
                    val state = when {
                        isRecovering -> AppConfig.MSG_STATE_RELOADING
                        isRunning() -> AppConfig.MSG_STATE_RUNNING
                        else -> AppConfig.MSG_STATE_NOT_RUNNING
                    }
                    MessageHelper.sendMsg2UI(serviceControl.getService(), state, "")
                }

                AppConfig.MSG_UNREGISTER_CLIENT -> {
                    // nothing to do
                }

                AppConfig.MSG_STATE_START -> {
                    // nothing to do
                }

                AppConfig.MSG_STATE_STOP -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Stop service")
                    // The notification sends this without LauncherManager, and a start that was still
                    // running when the user cancelled it has recorded "on" since.
                    MmkvManager.encodeSessionOn(false)
                    serviceControl.stopService()
                }

                AppConfig.MSG_STATE_RESTART -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Restart service")
                    // The UI and daemon run in separate processes, so acknowledge the active
                    // daemon before stopping it instead of relying on possibly stale UI state.
                    if (isOrderedBroadcast) resultCode = Activity.RESULT_OK

                    val pendingResult = goAsync()
                    lifecycleScope.launch {
                        try {
                            serviceControl.stopService()
                            delay(500L)
                            val service = serviceControl.getService()
                            // The stop half already reported StopSuccess; without this the UI would
                            // wait forever for a start that was never requested (restart, start half).
                            LauncherManager.startService(service)?.let { reason ->
                                MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_FAILURE, reason.name)
                            }
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }

                AppConfig.MSG_MEASURE_DELAY -> {
                    if (isOrderedBroadcast) resultCode = Activity.RESULT_OK
                    measureV2rayDelay(intent.getStringExtra("content").orEmpty())
                }
            }

            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Screen off")
                    NotificationManager.stopSpeedNotification()
                }

                Intent.ACTION_SCREEN_ON -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Screen on")
                    NotificationManager.startSpeedNotification()
                }
            }
        }
    }
}
