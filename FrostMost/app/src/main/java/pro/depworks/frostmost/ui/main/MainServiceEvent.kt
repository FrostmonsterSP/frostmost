package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.dto.ConnectionTestResult
import pro.depworks.frostmost.dto.RealPingResult

sealed class MainServiceEvent {
    data object StateRunning : MainServiceEvent()
    data object StateNotRunning : MainServiceEvent()
    /** [attemptId] names the start of this app; null for one made by the tile, the system or a restart. */
    data class StateStartSuccess(val attemptId: String?) : MainServiceEvent()
    data class StateStartFailure(val attemptId: String?, val reason: StartFailure) : MainServiceEvent()
    data object StateStopSuccess : MainServiceEvent()
    /** The core restarts in place after a network change. */
    data object StateReloading : MainServiceEvent()
    /** An update saved another message of a provider, possibly in another process. */
    data object ProviderMessageChanged : MainServiceEvent()
    /** A check of the app, possibly in another process, found a release to offer. */
    data object AppUpdateFound : MainServiceEvent()
    data object StateReloaded : MainServiceEvent()
    data class StateLost(val reason: LostReason) : MainServiceEvent()
    data class MeasureDelayResult(val result: ConnectionTestResult, val requestId: String) : MainServiceEvent()
    data class MeasureDelayCancelled(val requestId: String) : MainServiceEvent()
    data class MeasureConfigSuccess(val result: RealPingResult, val requestId: String) : MainServiceEvent()
    data class MeasureConfigNotify(val progress: String, val requestId: String) : MainServiceEvent()
    data class MeasureConfigFinish(val requestId: String) : MainServiceEvent()
    data class MeasureConfigCancelled(val requestId: String) : MainServiceEvent()
}
