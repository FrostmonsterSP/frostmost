package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.extension.delay
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Updates of subscriptions asked for on the home page: the one job, its progress and what follows it. */
internal class HomeUpdateModel(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MainUiState>,
    private val dataSource: MainDataSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val ports: HomePorts,
    private val checkAppUpdate: (SubscriptionUpdateResult?) -> Unit,
    private val onUpdateResult: (groupId: String, failure: SubscriptionFailure?, lastUpdated: Long) -> Unit,
    private val startConnecting: () -> Unit,
) {
    private companion object {
        /** How long the update button says that it is done. */
        const val UPDATE_DONE_MS = 2_000L
    }

    private var updateJob: Job? = null

    /** The button of the card shows the progress and the result itself, so nothing covers the card. */
    fun updateCard(groupId: String) = updateSubscriptions(groupId, tells = false)

    /** The one way to update subscriptions by hand. [tells]: a message has the result, as no button may be there to show it. */
    fun updateSubscriptions(groupId: String, tells: Boolean) {
        if (updateJob?.isActive == true && uiState.value.updateProgress?.done != true) return
        updateJob?.cancel()
        updateJob = scope.launch {
            uiState.update { it.copy(updateProgress = UpdateProgress(groupId, done = false)) }
            val result = if (groupId == ALL_SUBSCRIPTIONS_ID) updateAll() else updateGroup(groupId)
            if (result.configCount > 0) {
                ports.setupGroupTab(forceRefresh = true).join()
                ports.refreshSelectedGuid()
            }
            checkAppUpdate(result.takeIf { tells })
            if (result.successCount > 0 && result.failureCount == 0) {
                uiState.update { it.copy(updateProgress = UpdateProgress(groupId, done = true)) }
                delay(UPDATE_DONE_MS)
            }
            uiState.update { it.copy(updateProgress = null) }
        }
    }

    /** The shown subscription is the last one: only one failure is kept, and its card is the one on the screen. */
    private suspend fun updateAll(): SubscriptionUpdateResult {
        val shown = uiState.value.selectedGroupId
        val groups = withContext(ioDispatcher) { dataSource.getSubscriptions() }
            .filter { it.subscription.enabled && it.subscription.url.isNotBlank() }
            .map { it.guid }
            .sortedBy { it == shown }
        return groups.fold(SubscriptionUpdateResult()) { sum, groupId -> sum + updateGroup(groupId) }
    }

    /** Updates one subscription; its card says when that failed. */
    private suspend fun updateGroup(groupId: String): SubscriptionUpdateResult {
        val result = try {
            withContext(ioDispatcher) {
                dataSource.getSubscriptionItem(groupId)?.let { dataSource.updateConfigViaSub(SubscriptionCache(groupId, it)) }
            } ?: return SubscriptionUpdateResult()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Subscription update failed", e)
            SubscriptionUpdateResult(failureCount = 1)
        }
        // One deleted during the download has no card, and its failure would replace the one of another card.
        if (result.skipCount > 0 && withContext(ioDispatcher) { dataSource.getSubscriptionItem(groupId) } == null) return result
        val failure = result.failure ?: SubscriptionFailure.DOWNLOAD.takeIf { result.successCount == 0 }
        onUpdateResult(groupId, failure, lastUpdatedOf(groupId))
        return result
    }

    private suspend fun lastUpdatedOf(groupId: String): Long =
        withContext(ioDispatcher) { dataSource.getSubscriptionItem(groupId)?.lastUpdated ?: -1L }

    /** A server whose settings cannot be read is usually one the provider has changed. */
    fun updateAndRetry() {
        val groupId = uiState.value.selectedGroupId
        updateCard(groupId)
        val job = updateJob ?: return
        scope.launch {
            // Wait for the servers only, not for the "done" mark that follows.
            uiState.map { it.updateProgress }.first { it?.done != false }
            if (job.isCancelled || uiState.value.updateIssue?.groupId == groupId) return@launch
            startConnecting()
        }
    }
}
