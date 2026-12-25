package pro.depworks.frostmost.ui.main

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Delayed commit of a subscription switch made while the VPN runs; the window lets the user undo it.
 * At most one switch is pending: [start] replaces the previous one and [cancel] drops it, so a stale
 * delayed commit can never fire. [scope] must be the owner's scope (the ViewModel's), so the pending
 * switch ends with its owner. [onCommit] runs on [scope] after the window and receives the group id.
 */
class PendingSwitch(
    private val scope: CoroutineScope,
    /** Read at every start: a screen reader needs a longer window than the eyes do. */
    private val delayMillis: () -> Long = { 3_000 },
    private val onCommit: (String) -> Unit,
) {
    private val _pendingId = MutableStateFlow<String?>(null)
    val pendingId: StateFlow<String?> = _pendingId.asStateFlow()

    private var job: Job? = null

    fun start(targetId: String) {
        job?.cancel()
        _pendingId.value = targetId
        job = scope.launch {
            delay(delayMillis())
            // No suspension point from here on: a cancel() cannot interleave with the commit.
            _pendingId.value = null
            job = null
            onCommit(targetId)
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _pendingId.value = null
    }
}

/**
 * A failed real-ping is `delayMillis <= 0`. The error text is ignored: the core keeps a non-empty
 * message after a successful fallback, so it cannot mean failure on its own.
 */
internal fun isServerUnreachable(delayMillis: Long): Boolean = delayMillis <= 0

/**
 * A failed update raises [UpdateFailed] for [groupId]. A successful one clears only a failed
 * update of the same group, or any failed update when [allGroups] (update all) succeeded.
 */
internal fun subscriptionUpdateIssue(
    groupId: String,
    failure: pro.depworks.frostmost.dto.SubscriptionFailure?,
    lastUpdated: Long,
    current: UpdateFailed?,
    allGroups: Boolean = false,
): UpdateFailed? = when {
    failure != null -> UpdateFailed(groupId, lastUpdated)
    current != null && (allGroups || current.groupId == groupId) -> null
    else -> current
}
