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
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.service.DialerNativeService
import pro.depworks.frostmost.service.DialerWebviewService
import pro.depworks.frostmost.service.NetworkMonitor
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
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

    /** How long a stop waits for the core before it closes the VPN interface anyway. */
    private const val CORE_STOP_TIMEOUT_MS = 2_000L

    /** How long a start waits for the previous session to end. The screen gives up after 30 seconds. */
    private const val PREVIOUS_SESSION_TIMEOUT_MS = 10_000L

    /** A service sends itself this command once its session is up, see [confirmStart]. */
    private const val ACTION_CONFIRM_START = "pro.depworks.frostmost.action.CONFIRM_START"

    // Owns the work that must outlive one service instance: starting and stopping the core, and restarting the
    // service. A stop cancels the start and waits for it, so a start never outlives its session.
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // The recovery after a network change. stopCoreLoop() cancels it, a newer handover replaces it.
    private val reloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reloadLock = Any()
    private var reloadJob: Job? = null

    @Volatile
    private var stopJob: Job? = null

    /** The last start. A cancelled one can still be inside a native call, so whoever comes next joins it. */
    @Volatile
    private var startJob: Job? = null

    /** The start whose result still counts, null when it has ended or was cancelled. Set under [reloadLock]. */
    @Volatile
    private var activeStart: Job? = null

    /** The core holds its lock for the whole length of a start or a stop, and isRunning() would wait for it. */
    @Volatile
    private var nativeCallRunning = false

    /**
     * True from a network change until the core runs again; the core itself is down in between. Without a network
     * that lasts until one returns.
     */
    @Volatile
    var isRecovering = false
        private set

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

    /** A start is under way. Its result comes as a message. */
    val isStarting: Boolean get() = activeStart != null

    /** There is something to turn off. A switch outside the app decides by this what a tap on it does. */
    fun isTurnedOn(): Boolean = isStarting || isRecovering || isRunning()

    /**
     * Checks if the V2Ray service is running.
     * A controller that was never created cannot run anything, so it is not created to answer this.
     * A core that is just starting or stopping does not run; the answer never waits for it.
     * @return True if the service is running, false otherwise.
     */
    fun isRunning(): Boolean = !nativeCallRunning && coreControllerHolder.isInitialized() && coreController.isRunning

    /**
     * Gets the name of the currently running server.
     * @return The name of the running server.
     */
    fun getRunningServerName() = currentConfig?.remarks.orEmpty()

    /**
     * Decides what [service] does with a start command and answers one that must not start: a second
     * command leaves exactly one core, one VPN interface and one set of root rules.
     * @return The decision. On [StartDecision.START] the service has to call [launchStart]; the id of the
     * attempt is then remembered for the reply.
     */
    fun acceptStart(service: Service, intent: Intent?, startId: Int): StartDecision {
        val name = service.javaClass.simpleName
        val coreRunning = stopJob?.isActive != true && isRunning()
        val decision = startDecision(coreRunning, isStarting, isRecovering, intent?.action == ACTION_CONFIRM_START)
        when (decision) {
            StartDecision.START -> {
                // Here and not in the launcher: the system starts the VPN without it, and before the
                // interface and HEV are set up is the last moment to choose.
                SettingsManager.refreshRuntimeSocksPort()
                startAttempt = intent?.getStringExtra(MessageHelper.EXTRA_REQUEST_ID)
                lastStartFailed = false
            }

            StartDecision.ALREADY_RUNNING -> {
                LogUtil.i(AppConfig.TAG, "$name: core is already running")
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_RUNNING, "")
            }

            StartDecision.RECOVERING -> {
                LogUtil.i(AppConfig.TAG, "$name: start ignored, the core is recovering")
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_RELOADING, "")
            }

            StartDecision.STARTING -> {
                LogUtil.i(AppConfig.TAG, "$name: start ignored, another one is under way")
                // Whoever asked last waits for the answer.
                intent?.getStringExtra(MessageHelper.EXTRA_REQUEST_ID)?.let { startAttempt = it }
            }

            StartDecision.CONFIRMED -> Unit

            StartDecision.STALE -> {
                LogUtil.i(AppConfig.TAG, "$name: the session has ended before its confirmation")
                NotificationManager.cancelNotification()
                service.stopSelf(startId)
            }
        }
        return decision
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
     * Starts a session for [control] off the main thread: Android closes a service that keeps its main thread for
     * longer than 20 seconds, and a slow device needs that long. The result is sent to the UI; after a failure the
     * service is stopped.
     *
     * Refer to the official documentation for [registerReceiver](https://developer.android.com/reference/androidx/core/content/ContextCompat#registerReceiver(android.content.Context,android.content.BroadcastReceiver,android.content.IntentFilter,int):
     * `registerReceiver(Context, BroadcastReceiver, IntentFilter, int)`.
     *
     * @param setUp Takes what the run mode needs before the core. Returns why it failed, or null.
     * @param tunnel The VPN interface [setUp] has established, null in the other run modes.
     * @param routeTraffic Leads the traffic to the running core where the VPN interface does not. The session counts
     * as started only after it. Returns why it failed, or null.
     * @param onStarted Adds to a started session what it can do without.
     */
    fun launchStart(
        control: ServiceControl,
        setUp: () -> StartFailure? = { null },
        tunnel: () -> ParcelFileDescriptor? = { null },
        routeTraffic: () -> StartFailure? = { null },
        onStarted: () -> Unit = {},
    ) {
        val service = control.getService()
        // Before the start, so that the user can cancel it.
        val mFilter = IntentFilter(AppConfig.BROADCAST_ACTION_SERVICE)
        mFilter.addAction(Intent.ACTION_SCREEN_ON)
        mFilter.addAction(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(service, mMsgReceive, mFilter, Utils.receiverFlags())

        synchronized(reloadLock) {
            val previous = listOfNotNull(stopJob, reloadJob, startJob)
            lateinit var job: Job
            job = lifecycleScope.launch(Dispatchers.IO, CoroutineStart.LAZY) {
                runStart(
                    awaitPrevious = { awaitPrevious(previous) },
                    setUp = { setUpSession(service, setUp) },
                    startCore = { startCore(service, tunnel()) { activeStart === job } },
                    routeTraffic = routeTraffic,
                    commit = { if (commitStart(service, job)) finishStart(service, job, onStarted) },
                    fail = { reason -> failStart(control, job, reason) },
                )
            }
            startJob = job
            activeStart = job
            job.start()
        }
    }

    /**
     * A restart starts again while the previous core may still be closing its port, and a core started
     * then would fail.
     * @return False when the previous session is still there.
     */
    private suspend fun awaitPrevious(previous: List<Job>): Boolean {
        if (withTimeoutOrNull(PREVIOUS_SESSION_TIMEOUT_MS) { previous.joinAll() } != null) return true
        LogUtil.w(AppConfig.TAG, "StartCore-Manager: previous core is still stopping")
        return false
    }

    /** Loads the core library and takes the resources of the run mode. */
    private fun setUpSession(service: Service, setUp: () -> StartFailure?): StartFailure? = try {
        CoreNativeManager.initCoreEnv(service)
        if (processFinder == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            processFinder = XrayProcessFinder(service.applicationContext)
            coreController.registerProcessFinder(processFinder)
        }
        setUp()
    } catch (e: Exception) {
        logLaunchFailure(service, "setup", null, e)
        startFailureOf(e)
    } catch (e: LinkageError) {
        // A native library is missing or does not match. The daemon must not crash and be started again for that.
        LogUtil.e(AppConfig.TAG, "${service.javaClass.simpleName}: setup failed to load a native library", e)
        StartFailure.CORE_FAILED
    }

    private fun startCore(service: Service, vpnInterface: ParcelFileDescriptor?, isWanted: () -> Boolean): StartFailure? {
        if (isRunning()) {
            LogUtil.w(AppConfig.TAG, "StartCore-Manager: Core already running")
            return StartFailure.CORE_FAILED
        }
        var selected: SelectedProfileResolver.Result.Found? = null
        return try {
            val profile = resolveLaunchProfile()
            selected = profile
            synchronized(reloadLock) {
                if (isWanted()) currentVpnInterface = vpnInterface
            }
            launchCore(service, vpnInterface, profile, VpnNotificationState.CONNECTING, isWanted)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logLaunchFailure(service, "start", selected?.guid, e)
            startFailureOf(e)
        }
    }

    /** Records and announces the session, unless a stop came first: both take [reloadLock]. */
    private fun commitStart(service: Service, job: Job): Boolean = synchronized(reloadLock) {
        if (activeStart !== job) return false
        activeStart = null
        MmkvManager.encodeSessionOn(true)
        NotificationManager.showNotification(currentConfig, VpnNotificationState.CONNECTED)
        NotificationManager.cancelLost(service)
        MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_SUCCESS, "", startAttempt)
        startNetworkMonitor(service)
        true
    }

    /** The session is up. A stop may have come since, and it waits for this job before it releases anything. */
    private fun finishStart(service: Service, job: Job, onStarted: () -> Unit) {
        if (job.isActive) onStarted()
        if (job.isActive) confirmStart(service)
    }

    /**
     * Android may restart a killed service only when its last start command said so, and the command that started the
     * session was answered before the core ran. This one is answered while it runs.
     */
    private fun confirmStart(service: Service) {
        try {
            service.startService(Intent(service, service.javaClass).setAction(ACTION_CONFIRM_START))
        } catch (e: Exception) {
            // The session works; only a killed process would stay down.
            LogUtil.w(AppConfig.TAG, "${service.javaClass.simpleName}: start could not be confirmed", e)
        }
    }

    /** Not joined with the start: a service that is being destroyed waits for that on the main thread. */
    private fun failStart(control: ServiceControl, job: Job, reason: StartFailure) {
        lifecycleScope.launch(Dispatchers.Main) {
            synchronized(reloadLock) {
                if (activeStart !== job) return@launch
                activeStart = null
            }
            reportStartFailure(control.getService(), reason)
            control.stopService()
        }
    }

    /** After this the start neither reports nor records anything. [stopCoreLoop] releases what it has taken. */
    private fun cancelStart(): Unit = synchronized(reloadLock) {
        startJob?.cancel()
        activeStart = null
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
    private fun launchCore(
        service: Service,
        vpnInterface: ParcelFileDescriptor?,
        selection: SelectedProfileResolver.Result.Found,
        state: VpnNotificationState,
        isWanted: () -> Boolean,
    ) {
        val (guid, config) = selection
        LogUtil.i(AppConfig.TAG, "StartCore-Manager: Starting core loop for profile $guid")
        val result = CoreConfigManager.getV2rayConfig(service, guid, config)
        if (!result.status) {
            throw CoreStartException(StartFailure.CONFIG_INVALID, "Failed to build core configuration")
        }

        // A stop takes the notification away once. It must not come back after that.
        whileWanted(isWanted) {
            currentConfig = config
            NotificationManager.showNotification(config, state)
        }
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

        if (dialerAddr.isNotNullEmpty()) {
            CoreNativeManager.reconcileBrowserDialer(dialerAddr)
        }
        nativeCall { coreController.startLoop(result.content, tunFd) }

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

        whileWanted(isWanted) { NotificationManager.startSpeedNotification() }
        LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core started successfully")
    }

    /** Runs [action] unless the session was stopped; a stop that comes meanwhile waits for it. */
    private inline fun whileWanted(isWanted: () -> Boolean, action: () -> Unit) = synchronized(reloadLock) {
        if (!isWanted()) throw CancellationException("The session was stopped")
        action()
    }

    /** Starts and stops never overlap: each waits for the one before it. */
    private inline fun nativeCall(action: () -> Unit) {
        nativeCallRunning = true
        try {
            action()
        } finally {
            nativeCallRunning = false
        }
    }

    /**
     * Stops the V2Ray core service, or the start that is under way.
     * Unregisters broadcast receivers, stops notifications, and shuts down plugins.
     * The core itself stops in the background; "stopped" is reported when that is done.
     * Neither callback runs on the main thread, and both may find nothing to release.
     * @param timeoutMs How long the core may take before the interface is released anyway.
     * @param beforeCore Releases what leads traffic to the core. A start has ended by then.
     * @param releaseInterface Closes the VPN interface the core was started with. It can run twice.
     * @return True if the stop was started, false when there is no service to stop.
     */
    fun stopCoreLoop(
        timeoutMs: Long = CORE_STOP_TIMEOUT_MS,
        beforeCore: () -> Unit = {},
        releaseInterface: () -> Unit = {},
    ): Boolean {
        connectionTestScope.coroutineContext.cancelChildren()
        // First: a start that is still under way must not leave a monitor or a notification behind.
        cancelStart()
        val service = getService()
        if (service == null) {
            beforeCore()
            releaseInterface()
            return false
        }

        networkMonitor?.unregister()
        synchronized(reloadLock) {
            networkMonitor = null
            isRecovering = false
            reloadJob?.cancel()
            currentVpnInterface = null
        }

        // The service may be destroyed before the core is down.
        requestStop(service.applicationContext, timeoutMs, beforeCore, releaseInterface)

        NotificationManager.cancelNotification()

        try {
            service.unregisterReceiver(mMsgReceive)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to unregister receiver", e)
        }

        return true
    }

    private fun requestStop(
        context: Context,
        timeoutMs: Long,
        beforeCore: () -> Unit,
        releaseInterface: () -> Unit,
    ): Unit = synchronized(reloadLock) {
        val starting = startJob
        val pending = listOfNotNull(stopJob, reloadJob)
        stopJob = lifecycleScope.launch(Dispatchers.IO) {
            finishStop(
                timeoutMs = timeoutMs,
                stopCore = {
                    starting?.join()
                    // Before the other two: they can need the main thread, which waits for this in root mode.
                    cleanUp("release of the run mode", beforeCore)
                    // A cancelled reload can still be starting a core on the interface to be closed.
                    pending.joinAll()
                    cleanUp("stop of the browser dialer", ::stopBrowserDialer)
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

    /** The core has to stop even when a step before it fails. */
    private inline fun cleanUp(step: String, action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: $step failed", e)
        }
    }

    private fun stopBrowserDialer() {
        // Without a controller no core has run, and asking would load the library.
        if (coreControllerHolder.isInitialized()) CoreNativeManager.reconcileBrowserDialer("")
        val dialer = browserDialer ?: return
        browserDialer = null
        dialer.stop()
    }

    private fun stopLoop() {
        try {
            nativeCall { coreController.stopLoop() }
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
                reload = { reloadCore(service) { networkMonitor === monitor } },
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
    private fun reloadCore(service: Service, isWanted: () -> Boolean): Boolean {
        var selected: SelectedProfileResolver.Result.Found? = null
        return try {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core reload start...")

            if (isRunning()) nativeCall { coreController.stopLoop() }
            val profile = resolveLaunchProfile()
            selected = profile
            launchCore(service, currentVpnInterface, profile, VpnNotificationState.RECOVERING, isWanted)

            LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core reload finished")
            true
        } catch (e: CancellationException) {
            // Stopped meanwhile. The caller asks for that itself.
            false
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
            val result = ConnectionTestResult(delayMillis = time, errorMessage = errorStr)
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
                        // Neither "on" nor "off" is true yet, and the result goes to everyone who listens.
                        // Asked before the core: in root mode it is up while its rules are still being installed.
                        isStarting -> return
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
                    // The notification sends this without LauncherManager, and a start that is still under
                    // way must not record "on" after it.
                    cancelStart()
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
