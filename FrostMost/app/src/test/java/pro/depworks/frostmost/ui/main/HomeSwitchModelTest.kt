package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.dto.SubscriptionFailure
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeSwitchModelTest {

    private class Ports : SwitchPorts {
        var restarts = 0
        val applied = mutableListOf<String>()
        var daemonHandles = true
        override fun restart(onResult: (handled: Boolean) -> Unit) {
            restarts++
            onResult(daemonHandles)
        }
        var stops = 0
        override fun stop() { stops++ }
        override fun applyServer(guid: String) { applied += guid }
    }

    private fun TestScope.model(ports: Ports) = HomeSwitchModel(backgroundScope, { 3_000 }, ports)

    /** Connected on group "a" / server "sa". */
    private fun HomeSwitchModel.connected() { onStartSuccess() }

    @Test
    fun swipeWhileConnectedCommitsOneRestartAfterWindow() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        assertEquals("b", m.pendingId.value)
        advanceTimeBy(2_999); assertEquals(0, p.restarts)
        advanceTimeBy(2); assertEquals(1, p.restarts)
        assertNull(m.pendingId.value)
        assertTrue(m.state.value.isConnecting)
    }

    @Test
    fun swipeWhileDisconnectedOnlySelects() = runTest {
        val p = Ports(); val m = model(p)
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        advanceUntilIdle()
        assertEquals(listOf("sb"), p.applied); assertEquals(0, p.restarts)
        assertNull(m.pendingId.value); assertNull(m.origin)
    }

    @Test
    fun turningVpnOffInsideWindowCancelsTheDelayedSwitch() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        advanceTimeBy(1_000)
        m.onStopSuccess()
        advanceUntilIdle()
        assertEquals(0, p.restarts); assertNull(m.pendingId.value); assertNull(m.origin)
        assertFalse(m.state.value.isConnecting)
    }

    @Test
    fun notRunningReportCancelsTheDelayedSwitch() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        m.onRunning(false); advanceUntilIdle()
        assertEquals(0, p.restarts); assertNull(m.pendingId.value)
    }

    @Test
    fun secondSwipeKeepsFirstOriginAndReplacesWindow() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        advanceTimeBy(2_000)
        m.beginSwitch("b", "sb")
        assertNull(m.pendingId.value) // old window dropped at once
        assertEquals(HomeSwitchModel.Origin("a", "sa"), m.origin)
        m.onSwitchResolved("c", "sc")
        advanceTimeBy(3_001)
        assertEquals(1, p.restarts)
        assertEquals(listOf("sb", "sc"), p.applied)
    }

    @Test
    fun swipeAwayAndBackNeverRestarts() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        m.beginSwitch("b", "sb"); m.onSwitchResolved("a", "sa")
        advanceUntilIdle()
        assertEquals(0, p.restarts); assertNull(m.pendingId.value); assertNull(m.origin)
        assertEquals("sa", p.applied.last()) // selection returns to the server the core runs
    }

    @Test
    fun targetGroupWithoutServersDoesNotRestart() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("empty", null)
        advanceUntilIdle()
        assertEquals(0, p.restarts); assertNull(m.pendingId.value)
        assertEquals(listOf("sa"), p.applied) // selection stays on the server the core runs
    }

    @Test
    fun swipeBackFromEmptyGroupRestoresOriginServer() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        m.beginSwitch("b", "sb"); m.onSwitchResolved("empty", null)
        advanceUntilIdle()
        assertEquals(0, p.restarts); assertEquals("sa", p.applied.last())
    }

    @Test
    fun swipeWhileConnectingIsTreatedAsRunning() = runTest {
        val p = Ports(); val m = model(p)
        m.beginConnecting("1")
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        assertEquals("b", m.pendingId.value)
        advanceTimeBy(3_001)
        assertEquals(1, p.restarts)
    }

    @Test
    fun swipeDuringRestartSurvivesTheRestartsStopSuccess() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.restartOnPick()                       // e.g. a manual server pick
        m.onStopSuccess()                       // stop half of that restart
        assertTrue(m.state.value.isConnecting)
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        m.onStartSuccess()
        assertFalse(m.state.value.isConnecting)
        advanceTimeBy(3_001)
        assertEquals(2, p.restarts)
    }

    @Test
    fun stopSuccessWithoutRestartResetsConnecting() = runTest {
        val p = Ports(); val m = model(p)
        m.beginConnecting("1")
        m.onStopSuccess() // failed VPN establish reports only StopSuccess
        assertFalse(m.state.value.isConnecting)
    }

    @Test
    fun userStopAfterCommitDoesNotLeaveConnectingStuck() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        advanceTimeBy(3_001)
        m.onUserStop(); m.onStopSuccess()
        assertFalse(m.state.value.isConnecting)
    }

    @Test
    fun startRejectedResetsConnecting() = runTest {
        val m = model(Ports())
        m.beginConnecting("1"); m.onStartRejected(StartFailure.UNKNOWN)
        assertFalse(m.state.value.isConnecting)
    }

    @Test
    fun undoRestoresOriginByIdAndCancelsCommit() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        val origin = m.beginUndo { it == "a" }!!
        assertEquals(HomeSwitchModel.Origin("a", "sa"), origin)
        m.onUndoResolved(origin, "sa")
        advanceUntilIdle()
        assertEquals("sa", p.applied.last()); assertEquals(0, p.restarts); assertNull(m.pendingId.value)
    }

    @Test
    fun undoWithDeletedOriginServerFallsBackAndRestarts() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        val origin = m.beginUndo { true }!!
        m.onUndoResolved(origin, "sa2") // sa was removed; first server of group a is sa2
        assertEquals("sa2", p.applied.last()); assertEquals(1, p.restarts)
    }

    @Test
    fun undoWithDeletedOriginGroupOnlyCancels() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        assertNull(m.beginUndo { false })
        advanceUntilIdle()
        assertEquals(0, p.restarts); assertNull(m.pendingId.value); assertNull(m.origin)
        assertEquals(listOf("sb"), p.applied)
    }

    @Test
    fun undoWithNothingPendingIsIgnored() = runTest {
        val m = model(Ports())
        assertNull(m.beginUndo { true })
    }

    @Test
    fun manualSelectDropsWindowAndRestartsOnce() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        m.onManualSelect(); m.restartOnPick()
        advanceUntilIdle()
        assertEquals(1, p.restarts); assertNull(m.pendingId.value)
    }

    @Test
    fun pickWhileStoppedStillSendsRestartButDoesNotRaiseConnecting() = runTest {
        val p = Ports(); val m = model(p)
        m.restartOnPick()
        assertEquals(1, p.restarts); assertFalse(m.state.value.isConnecting)
    }

    @Test
    fun unhandledRestartDropsTheFlagItRaised() = runTest {
        val p = Ports().apply { daemonHandles = false }; val m = model(p); m.connected()
        m.restartOnPick()
        assertFalse(m.state.value.isConnecting)
        m.onStopSuccess() // a later real stop must be treated as a user stop, not a restart half
        m.beginConnecting("1"); m.onStopSuccess()
        assertFalse(m.state.value.isConnecting)
    }

    @Test
    fun unhandledRestartKeepsConnectingOfAStartInFlight() = runTest {
        val p = Ports().apply { daemonHandles = false }; val m = model(p)
        m.beginConnecting("1")
        m.restartOnPick()
        assertTrue(m.state.value.isConnecting)
    }

    @Test
    fun undoFromEmptyOriginGroupFallsBackToOriginServer() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("empty", null)
        m.beginSwitch("empty", "sa"); m.onSwitchResolved("b", "sb")
        val origin = m.beginUndo { true }!!
        assertEquals(HomeSwitchModel.Origin("empty", "sa"), origin)
        m.onUndoResolved(origin, null)
        advanceUntilIdle()
        assertEquals("sa", p.applied.last()); assertEquals(0, p.restarts)
    }

    @Test
    fun manualPickDropsStaleConnectionIssueWhileDisconnected() = runTest {
        val m = model(Ports())
        m.onStartFailure(null, StartFailure.CORE_FAILED)
        assertEquals(CORE_FAILED, m.state.value.connectionIssue)
        m.onManualSelect()
        assertNull(m.state.value.connectionIssue)
    }

    // ---------- reasons ----------

    @Test
    fun theReasonOfAFailedStartSurvivesTheFollowingStopSuccess() = runTest {
        val m = model(Ports())
        m.beginConnecting("1")
        m.onStartFailure("1", StartFailure.CONFIG_INVALID); m.onStopSuccess()
        assertEquals(ConnectionIssue.StartFailed(StartFailure.CONFIG_INVALID), m.state.value.connectionIssue)
        assertFalse(m.state.value.isConnecting)
    }

    @Test
    fun aRejectedStartNamesItsReason() = runTest {
        val m = model(Ports())
        m.beginConnecting("1"); m.onStartRejected(StartFailure.NO_SERVER)
        assertEquals(ConnectionIssue.StartFailed(StartFailure.NO_SERVER), m.state.value.connectionIssue)
        m.beginConnecting("2"); m.onStartRejected(StartFailure.PERMISSION)
        assertEquals(ConnectionIssue.PermissionDenied, m.state.value.connectionIssue)
    }

    @Test
    fun aRunningServiceClearsAStartFailureButNotAFailedCheck() = runTest {
        val m = model(Ports())
        m.onStartFailure(null, StartFailure.CORE_FAILED)
        m.onRunning(true)
        assertNull(m.state.value.connectionIssue)
        m.onDelayResult(-1)
        m.onRunning(true)
        assertEquals(ServerCheck.FAILED, m.state.value.serverCheck)
    }

    @Test
    fun deniedPermissionEndsTheStartUntilTheNextOne() = runTest {
        val m = model(Ports())
        m.beginConnecting("1"); m.onPermissionDenied()
        assertEquals(ConnectionIssue.PermissionDenied, m.state.value.connectionIssue)
        assertFalse(m.state.value.isConnecting)
        m.beginConnecting("2")
        assertNull(m.state.value.connectionIssue)
    }

    // ---------- the check of the server ----------

    @Test
    fun aConnectionIsClaimedOnlyAfterTheServerAnswered() = runTest {
        val m = model(Ports()); m.beginConnecting("1")
        assertTrue(m.onStartSuccess("1"))
        assertFalse(m.state.value.isConnecting)
        assertEquals(ServerCheck.CHECKING, m.state.value.serverCheck)
        m.onDelayResult(80)
        assertEquals(ServerCheck.OK, m.state.value.serverCheck)
        m.onDelayResult(-1)
        assertEquals(ServerCheck.FAILED, m.state.value.serverCheck)
    }

    @Test
    fun aSilentCheckFailsAfterItsTimeAndALateAnswerStillCounts() = runTest {
        val m = model(Ports()); m.connected()
        advanceTimeBy(HomeSwitchModel.CHECK_TIMEOUT_MS - 1)
        assertEquals(ServerCheck.CHECKING, m.state.value.serverCheck)
        advanceTimeBy(2)
        assertEquals(ServerCheck.FAILED, m.state.value.serverCheck)
        m.onDelayResult(900)
        assertEquals(ServerCheck.OK, m.state.value.serverCheck)
    }

    @Test
    fun anAppOpenedOverARunningVpnChecksInTheBackground() = runTest {
        val m = model(Ports())
        m.onRunning(true); m.onCheckStarted()
        // Nothing to show while the check runs, and only a failure changes the page.
        assertEquals(ServerCheck.UNKNOWN, m.state.value.serverCheck)
        m.onDelayResult(0)
        assertEquals(ServerCheck.FAILED, m.state.value.serverCheck)
    }

    @Test
    fun stoppingForgetsTheServerCheck() = runTest {
        val m = model(Ports()); m.connected()
        m.onDelayResult(0); m.onStopSuccess()
        assertEquals(ServerCheck.UNKNOWN, m.state.value.serverCheck)
        assertFalse(m.isRunning)
        advanceUntilIdle()
        assertEquals(ServerCheck.UNKNOWN, m.state.value.serverCheck)
    }

    @Test
    fun aDroppedCheckIsRepeatedOnlyWhileThePageWaitsForIt() = runTest {
        val m = model(Ports()); m.connected()
        assertTrue(m.needsCheckAgain())
        m.onReloading()
        assertFalse(m.needsCheckAgain())
        m.onReloaded(); m.onDelayResult(50)
        assertFalse(m.needsCheckAgain())
    }

    // ---------- cancelling a start ----------

    @Test
    fun aLateSuccessOfACancelledStartIsStoppedAgain() = runTest {
        val p = Ports(); val m = model(p)
        m.beginConnecting("1"); m.onUserStop()
        assertFalse(m.state.value.isConnecting)
        assertFalse(m.onStartSuccess("1"))
        assertEquals(1, p.stops)
        assertFalse(m.isRunning)
    }

    @Test
    fun aLateFailureOfACancelledStartIsNotShown() = runTest {
        val m = model(Ports())
        m.beginConnecting("1"); m.onUserStop()
        m.onStartFailure("1", StartFailure.CORE_FAILED)
        assertNull(m.state.value.connectionIssue)
    }

    @Test
    fun aStartRightAfterACancelledOneIsNotEndedByItsStop() = runTest {
        val p = Ports(); val m = model(p)
        m.beginConnecting("1"); m.onUserStop()
        m.beginConnecting("2")
        m.onStopSuccess()
        assertTrue(m.state.value.isConnecting)
        assertFalse(m.onStartSuccess("1"))
        assertEquals(0, p.stops) // the daemon answers the second start by itself
        assertTrue(m.onStartSuccess("2"))
        assertTrue(m.isRunning)
    }

    @Test
    fun aCancelledRestartDoesNotComeBack() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.restartOnPick(); m.onUserStop(); m.onStopSuccess()
        assertFalse(m.onStartSuccess(null))
        assertEquals(1, p.stops)
        // Much later a start from the tile, which has no id either, must be accepted.
        advanceTimeBy(HomeSwitchModel.CONNECT_TIMEOUT_MS + 1)
        assertTrue(m.onStartSuccess(null))
    }

    @Test
    fun aStartWithoutAnAnswerIsCancelledAndNamed() = runTest {
        val p = Ports(); val m = model(p)
        m.beginConnecting("1")
        advanceTimeBy(HomeSwitchModel.CONNECT_TIMEOUT_MS + 1)
        assertEquals(ConnectionIssue.StartFailed(StartFailure.TIMEOUT), m.state.value.connectionIssue)
        assertFalse(m.state.value.isConnecting)
        assertEquals(1, p.stops)
        assertFalse(m.onStartSuccess("1"))
        assertEquals(ConnectionIssue.StartFailed(StartFailure.TIMEOUT), m.state.value.connectionIssue)
    }

    @Test
    fun aSecondStartOfARunningCoreEndsTheWait() = runTest {
        val m = model(Ports())
        m.beginConnecting("1"); m.onRunning(true)
        assertFalse(m.state.value.isConnecting)
        assertTrue(m.isRunning)
        advanceTimeBy(HomeSwitchModel.CONNECT_TIMEOUT_MS + 1)
        assertNull(m.state.value.connectionIssue)
    }

    // ---------- network change ----------

    @Test
    fun aNetworkChangeRecoversAndThenChecksTheServer() = runTest {
        val m = model(Ports()); m.connected(); m.onDelayResult(50)
        m.onReloading()
        assertTrue(m.state.value.isRecovering); assertTrue(m.isRunning)
        // An answer that belongs to the old network says nothing.
        m.onDelayResult(50)
        assertEquals(ServerCheck.UNKNOWN, m.state.value.serverCheck)
        m.onReloaded()
        assertFalse(m.state.value.isRecovering)
        assertEquals(ServerCheck.CHECKING, m.state.value.serverCheck)
    }

    @Test
    fun aLostVpnKeepsItsReasonThroughTheStop() = runTest {
        val m = model(Ports()); m.connected()
        m.onReloading(); m.onLost(LostReason.RELOAD_FAILED); m.onStopSuccess()
        assertEquals(ConnectionIssue.Lost(LostReason.RELOAD_FAILED), m.state.value.connectionIssue)
        assertFalse(m.isRunning); assertFalse(m.state.value.isRecovering)
    }

    @Test
    fun aRevokedVpnDropsThePendingSwitch() = runTest {
        val p = Ports(); val m = model(p); m.connected()
        m.beginSwitch("a", "sa"); m.onSwitchResolved("b", "sb")
        m.onLost(LostReason.REVOKED); advanceUntilIdle()
        assertEquals(0, p.restarts); assertNull(m.pendingId.value)
    }

    @Test
    fun subscriptionFailureRaisesAndSuccessClearsOnlyThatIssue() = runTest {
        val m = model(Ports())
        m.onUpdateResult("a", SubscriptionFailure.DOWNLOAD, 7)
        assertEquals(UpdateFailed("a", 7), m.state.value.updateIssue)
        m.onUpdateResult("b", null, -1)
        assertEquals(UpdateFailed("a", 7), m.state.value.updateIssue)
        m.onUpdateResult("a", null, -1)
        assertNull(m.state.value.updateIssue)
        m.onUpdateResult("a", SubscriptionFailure.NO_SERVERS, -1, allGroups = true)
        m.onUpdateResult("b", null, -1, allGroups = true)
        assertNull(m.state.value.updateIssue)
    }

    private companion object {
        val CORE_FAILED = ConnectionIssue.StartFailed(StartFailure.CORE_FAILED)
    }
}
