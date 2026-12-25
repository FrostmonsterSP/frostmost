package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.dto.SubscriptionFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Side effects the model asks its owner to perform; implemented by the ViewModel over its data source. */
internal interface SwitchPorts {
    /** Restarts the active daemon (same message in all modes); [onResult] is false when no daemon got it. */
    fun restart(onResult: (handled: Boolean) -> Unit)

    /** Asks the daemon to stop. Lost when the daemon does not listen yet, see [HomeSwitchModel.onStartSuccess]. */
    fun stop()

    /** Persists [guid] as the selected server and publishes it to the UI state. */
    fun applyServer(guid: String)
}

/** What is known about the server behind a running core. */
enum class ServerCheck {
    /** Nobody asked yet, as when the app opens over a VPN that already runs. It counts as working. */
    UNKNOWN,
    CHECKING,
    OK,
    FAILED,
}

/**
 * Main-thread decisions for switching subscriptions while connected, connection progress and home
 * issues. Pure of Android so it can be tested on the JVM. [scope] must be the ViewModel's scope.
 *
 * The undo window lives only in memory: process death or ViewModel recreation inside the window
 * drops it. The new group and server are already persisted by then, so the group stays switched
 * but the running core is not restarted until the next restart.
 */
internal class HomeSwitchModel(
    private val scope: CoroutineScope,
    undoMillis: () -> Long = { SWITCH_UNDO_MS },
    private val ports: SwitchPorts,
) {
    companion object {
        const val SWITCH_UNDO_MS = 3_000L

        /** A start that takes longer is cancelled and reported as [StartFailure.TIMEOUT]. */
        const val CONNECT_TIMEOUT_MS = 30_000L

        /** A server that takes longer is shown as not responding; its late answer still counts. */
        const val CHECK_TIMEOUT_MS = 20_000L
    }

    /** Group and server selected before the undoable switch; ids only, never list positions. */
    data class Origin(val groupId: String, val guid: String?)

    data class Snapshot(
        /** True from a start or restart request until the daemon reports success, failure or stop. */
        val isConnecting: Boolean = false,
        /** The core restarts after a network change; the VPN counts as running meanwhile. */
        val isRecovering: Boolean = false,
        val serverCheck: ServerCheck = ServerCheck.UNKNOWN,
        val connectionIssue: ConnectionIssue? = null,
        val updateIssue: UpdateFailed? = null,
    )

    private val pending = PendingSwitch(scope, undoMillis) { onCommit() }
    val pendingId: StateFlow<String?> = pending.pendingId

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    var isRunning: Boolean = false
        private set
    var origin: Origin? = null
        private set

    /** A restart was requested and its StopSuccess has not arrived; that stop is not a user stop. */
    private var restartStopPending = false

    /** The start in flight, null when it is the start half of a restart: that one carries no id. */
    private var attempt: String? = null

    /** Starts the user gave up on. The daemon may still finish one, as a stop sent early is lost. */
    private val cancelledAttempts = mutableSetOf<String>()

    /** The same for a restart, which has no id; dropped after a while so it cannot hit a later start. */
    private var cancelledRestart: Job? = null

    /** The stop that answers a cancellation may arrive after the next start was requested. */
    private var cancelStopPending = false

    private var connectTimer: Job? = null
    private var checkTimer: Job? = null

    private val live: Boolean get() = isRunning || _state.value.isConnecting

    // ---------- Switching ----------

    /**
     * Call when the user selects another group. Drops any open window (the old delayed commit must
     * never fire) and keeps the first origin, so one undo returns to where the user started.
     */
    fun beginSwitch(currentGroupId: String, currentGuid: String?) {
        pending.cancel()
        if (live) {
            if (origin == null) origin = Origin(currentGroupId, currentGuid)
        } else {
            origin = null
        }
    }

    /** The target group's server was resolved; null means the group has no server. */
    fun onSwitchResolved(groupId: String, resolved: String?) {
        val o = origin
        if (o == null) {
            resolved?.let(::applyServer)
            return
        }
        if (resolved == null || resolved == o.guid) {
            // The core already runs this server (or there is none to run): restarting would only drop the connection.
            pending.cancel()
            origin = null
            o.guid?.let(ports::applyServer)
            return
        }
        // What is known about the server still describes the running core, so it stays until the commit.
        ports.applyServer(resolved)
        pending.start(groupId)
    }

    /** Returns the origin to restore, or null when there is nothing to undo or its group is gone. */
    fun beginUndo(groupExists: (String) -> Boolean): Origin? {
        val o = origin
        if (o == null || pending.pendingId.value == null) return null
        pending.cancel()
        origin = null
        return o.takeIf { groupExists(it.groupId) }
    }

    /** [resolved] is the origin group's server after re-resolving the origin guid; null if it has none. */
    fun onUndoResolved(origin: Origin, resolved: String?) {
        // An empty origin group resolves to nothing; fall back to the server the core still runs.
        val target = resolved ?: origin.guid ?: return
        ports.applyServer(target)
        // The core still runs the origin server; if that server is gone the core must follow the new choice.
        if (target != origin.guid) restartNow()
    }

    /** A deliberate server pick replaces the window: undo would no longer mean anything. */
    fun onManualSelect() {
        pending.cancel()
        origin = null
        clearConnectionIssue()
    }

    /**
     * Always sends the restart: the daemon, not cached UI state, decides whether it applies (it also
     * recovers a failed reload or a start that read the selection earlier). The connecting flag is
     * raised only when the UI already considers the connection live.
     */
    fun restartOnPick() = restartNow(raise = live)

    fun cancelSwitch() {
        pending.cancel()
        origin = null
    }

    private fun onCommit() {
        origin = null
        restartNow()
    }

    private fun restartNow(raise: Boolean = true) {
        val before = _state.value
        if (raise) {
            restartStopPending = true
            attempt = null
            forgetCancelledRestart()
            stopCheck()
            _state.update { it.copy(isConnecting = true, isRecovering = false) }
            startConnectTimer()
        }
        ports.restart { handled ->
            // Stale UI state: no daemon runs, so no StopSuccess/StartSuccess will ever follow.
            if (!handled && raise) {
                restartStopPending = false
                if (!before.isConnecting) {
                    connectTimer?.cancel()
                    _state.update { it.copy(isConnecting = false) }
                }
            }
        }
    }

    private fun applyServer(guid: String) {
        ports.applyServer(guid)
        clearConnectionIssue()
    }

    // ---------- Daemon state ----------

    /**
     * The daemon says whether the core runs: at the registration of the app, or as the answer to a start
     * of a core that is up already.
     */
    fun onRunning(running: Boolean) {
        isRunning = running
        if (!running) {
            if (!_state.value.isConnecting) cancelSwitch()
            stopCheck()
            _state.update { it.copy(isRecovering = false) }
            return
        }
        val answersStart = !restartStopPending
        if (answersStart) connectTimer?.cancel()
        // Another entry (tile, widget) may have started it since the failure.
        _state.update {
            it.copy(isConnecting = it.isConnecting && !answersStart, isRecovering = false, connectionIssue = null)
        }
    }

    /**
     * @param attemptId The id given to [beginConnecting], null for a start that did not come from this screen.
     * @return False for a start the user has cancelled: it is stopped again and must not be shown.
     */
    fun onStartSuccess(attemptId: String? = null): Boolean {
        if (takeCancelled(attemptId)) {
            // A newer start waits for the same daemon, which answers it by itself.
            if (!_state.value.isConnecting) ports.stop()
            return false
        }
        restartStopPending = false
        attempt = null
        isRunning = true
        connectTimer?.cancel()
        _state.update { Snapshot(updateIssue = it.updateIssue) }
        awaitServer()
        return true
    }

    fun onStartFailure(attemptId: String?, reason: StartFailure) {
        if (takeCancelled(attemptId)) return
        restartStopPending = false
        isRunning = false
        cancelSwitch()
        endWith(startIssue(reason))
    }

    fun onStopSuccess() {
        val wasRunning = isRunning
        val expected = restartStopPending || (cancelStopPending && _state.value.isConnecting)
        restartStopPending = false
        cancelStopPending = false
        isRunning = false
        stopCheck()
        if (!expected) {
            cancelSwitch()
            connectTimer?.cancel()
            _state.update { it.copy(isConnecting = false) }
        }
        _state.update { it.copy(isRecovering = false) }
        // StartFailure and Lost also end in StopSuccess; their issue must survive, so clear only after a connection that was up.
        if (wasRunning) clearConnectionIssue()
    }

    /** The core restarts in place after a network change. */
    fun onReloading() {
        isRunning = true
        connectTimer?.cancel()
        stopCheck()
        _state.update { it.copy(isConnecting = false, isRecovering = true, connectionIssue = null) }
    }

    /** The core is back, but nothing is known about the server on the new network. */
    fun onReloaded() {
        _state.update { it.copy(isRecovering = false) }
        awaitServer()
    }

    /** The VPN went down by itself. The StopSuccess that follows does not clear the reason. */
    fun onLost(reason: LostReason) {
        restartStopPending = false
        isRunning = false
        cancelSwitch()
        endWith(ConnectionIssue.Lost(reason))
    }

    /** The user turned the connection off or gave up on a start; the owner sends the stop. */
    fun onUserStop() {
        if (_state.value.isConnecting) {
            cancelStopPending = true
            cancelStart()
        }
        restartStopPending = false
        cancelSwitch()
        connectTimer?.cancel()
        stopCheck()
        _state.update { it.copy(isConnecting = false, isRecovering = false) }
    }

    fun beginConnecting(attemptId: String) {
        attempt = attemptId
        forgetCancelledRestart()
        stopCheck()
        _state.update { Snapshot(isConnecting = true, updateIssue = it.updateIssue) }
        startConnectTimer()
    }

    /** The start request never reached the daemon (setup threw before the service started). */
    fun onStartRejected(reason: StartFailure) = endWith(startIssue(reason))

    private fun startConnectTimer() {
        connectTimer?.cancel()
        connectTimer = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (!_state.value.isConnecting) return@launch
            onUserStop()
            isRunning = false
            ports.stop()
            _state.update { it.copy(connectionIssue = ConnectionIssue.StartFailed(StartFailure.TIMEOUT)) }
        }
    }

    /** Remembers the start in flight, so that its late success is not mistaken for a connection. */
    private fun cancelStart() {
        val id = attempt
        attempt = null
        if (id != null) {
            cancelledAttempts += id
        } else {
            cancelledRestart?.cancel()
            cancelledRestart = scope.launch {
                delay(CONNECT_TIMEOUT_MS)
                cancelledRestart = null
            }
        }
    }

    private fun takeCancelled(attemptId: String?): Boolean {
        if (attemptId != null) return cancelledAttempts.remove(attemptId)
        val cancelled = cancelledRestart != null
        forgetCancelledRestart()
        return cancelled
    }

    private fun forgetCancelledRestart() {
        cancelledRestart?.cancel()
        cancelledRestart = null
    }

    private fun startIssue(reason: StartFailure): ConnectionIssue =
        if (reason == StartFailure.PERMISSION) ConnectionIssue.PermissionDenied else ConnectionIssue.StartFailed(reason)

    /** Every way to end up without a connection for a reason the user has to see. */
    private fun endWith(issue: ConnectionIssue) {
        attempt = null
        connectTimer?.cancel()
        checkTimer?.cancel()
        _state.update { Snapshot(connectionIssue = issue, updateIssue = it.updateIssue) }
    }

    // ---------- Server check ----------

    /** The first answer after a start decides whether the page may claim a connection. */
    private fun awaitServer() {
        _state.update { it.copy(serverCheck = ServerCheck.CHECKING) }
        startCheckTimer()
    }

    /** A check runs. Unless the page already waits for one, it stays unnoticed until the result. */
    fun onCheckStarted() {
        if (_state.value.serverCheck != ServerCheck.CHECKING) startCheckTimer()
    }

    fun onDelayResult(delayMillis: Long) {
        if (!isRunning || _state.value.isRecovering) return
        checkTimer?.cancel()
        _state.update {
            it.copy(serverCheck = if (isServerUnreachable(delayMillis)) ServerCheck.FAILED else ServerCheck.OK)
        }
    }

    /** The daemon dropped a check, as it does while the core restarts. True when the page still waits for one. */
    fun needsCheckAgain(): Boolean = isRunning && _state.value.let {
        !it.isConnecting && !it.isRecovering && it.serverCheck == ServerCheck.CHECKING
    }

    private fun startCheckTimer() {
        checkTimer?.cancel()
        checkTimer = scope.launch {
            delay(CHECK_TIMEOUT_MS)
            _state.update { it.copy(serverCheck = ServerCheck.FAILED) }
        }
    }

    private fun stopCheck() {
        checkTimer?.cancel()
        _state.update { it.copy(serverCheck = ServerCheck.UNKNOWN) }
    }

    // ---------- Issues ----------

    fun onUpdateResult(groupId: String, failure: SubscriptionFailure?, lastUpdated: Long, allGroups: Boolean = false) {
        _state.update { it.copy(updateIssue = subscriptionUpdateIssue(groupId, failure, lastUpdated, it.updateIssue, allGroups)) }
    }

    fun onPermissionDenied() = endWith(ConnectionIssue.PermissionDenied)

    private fun clearConnectionIssue() {
        _state.update { it.copy(connectionIssue = null) }
    }
}
