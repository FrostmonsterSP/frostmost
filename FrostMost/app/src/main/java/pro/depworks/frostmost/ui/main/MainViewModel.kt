package pro.depworks.frostmost.ui.main

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.dto.ConnectionTestResult
import pro.depworks.frostmost.dto.GroupMapItem
import pro.depworks.frostmost.dto.LocateTarget
import pro.depworks.frostmost.dto.RealPingResult
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.dto.SubscriptionImportResult
import pro.depworks.frostmost.dto.TestServiceMessage
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.ServersCache
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.extension.delay
import pro.depworks.frostmost.extension.isComplexType
import pro.depworks.frostmost.extension.moveItem
import pro.depworks.frostmost.handler.ImportClassifier
import pro.depworks.frostmost.handler.ImportKind
import pro.depworks.frostmost.handler.SplitAppList
import pro.depworks.frostmost.handler.isManualGroup
import pro.depworks.frostmost.handler.subscriptionDisplayName
import pro.depworks.frostmost.handler.SubscriptionInfoParser
import pro.depworks.frostmost.ui.base.BaseViewModel
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private fun applyTestDelayResults(
    servers: List<ServersCache>,
    updates: Map<String, Long>,
): List<ServersCache> = servers.map { server ->
    val delayMillis = updates[server.guid]
    if (delayMillis == null || delayMillis == server.testDelayMillis) {
        server
    } else {
        server.copy(testDelayMillis = delayMillis)
    }
}

private fun applyTestDelayResultsToRows(
    rows: List<ServerRowUiModel>,
    updates: Map<String, Long>,
): List<ServerRowUiModel> = rows.map { row ->
    val delayMillis = updates[row.guid]
    if (delayMillis == null || delayMillis == row.testDelayMillis) {
        row
    } else {
        row.copy(testDelayMillis = delayMillis)
    }
}

class MainViewModel(
    application: Application,
    private val dataSource: MainDataSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BaseViewModel(application) {

    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
    private val preloadDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    // ---------- UI state ----------
    private val _uiState = MutableStateFlow(
        MainUiState(
            selectedGroupId = dataSource.getSelectedSubscriptionId(),
            selectedGuid = dataSource.getSelectServer(),
            confirmRemove = dataSource.getConfirmRemove()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    // ---------- Groups & cache ----------
    private val cacheMutex = Mutex()
    private val groupDataCache = mutableMapOf<String, List<ServersCache>>()
    private val groupUiFlows = ConcurrentHashMap<String, MutableStateFlow<ServerGroupUiState>>()
    private val groupLoadMutexes = ConcurrentHashMap<String, Mutex>()
    private val serverOrderPersistenceJobs = mutableMapOf<String, Job>()

    private var setupGroupJob: Job? = null
    private var preloadJob: Job? = null
    private var selectedGroupLoadJob: Job? = null
    private var reloadJob: Job? = null
    private var testResultFlushJob: Job? = null
    private val pendingTestResults = linkedMapOf<String, Long>()

    private val testRequests = MainTestRequests()
    private var bulkTestJob: Job? = null

    private val initialPageReady = CompletableDeferred<Unit>()

    // ---------- Subscription switch with undo window ----------
    private val serverSelectionLock = Any()
    private val switchModel = HomeSwitchModel(
        scope = viewModelScope,
        undoMillis = dataSource::switchUndoMillis,
        ports = object : SwitchPorts {
            override fun restart(onResult: (handled: Boolean) -> Unit) = dataSource.restartService(onResult)
            override fun stop() = dataSource.stopService()
            override fun applyServer(guid: String) = synchronized(serverSelectionLock) {
                dataSource.setSelectServer(guid)
                _uiState.update { it.copy(selectedGuid = guid) }
            }
        },
    )
    @Volatile
    private var switchServerJob: Job? = null
    private var groupSettingsJob: Job? = null

    // ---------- Service events ----------
    init {
        collectServiceEvents()
        viewModelScope.launch {
            switchModel.pendingId.collect { id ->
                _uiState.update { it.copy(undoTargetId = id, undoMillis = dataSource.switchUndoMillis()) }
            }
        }
        viewModelScope.launch {
            switchModel.state.collect { snap ->
                _uiState.update {
                    it.copy(
                        isConnecting = snap.isConnecting,
                        isRecovering = snap.isRecovering,
                        serverCheck = snap.serverCheck,
                        connectionIssue = snap.connectionIssue,
                        updateIssue = snap.updateIssue,
                    )
                }
            }
        }
        setupGroupTab()
    }

    private fun collectServiceEvents() {
        viewModelScope.launch {
            dataSource.mainServiceEvent.collect { event ->
                handleServiceEvent(event)
            }
        }
    }

    private fun handleServiceEvent(event: MainServiceEvent) {
        when (event) {
            MainServiceEvent.ProviderMessageChanged -> refreshSubscriptionInfo()
            MainServiceEvent.AppUpdateFound -> refreshAppUpdate()

            MainServiceEvent.StateRunning -> {
                switchModel.onRunning(true)
                updateRunningState(true, clearTestingText = false)
                // The core runs, but whether its server answers is a question of its own.
                if (switchModel.state.value.serverCheck == ServerCheck.UNKNOWN) testCurrentServerRealPing()
            }

            MainServiceEvent.StateNotRunning -> {
                switchModel.onRunning(false)
                updateRunningState(false, clearTestingText = false)
            }

            is MainServiceEvent.StateStartSuccess -> {
                if (!switchModel.onStartSuccess(event.attemptId)) return
                updateRunningState(true)
                testCurrentServerRealPing()
            }

            is MainServiceEvent.StateStartFailure -> {
                switchModel.onStartFailure(event.attemptId, event.reason)
                updateRunningState(switchModel.isRunning)
            }

            MainServiceEvent.StateReloading -> {
                switchModel.onReloading()
                updateRunningState(true)
            }

            MainServiceEvent.StateReloaded -> {
                switchModel.onReloaded()
                updateRunningState(true)
                testCurrentServerRealPing()
            }

            is MainServiceEvent.StateLost -> {
                switchModel.onLost(event.reason)
                updateRunningState(false)
            }

            MainServiceEvent.StateStopSuccess -> {
                switchModel.onStopSuccess()
                updateRunningState(false)
            }
            is MainServiceEvent.MeasureDelayResult -> {
                if (!uiState.value.isRunning || !testRequests.completeCurrent(event.requestId)) return
                // Only a result of the current request reaches here (stale ones fail completeCurrent above).
                switchModel.onDelayResult(event.result.delayMillis)
                _uiState.update {
                    it.copy(isTesting = testRequests.isTesting, status = MainStatus.ConnectionTest(event.result))
                }
            }

            is MainServiceEvent.MeasureConfigSuccess -> {
                val request = testRequests.bulk?.takeIf { it.id == event.requestId } ?: return
                queueTestResult(event.result, request)
            }

            is MainServiceEvent.MeasureConfigNotify -> {
                if (event.requestId == testRequests.bulk?.id) {
                    _uiState.update { it.copy(status = MainStatus.TestProgress(event.progress)) }
                }
            }

            is MainServiceEvent.MeasureConfigFinish -> {
                val request = testRequests.bulk?.takeIf { it.id == event.requestId } ?: return
                val scheduledFlush = testResultFlushJob
                testResultFlushJob = viewModelScope.launch {
                    scheduledFlush?.cancelAndJoin()
                    if (testRequests.bulk?.id != request.id) return@launch
                    flushPendingTestResults(request)
                    onTestsFinished(request.id)
                }
            }

            is MainServiceEvent.MeasureDelayCancelled -> {
                if (testRequests.completeCurrent(event.requestId)) {
                    resetTestStatus()
                    repeatCheck()
                }
            }

            is MainServiceEvent.MeasureConfigCancelled -> {
                if (testRequests.completeBulk(event.requestId) != null) {
                    cancelPendingTestResults()
                    resetTestStatus()
                }
            }
        }
    }

    private fun queueTestResult(result: RealPingResult, request: MainTestRequests.Bulk) {
        pendingTestResults[result.guid] = result.delayMillis
        if (testResultFlushJob?.isActive == true) return

        testResultFlushJob = viewModelScope.launch {
            while (pendingTestResults.isNotEmpty()) {
                delay(TEST_RESULT_FLUSH_INTERVAL_MS)
                flushPendingTestResults(request)
            }
        }
    }

    private suspend fun flushPendingTestResults(request: MainTestRequests.Bulk) {
        if (pendingTestResults.isEmpty()) return
        if (testRequests.bulk?.id != request.id) return

        val updates = cacheMutex.withLock {
            val drained = pendingTestResults.toMap()
            pendingTestResults.clear()
            groupDataCache[request.groupId]?.let { cached ->
                groupDataCache[request.groupId] = applyTestDelayResults(cached, drained)
            }
            drained
        }
        if (updates.isEmpty()) return
        if (testRequests.bulk?.id != request.id) return
        mutableServerGroupState(request.groupId).update { current ->
            current.copy(
                servers = applyTestDelayResults(current.servers, updates),
                rows = applyTestDelayResultsToRows(current.rows, updates),
            )
        }
    }

    internal fun formatStatus(status: MainStatus): String = when (status) {
        MainStatus.Disconnected -> dataSource.getString(R.string.connection_not_connected)
        MainStatus.Connected -> dataSource.getString(R.string.connection_connected)
        MainStatus.Testing -> dataSource.getString(R.string.connection_test_testing)
        is MainStatus.TestProgress -> dataSource.getString(
            R.string.connection_running_task_left,
            status.progress
        )

        is MainStatus.ConnectionTest -> formatConnectionTestResult(status.result)
    }

    private fun formatConnectionTestResult(result: ConnectionTestResult): String {
        return if (result.delayMillis >= 0) {
            val delay = dataSource.getString(R.string.server_test_delay_value, result.delayMillis)
            dataSource.getString(R.string.connection_test_available, delay)
        } else {
            val detail = result.errorMessage.ifBlank {
                dataSource.getString(R.string.connection_test_empty_message)
            }
            dataSource.getString(R.string.connection_test_error, detail)
        }
    }

    // ---------- Public state accessors ----------
    internal fun serverGroupState(groupId: String): StateFlow<ServerGroupUiState> =
        mutableServerGroupState(groupId).asStateFlow()

    // Search belongs to the open modal. Never replace the group cache used by the card or bulk commands.
    internal fun serverMatches(groupId: String, query: String) =
        serverGroupState(groupId).map { group -> searchServerRows(group.rows, query) }
            .flowOn(defaultDispatcher)

    private fun mutableServerGroupState(groupId: String): MutableStateFlow<ServerGroupUiState> =
        groupUiFlows.computeIfAbsent(groupId) { MutableStateFlow(ServerGroupUiState()) }

    private fun currentServers(): List<ServersCache> =
        mutableServerGroupState(uiState.value.selectedGroupId).value.servers

    // ---------- Action handler ----------
    fun onAction(action: MainAction) {
        when (action) {
            MainAction.Initialize -> initialize()
            MainAction.RefreshGroups -> setupGroupTab(forceRefresh = true)
            MainAction.TestAllServers -> testAllRealPing(true)
            is MainAction.TestGroupServers -> testAllRealPing(groupId = action.groupId)
            MainAction.CancelTesting -> cancelAllPing()
            MainAction.RemoveAllServers -> removeAllServerAsync()
            MainAction.RemoveDuplicateServers -> removeDuplicateServerAsync()
            MainAction.RemoveInvalidServers -> removeInvalidServerAsync()
            MainAction.SortByTestResults -> sortByTestResultsAsync()
            MainAction.UpdateSubscriptions -> importConfigViaSub(uiState.value.selectedGroupId)
            is MainAction.UpdateGroupSubscription -> importConfigViaSub(action.groupId)
            is MainAction.UpdateCard -> updateCard(action.groupId)
            MainAction.ExportAll -> exportAllAsync()
            is MainAction.SelectGroup -> subscriptionIdChanged(action.groupId)
            is MainAction.SelectServer -> selectServer(action.guid)
            is MainAction.SwitchSubscription -> switchSubscription(action.groupId, action.fromId)
            MainAction.UndoSwitch -> undoSwitch()
            MainAction.VpnPermissionDenied -> {
                _uiState.update { it.copy(vpnExplanation = false) }
                switchModel.onPermissionDenied()
            }
            MainAction.ExplainVpnPermission -> _uiState.update { it.copy(vpnExplanation = true) }
            MainAction.DismissVpnExplanation -> _uiState.update { it.copy(vpnExplanation = false) }
            MainAction.UpdateAndRetry -> updateAndRetry()
            MainAction.RecheckServer -> recheckServer()
            is MainAction.ReadMessage -> readMessage(action.groupId)
            is MainAction.ApplyAppsMode -> applyAppsMode(action.groupId, action.mode)
            MainAction.OpenListWindow -> {
                _uiState.update { it.copy(listUpdate = null) }
                refreshGroupSettings()
            }
            is MainAction.SaveListAddress -> saveListAddress(action)
            is MainAction.UpdateList -> updateList(action)
            is MainAction.ProtectList -> protectList(action)
            MainAction.RefreshAppUpdate -> refreshAppUpdate()
            is MainAction.Visible -> dataSource.setVisible(action.visible)
            is MainAction.DismissAppUpdate -> dismissAppUpdate(action.version)
            MainAction.StartAppUpdate -> _uiState.update { it.copy(appUpdate = null) }
            is MainAction.RemoveServer -> removeServerAndRefresh(action.guid)
            is MainAction.ApplyImport -> applyImport(action.text)
            is MainAction.PrefillImport -> _uiState.update { it.copy(importDraft = action.text) }
            MainAction.ClearImportDraft -> _uiState.update { it.copy(importDraft = null, importDraftFailure = null) }
            is MainAction.OpenLink -> openLink(action.url)
            is MainAction.OpenRoutingLink -> openRoutingLink(action.url)
            is MainAction.OpenSplitLink -> openSplitLink(action.url)
            MainAction.ConfirmLink -> (uiState.value.importState as? HomeImportState.Confirm)?.let { applyImport(it.url) }
            MainAction.DismissLink -> {
                // Confirming dismisses this dialog while the import is already Downloading; the
                // download runs in its own job, so dismissing must not cancel it. Only a link that
                // has not started importing yet still owns linkJob.
                if (uiState.value.importState !is HomeImportState.Downloading) {
                    linkJob?.cancel()
                    _uiState.update { it.copy(importState = HomeImportState.Idle) }
                }
            }
            MainAction.RetryImport -> (uiState.value.importState as? HomeImportState.Failed)?.let { applyImport(it.url) }
            is MainAction.ApplyRoutingPreset ->
                _uiState.update { it.copy(pendingRules = PendingRules.Preset(action.groupId, action.type)) }
            MainAction.ConfirmRules -> confirmRules()
            MainAction.DismissRules -> _uiState.update { it.copy(pendingRules = null) }
            MainAction.LocateHandled -> consumeLocateTarget()
            is MainAction.ShareQRCode -> {
                val bitmap = dataSource.share2QRCode(action.guid)
                _uiState.update { it.copy(shareQRCodeBitmap = bitmap) }
            }

            MainAction.DismissQRCodeDialog -> {
                _uiState.update { it.copy(shareQRCodeBitmap = null) }
            }

            MainAction.ToggleService,
            MainAction.TestCurrentServer,
            MainAction.ImportQRcode,
            MainAction.ImportClipboard,
            MainAction.ImportConfigLocal,
            is MainAction.ImportManually,
            MainAction.RestartService,
            MainAction.LocateSelectedServer,
            is MainAction.EditServer,
            is MainAction.ShareClipboard,
            is MainAction.ShareFullContent,
            MainAction.RequestVpnPermission,
            is MainAction.CopyIssueReport,
            is MainAction.OpenSubscriptionLink -> {
                // Handled by Activity via its onAction lambda
            }
        }
    }

    // ---------- App update ----------
    private fun refreshAppUpdate() {
        viewModelScope.launch {
            val offer = withContext(ioDispatcher) { dataSource.pendingAppUpdate() }
            _uiState.update { it.copy(appUpdate = offer) }
        }
    }

    /** "Update" is about the subscription, so a failed check of the app is not shown there. */
    private fun checkAppUpdate() {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) { dataSource.checkAppUpdate() }
                refreshAppUpdate()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "App update check with a subscription failed", e)
            }
        }
    }

    private fun dismissAppUpdate(version: String) {
        _uiState.update { it.copy(appUpdate = null) }
        viewModelScope.launch(ioDispatcher) { dataSource.dismissAppUpdate(version) }
    }

    // ---------- Initialization ----------
    fun initialize() {
        viewModelScope.launch(preloadDispatcher) {
            try {
                initialPageReady.await()
                delay(32)
                dataSource.initAssets()
                dataSource.syncSubscriptions()
                dataSource.scheduleAppUpdateCheck()
                dataSource.removeOldCopies()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LogUtil.e(AppConfig.TAG, "Main background initialization failed", error)
            }
        }
    }

    fun refreshUiSettings() {
        _uiState.update {
            it.copy(
                confirmRemove = dataSource.getConfirmRemove(),
            )
        }
        refreshGroupSettings()
    }

    /** Reads the rules and the apps of every group again; a screen or an update may have changed them. */
    private fun refreshGroupSettings(): Job {
        groupSettingsJob?.cancel()
        return viewModelScope.launch {
            try {
                val settings = withContext(ioDispatcher) {
                    dataSource.getSubscriptions().associate { it.guid to dataSource.groupSettings(it.guid) }
                }
                _uiState.update { it.copy(groupSettings = settings) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to read the rules and the apps of the groups", error)
            }
        }.also { groupSettingsJob = it }
    }

    // ---------- Group & server loading ----------
    private suspend fun buildServersCache(guids: List<String>): List<ServersCache> =
        guids.mapNotNull { guid ->
            currentCoroutineContext().ensureActive()
            val profile = dataSource.decodeServerConfig(guid) ?: return@mapNotNull null
            val affiliation = dataSource.decodeAffiliationInfo(guid)
            ServersCache(
                guid = guid,
                profile = profile.copy(),
                testDelayMillis = affiliation?.testDelayMillis ?: 0L
            )
        }

    private suspend fun loadGroup(
        groupId: String,
        forceRefresh: Boolean = false
    ): List<ServersCache> {
        val loadMutex = groupLoadMutexes.computeIfAbsent(groupId) { Mutex() }
        return loadMutex.withLock {
            if (!forceRefresh) {
                cacheMutex.withLock { groupDataCache[groupId]?.let { return@withLock it } }
            }
            val servers = buildServersCache(dataSource.getServerGuidList(groupId))
            currentCoroutineContext().ensureActive()
            cacheMutex.withLock { groupDataCache[groupId] = servers }
            servers
        }
    }

    private fun updateGroupUi(groupId: String, servers: List<ServersCache>) {
        mutableServerGroupState(groupId).value = ServerGroupUiState(
            servers = servers,
            rows = buildServerRows(groupId, servers)
        )
    }

    private fun buildServerRows(groupId: String, servers: List<ServersCache>): List<ServerRowUiModel> {
        val subscriptionRemarks = if (groupId.isEmpty()) {
            servers.asSequence()
                .map { it.profile.subscriptionId }
                .filter { it.isNotEmpty() }
                .distinct()
                .associateWith { subscriptionId ->
                    subscriptionDisplayName(
                        subscriptionId,
                        dataSource.getSubscriptionItem(subscriptionId)?.remarks.orEmpty(),
                        dataSource.getString(R.string.subscription_default_name),
                    )
                }
        } else {
            emptyMap()
        }
        return servers.map { server ->
            buildServerRowUiModel(
                server = server,
                subscriptionRemarks = subscriptionRemarks[server.profile.subscriptionId].orEmpty()
            )
        }
    }

    fun getSubscriptions(): List<SubscriptionCache> = dataSource.getSubscriptions()

    /** Runs on IO: a stored "All" of an older version or a removed group resolves to the selected server's group. */
    private fun resolveSelectedGroup(groups: List<GroupMapItem>): String {
        val current = uiState.value.selectedGroupId
        val ids = groups.map { it.id }
        val needsServerGroup = current.isEmpty() || current !in ids
        val serverGroup = if (needsServerGroup) {
            dataSource.getSelectServer()?.let { dataSource.decodeServerConfig(it)?.subscriptionId?.ifEmpty { DEFAULT_SUBSCRIPTION_ID } }
        } else null
        val resolved = resolveHomeGroup(ids, current, serverGroup)
        if (resolved != current) {
            dataSource.setSelectedSubscriptionId(resolved)
        }
        return resolved
    }

    private fun radialPreloadOrder(groups: List<GroupMapItem>, selectedIndex: Int): List<String> {
        if (groups.isEmpty()) return emptyList()
        val result = ArrayList<String>((groups.size - 1).coerceAtLeast(0))
        for (distance in 1 until groups.size) {
            val right = selectedIndex + distance
            val left = selectedIndex - distance
            if (right in groups.indices) result += groups[right].id
            if (left in groups.indices) result += groups[left].id
        }
        return result
    }

    fun setupGroupTab(forceRefresh: Boolean = false): Job {
        setupGroupJob?.cancel()
        preloadJob?.cancel()
        selectedGroupLoadJob?.cancel()

        return viewModelScope.launch(ioDispatcher) {
            try {
                if (forceRefresh) {
                    cacheMutex.withLock { groupDataCache.clear() }
                }
                val subscriptions = dataSource.getSubscriptions()
                val defaultGroupName = dataSource.getString(R.string.subscription_default_name)
                val groups = subscriptions.map {
                    GroupMapItem(
                        id = it.guid,
                        remarks = subscriptionDisplayName(it.guid, it.subscription.remarks, defaultGroupName),
                        usageInfo = it.subscription.usageInfo?.let { info ->
                            SubscriptionInfoParser.withWebPageFallback(info, it.subscription.url)
                        },
                        readAnnounceHash = it.subscription.readAnnounceHash,
                    )
                }
                val urls = subscriptionUrls(subscriptions)
                val serverCount = dataSource.getServerGuidList("").size
                val selectedGroup = resolveSelectedGroup(groups)
                val validIds = groups.mapTo(HashSet()) { it.id }
                groupUiFlows.keys.removeAll { it !in validIds }
                groupLoadMutexes.keys.removeAll { it !in validIds }

                _uiState.update {
                    it.copy(
                        groups = groups,
                        subscriptionUrls = urls,
                        serverCount = serverCount,
                        selectedGroupId = selectedGroup,
                        selectedGuid = dataSource.getSelectServer(),
                    )
                }
                groups.forEach { mutableServerGroupState(it.id) }
                refreshGroupSettings()

                if (groups.isEmpty()) {
                    cacheMutex.withLock { groupDataCache.clear() }
                    return@launch
                }

                loadActiveGroup(selectedGroup, forceRefresh = forceRefresh)

                if (!initialPageReady.isCompleted) {
                    initialPageReady.complete(Unit)
                }

                val selectedIndex =
                    groups.indexOfFirst { it.id == selectedGroup }.coerceAtLeast(0)
                val preloadOrder = radialPreloadOrder(groups, selectedIndex)
                preloadJob = viewModelScope.launch(preloadDispatcher) {
                    preloadOrder.forEach { groupId ->
                        ensureActive()
                        delay(32)
                        val servers = loadGroup(groupId, forceRefresh)
                        updateGroupUi(groupId, servers)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to set up group tabs", error)
            } finally {
                if (!initialPageReady.isCompleted) {
                    initialPageReady.complete(Unit)
                }
            }
        }.also { setupGroupJob = it }
    }

    // ---------- Business actions (coroutine-based) ----------
    /** One entry for pasted, scanned and file text; the type decides the path (see [ImportClassifier]). */
    private fun applyImport(text: String) {
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    when (val kind = ImportClassifier.classify(text)) {
                        is ImportKind.Subscription -> importSubscription(kind.url)
                        ImportKind.Config -> importConfigText(text)
                        ImportKind.Routing ->
                            _uiState.update { it.copy(pendingRules = PendingRules.Import(uiState.value.selectedGroupId, text.trim())) }
                        ImportKind.Invalid -> toastError(R.string.home_import_invalid)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Failed to apply import", e)
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    private var linkJob: Job? = null

    /**
     * Entry for a link from outside. A subscription asks "Add «title»?" when others exist, and is added
     * at once on first run; anything else goes through the ordinary import. Never starts the VPN.
     */
    private fun openLink(link: String) {
        linkJob?.cancel()
        linkJob = viewModelScope.launch(ioDispatcher) {
            try {
                val kind = ImportClassifier.classify(link)
                if (kind !is ImportKind.Subscription) {
                    applyImport(link)
                    return@launch
                }
                val stored = dataSource.getSubscriptions()
                // A repeated link just opens the subscription already added: no download, no question.
                existingSubscriptionGuid(stored, kind.url)?.let { guid ->
                    toast(R.string.home_import_subscription_exists)
                    if (uiState.value.groups.none { it.id == guid }) setupGroupTab().join()
                    subscriptionIdChanged(guid)
                    return@launch
                }
                val has = hasSubscription(stored)
                if (!has) {
                    _uiState.update { it.copy(importState = nextImportState(kind.url, false, null)) }
                    applyImport(kind.url)
                    return@launch
                }
                _uiState.update { it.copy(importState = HomeImportState.Downloading(kind.url)) }
                val title = dataSource.previewSubscriptionTitle(kind.url)
                _uiState.update { it.copy(importState = nextImportState(kind.url, true, title)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to open an import link", e)
                // Only a download this job started may be reset. A failure state published by
                // importSubscription (first run keeps it on screen with the address and a retry)
                // is the user's only way back, so it must survive an exception further down.
                _uiState.update {
                    if (it.importState is HomeImportState.Downloading) it.copy(importState = HomeImportState.Idle) else it
                }
                toastError(R.string.toast_failure)
            }
        }
    }

    /** A real subscription (not the "All" group, not a manual group) exists. Reads storage: call off the main thread. */
    private fun hasSubscriptions(): Boolean = hasSubscription(dataSource.getSubscriptions())

    private fun hasSubscription(stored: List<SubscriptionCache>): Boolean =
        stored.any { it.guid.isNotEmpty() && it.subscription.url.isNotBlank() }

    /**
     * Entry for a `routing` deep link: downloads the ruleset over http(s), validates it parses as a
     * non-empty ruleset array, then asks for confirmation before adding it (existing sets stay put).
     * A failed download or an invalid payload only shows an error and never changes the stored rules.
     */
    private fun openRoutingLink(url: String) {
        linkJob?.cancel()
        linkJob = viewModelScope.launch(ioDispatcher) {
            try {
                val content = dataSource.downloadRoutingRuleset(url)
                if (content == null) {
                    toastError(R.string.home_import_rules_failed)
                    return@launch
                }
                _uiState.update { it.copy(pendingRules = PendingRules.AddRouting(uiState.value.selectedGroupId, content)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to download a routing ruleset", e)
                toastError(R.string.toast_failure)
            }
        }
    }

    /**
     * Entry for a `split` deep link: downloads the app-bypass list over HTTPS, parses package names,
     * then asks for confirmation: a link of someone else must not take apps out of the VPN by itself.
     * A failed download or an empty/invalid list only shows an error and never changes stored settings.
     */
    private fun openSplitLink(url: String) {
        linkJob?.cancel()
        linkJob = viewModelScope.launch(ioDispatcher) {
            try {
                val content = dataSource.downloadTextContent(url) ?: run {
                    toastError(R.string.home_split_failed)
                    return@launch
                }
                val entries = SplitAppList.read(content) ?: run {
                    toastError(R.string.home_split_failed)
                    return@launch
                }
                val pending = PendingRules.BypassApps(uiState.value.selectedGroupId, entries.entries, entries.skipped)
                _uiState.update { it.copy(pendingRules = pending) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to load a bypass list from a link", e)
                toastError(R.string.home_split_failed)
            }
        }
    }

    /** The predicate behind the first-run screen; reads storage: call off the main thread. */
    private fun isFirstRunNow(): Boolean = isFirstRun(hasSubscriptions(), dataSource.getServerGuidList("").size)

    /**
     * Blocking; runs on the IO dispatcher of [applyImport]. The new subscription becomes the selected
     * one; the service is never started or restarted. Progress and, on first run, failure go to [MainUiState.importState].
     */
    private suspend fun importSubscription(url: String) {
        if (!dataSource.isValidSubUrl(url)) {
            toastError(R.string.home_import_insecure_url)
            _uiState.update { it.copy(importState = HomeImportState.Idle) }
            return
        }
        val firstRun = isFirstRunNow()
        _uiState.update { it.copy(importState = HomeImportState.Downloading(url)) }
        try {
            val guid = when (val result = dataSource.importSubscriptionUrl(url)) {
                is SubscriptionImportResult.Added -> {
                    toastSuccess(R.string.home_import_subscription_added)
                    result.guid
                }
                is SubscriptionImportResult.AlreadyExists -> {
                    toast(R.string.home_import_subscription_exists)
                    result.guid
                }
                SubscriptionImportResult.DownloadFailed -> {
                    reportImportFailure(url, firstRun, SubscriptionFailure.DOWNLOAD)
                    return
                }
                SubscriptionImportResult.NoServers -> {
                    reportImportFailure(url, firstRun, SubscriptionFailure.NO_SERVERS)
                    return
                }
            }
            setupGroupTab(forceRefresh = true).join()
            subscriptionIdChanged(guid)
        } finally {
            // Success, a thrown error and cancellation all end the "downloading" state; a failure keeps its own.
            _uiState.update { if (it.importState is HomeImportState.Downloading) it.copy(importState = HomeImportState.Idle) else it }
        }
    }

    /** First run keeps the error on its screen; otherwise the address returns to the Add sheet with the error and a retry. */
    private fun reportImportFailure(url: String, firstRun: Boolean, reason: SubscriptionFailure) {
        _uiState.update {
            it.copy(
                importState = importFailureState(url, firstRun, reason),
                importDraft = if (firstRun) it.importDraft else url,
                importDraftFailure = if (firstRun) it.importDraftFailure else reason,
            )
        }
    }

    /** Blocking; runs on the IO dispatcher of [applyImport]. A subscription belongs to its provider, so the servers go to "Manual". */
    private suspend fun importConfigText(configText: String) {
        val (count, countSub) = dataSource.importBatchConfig(configText, DEFAULT_SUBSCRIPTION_ID, true)
        when {
            count > 0 -> {
                toast(dataSource.getString(R.string.title_import_config_count, count))
                setupGroupTab(forceRefresh = true).join()
                subscriptionIdChanged(DEFAULT_SUBSCRIPTION_ID)
            }

            countSub > 0 -> setupGroupTab(forceRefresh = true)
            else -> toastError(R.string.home_import_nothing_added)
        }
    }

    /** Applies the confirmed rules or list of apps, then shows them and restarts a VPN connected to their group. */
    private fun confirmRules() {
        val pending = uiState.value.pendingRules ?: return
        val apps = pending as? PendingRules.BypassApps
        _uiState.update { it.copy(pendingRules = null) }
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    val applied = when (pending) {
                        is PendingRules.Preset -> {
                            dataSource.applyRoutingPreset(pending.groupId, pending.type)
                            true
                        }
                        is PendingRules.Import -> dataSource.resetRoutingRulesets(pending.groupId, pending.json)
                        is PendingRules.AddRouting -> dataSource.addRoutingRulesets(pending.groupId, pending.json)
                        is PendingRules.BypassApps -> dataSource.applyBypassApps(pending.groupId, pending.packages.toSet())
                    }
                    if (!applied) {
                        toastError(if (apps != null) R.string.home_split_failed else R.string.home_import_rules_failed)
                        return@withContext
                    }
                    if (apps != null) toast(dataSource.getString(R.string.home_split_applied, apps.packages.size, apps.skipped))
                    else toastSuccess(R.string.toast_success)
                    refreshGroupSettings()
                    restartIfConnected(pending.groupId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Failed to replace the routing rules", e)
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    // ---------- Update from the card ----------
    private var updateJob: Job? = null

    /** The button of the card shows the progress and the result itself, so nothing covers the card. */
    private fun updateCard(groupId: String) {
        if (updateJob?.isActive == true && uiState.value.updateProgress?.done != true) return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            _uiState.update { it.copy(updateProgress = UpdateProgress(groupId, done = false)) }
            val updated = try {
                updateGroup(groupId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Subscription update failed", e)
                switchModel.onUpdateResult(groupId, SubscriptionFailure.DOWNLOAD, lastUpdatedOf(groupId))
                false
            }
            checkAppUpdate()
            if (updated) {
                _uiState.update { it.copy(updateProgress = UpdateProgress(groupId, done = true)) }
                delay(UPDATE_DONE_MS)
            }
            _uiState.update { it.copy(updateProgress = null) }
        }
    }

    /** Updates one subscription; false when it failed, and the card then says so. */
    private suspend fun updateGroup(groupId: String): Boolean {
        val result = withContext(ioDispatcher) {
            dataSource.getSubscriptionItem(groupId)?.let { dataSource.updateConfigViaSub(SubscriptionCache(groupId, it)) }
        } ?: return false
        val failure = result.failure ?: SubscriptionFailure.DOWNLOAD.takeIf { result.successCount == 0 }
        switchModel.onUpdateResult(groupId, failure, lastUpdatedOf(groupId))
        if (result.configCount > 0) {
            setupGroupTab(forceRefresh = true).join()
            refreshSelectedGuid()
        }
        return failure == null
    }

    private suspend fun lastUpdatedOf(groupId: String): Long =
        withContext(ioDispatcher) { dataSource.getSubscriptionItem(groupId)?.lastUpdated ?: -1L }

    /** A server whose settings cannot be read is usually one the provider has changed. */
    private fun updateAndRetry() {
        val groupId = uiState.value.selectedGroupId
        updateCard(groupId)
        val job = updateJob ?: return
        viewModelScope.launch {
            // Wait for the servers only, not for the "done" mark that follows.
            uiState.map { it.updateProgress }.first { it?.done != false }
            if (job.isCancelled || uiState.value.updateIssue?.groupId == groupId) return@launch
            startConnecting()
        }
    }

    private fun applyAppsMode(groupId: String, mode: HomeAppsMode) {
        viewModelScope.launch {
            withContext(ioDispatcher) { dataSource.applyAppsMode(groupId, mode) }
            refreshGroupSettings()
            restartIfConnected(groupId)
        }
    }

    /** The rules and the apps of the connected server are in force; a change of another group waits for its turn. */
    private suspend fun restartIfConnected(groupId: String) {
        if (!uiState.value.isRunning || !withContext(ioDispatcher) { dataSource.isActiveGroup(groupId) }) return
        withContext(Dispatchers.Main.immediate) { switchModel.restartOnPick() }
    }

    private fun saveListAddress(action: MainAction.SaveListAddress) {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) { dataSource.saveListAddress(action.groupId, action.list, action.url) }
            refreshGroupSettings().join()
            _uiState.update { it.copy(listUpdate = HomeListUpdate(action.groupId, action.list, result)) }
        }
    }

    /** The window shows the progress and the result; when it was closed meanwhile, only the list changes. */
    private fun updateList(action: MainAction.UpdateList) {
        val progress = HomeListUpdate(action.groupId, action.list, result = null)
        _uiState.update { it.copy(listUpdate = progress) }
        viewModelScope.launch {
            val result = try {
                withContext(ioDispatcher) { dataSource.updateList(action.groupId, action.list) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to update the ${action.list} of a group", e)
                HomeListResult.UNAVAILABLE
            }
            refreshGroupSettings().join()
            _uiState.update { if (it.listUpdate == progress) it.copy(listUpdate = progress.copy(result = result)) else it }
            if (result == HomeListResult.APPLIED) restartIfConnected(action.groupId)
        }
    }

    private fun protectList(action: MainAction.ProtectList) {
        viewModelScope.launch {
            withContext(ioDispatcher) { dataSource.protectList(action.groupId, action.list, action.isProtected) }
            refreshGroupSettings()
        }
    }

    /** Takes over what an update saved about the subscriptions; their server lists stay as they are. */
    private fun refreshSubscriptionInfo() {
        viewModelScope.launch(ioDispatcher) {
            val stored = dataSource.getSubscriptions().associateBy({ it.guid }, { it.subscription })
            _uiState.update { state ->
                state.copy(
                    groups = state.groups.map { group ->
                        val item = stored[group.id] ?: return@map group
                        group.copy(
                            usageInfo = item.usageInfo?.let { SubscriptionInfoParser.withWebPageFallback(it, item.url) },
                            readAnnounceHash = item.readAnnounceHash,
                        )
                    },
                )
            }
        }
    }

    /** The provider's message was opened: its mark is gone until the text changes. */
    private fun readMessage(groupId: String) {
        val hash = uiState.value.groups.firstOrNull { it.id == groupId }?.usageInfo?.announce?.hashCode() ?: return
        _uiState.update { state ->
            state.copy(groups = state.groups.map { if (it.id == groupId) it.copy(readAnnounceHash = hash) else it })
        }
        viewModelScope.launch(ioDispatcher) { dataSource.rememberReadAnnounce(groupId, hash) }
    }

    private fun importConfigViaSub(subId: String) {
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    val result = if (subId.isEmpty()) {
                        dataSource.updateConfigViaSubAll()
                    } else {
                        val item = dataSource.getSubscriptionItem(subId) ?: return@withContext
                        dataSource.updateConfigViaSub(SubscriptionCache(subId, item))
                    }
                    when {
                        result.successCount + result.failureCount + result.skipCount == 0 ->
                            toast(R.string.title_update_subscription_no_subscription)

                        result.successCount > 0 && result.failureCount + result.skipCount == 0 ->
                            toast(
                                getQuantityString(
                                    R.plurals.title_update_config_count,
                                    result.configCount,
                                    result.configCount,
                                )
                            )

                        else ->
                            toast(dataSource.getString(R.string.title_update_subscription_result, result.configCount, result.successCount, result.failureCount, result.skipCount))
                    }
                    val lastUpdated = if (result.failure != null && subId.isNotEmpty()) {
                        dataSource.getSubscriptionItem(subId)?.lastUpdated ?: -1L
                    } else -1L
                    // "Update all" reports only the first failure, without its group: attribute it to the selected group.
                    val issueGroup = subId.ifEmpty { uiState.value.selectedGroupId }
                    switchModel.onUpdateResult(issueGroup, result.failure, lastUpdated, allGroups = subId.isEmpty())
                    if (result.configCount > 0) {
                        setupGroupTab(forceRefresh = true)
                        refreshSelectedGuid()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Subscription update failed", e)
                    toastError(R.string.toast_failure)
                }
            }
            checkAppUpdate()
        }
    }

    private fun exportAllAsync() {
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    val groupId = uiState.value.selectedGroupId
                    val list = if (groupId.isEmpty()) {
                        dataSource.getServerGuidList("")
                    } else {
                        currentServers().map { it.guid }
                    }
                    val ret = dataSource.shareNonCustomConfigsToClipboard(list)
                    if (ret > 0) {
                        toast(dataSource.getString(R.string.title_export_config_count, ret))
                    } else {
                        toastError(R.string.toast_failure)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Export failed", e)
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    /**
     * The list of a subscription belongs to its provider: the next update would undo any change of it. The menus do not
     * offer one, and a window left open over another group must not slip it through.
     */
    private fun editsManualServers(): Boolean {
        if (uiState.value.selectedGroupId == DEFAULT_SUBSCRIPTION_ID) return true
        toast(R.string.toast_action_not_allowed)
        return false
    }

    private fun removeAllServerAsync() {
        if (!editsManualServers()) return
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    val guids = currentServers().map { it.guid }
                    guids.forEach { dataSource.removeServer(it) }
                    val count = guids.size
                    viewModelScope.launch(ioDispatcher) {
                        cacheMutex.withLock { groupDataCache.clear() }
                    }
                    setupGroupTab(forceRefresh = true)
                    toast(dataSource.getString(R.string.title_del_config_count, count))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Delete all failed", e)
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    private fun removeDuplicateServerAsync() {
        if (!editsManualServers()) return
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    val seen = HashSet<ProfileItem>()
                    val duplicates = ArrayList<String>()
                    currentServers().forEach { server ->
                        val profile = server.profile
                        if (!profile.configType.isComplexType()) {
                            val identity = profile.duplicateIdentity()
                            if (!seen.add(identity)) duplicates += server.guid
                        }
                    }
                    duplicates.forEach { dataSource.removeServer(it) }
                    setupGroupTab(forceRefresh = true)
                    toast(dataSource.getString(R.string.title_del_duplicate_config_count, duplicates.size))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Delete duplicate failed", e)
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    private fun removeInvalidServerAsync() {
        if (!editsManualServers()) return
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    val count = currentServers().sumOf { dataSource.removeInvalidServerByGuid(it.guid) }
                    viewModelScope.launch(ioDispatcher) {
                        cacheMutex.withLock { groupDataCache.clear() }
                        setupGroupTab(forceRefresh = true)
                    }
                    toast(dataSource.getString(R.string.title_del_config_count, count))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Delete invalid failed", e)
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    private fun sortByTestResultsAsync() {
        if (!editsManualServers()) return
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    dataSource.sortByTestResultsForSub(DEFAULT_SUBSCRIPTION_ID)
                    cacheMutex.withLock { groupDataCache.clear() }
                    setupGroupTab(forceRefresh = true)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Sort by test results failed", e)
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    private suspend fun loadActiveGroup(
        groupId: String,
        forceRefresh: Boolean = false,
        selectDefault: Boolean = true,
    ) {
        val servers = loadGroup(groupId, forceRefresh)
        if (selectDefault) {
            val guids = servers.map { it.guid }
            currentCoroutineContext().ensureActive()
            synchronized(serverSelectionLock) {
                val state = uiState.value
                if (state.selectedGroupId == groupId && !state.isRunning && !state.isConnecting &&
                    switchServerJob?.isActive != true && state.undoTargetId == null
                ) {
                    val current = dataSource.getSelectServer()
                    val remembered = dataSource.getSubscriptionItem(groupId)?.selectedGuid
                    val resolved = resolveServerForSubscription(remembered, guids, current)
                    if (resolved != null && resolved != current) dataSource.setSelectServer(resolved)
                    _uiState.update { it.copy(selectedGuid = resolved) }
                }
            }
        }
        updateGroupUi(groupId, servers)
    }

    private fun subscriptionIdChanged(id: String, selectDefault: Boolean = true) {
        if (_uiState.value.groups.none { it.id == id }) return
        mutableServerGroupState(id)
        if (uiState.value.selectedGroupId != id) {
            synchronized(serverSelectionLock) {
                dataSource.setSelectedSubscriptionId(id)
                _uiState.update { it.copy(selectedGroupId = id) }
            }
        }
        selectedGroupLoadJob?.cancel()
        selectedGroupLoadJob = viewModelScope.launch(ioDispatcher) {
            try {
                loadActiveGroup(id, selectDefault = selectDefault)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to load selected group: $id", error)
            }
        }
    }

    fun reloadServerList() {
        val groupId = uiState.value.selectedGroupId
        selectedGroupLoadJob?.cancel()
        selectedGroupLoadJob = viewModelScope.launch(ioDispatcher) {
            loadActiveGroup(groupId, forceRefresh = true)
        }
    }

    fun reloadAllGroups(groupIds: List<String>) {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch(preloadDispatcher) {
            val selected = uiState.value.selectedGroupId
            val order = buildList {
                if (selected in groupIds) add(selected)
                addAll(groupIds.filter { it != selected })
            }
            order.forEachIndexed { index, groupId ->
                ensureActive()
                if (index > 0) delay(32)
                loadActiveGroup(groupId, forceRefresh = true)
            }
        }
    }

    private fun updateSelectedGuid(guid: String) = synchronized(serverSelectionLock) {
        dataSource.setSelectServer(guid)
        dataSource.rememberServer(uiState.value.selectedGroupId, guid)
        _uiState.update { it.copy(selectedGuid = guid) }
    }

    /** Picks a server; while connected (or connecting) the daemon restarts onto it at once. */
    private fun selectServer(guid: String) {
        if (guid == uiState.value.selectedGuid) return
        switchServerJob?.cancel()
        switchModel.onManualSelect()
        updateSelectedGuid(guid)
        switchModel.restartOnPick()
    }

    /** Requests a start; its result comes back from the service with the same id. Permissions are the caller's. */
    fun startConnecting() {
        val attemptId = UUID.randomUUID().toString()
        switchModel.beginConnecting(attemptId)
        dataSource.startService(attemptId)?.let(switchModel::onStartRejected)
    }

    /** There is nothing to start: the card explains it like any other failure. */
    fun reportNoServer() = switchModel.onStartRejected(StartFailure.NO_SERVER)

    /** The user turns the connection off or gives up on a start. */
    fun stopConnecting() {
        switchModel.onUserStop()
        dataSource.stopService()
    }

    /**
     * Switches to [groupId], coming from [fromId] — the group the caller currently shows.
     * Comparing against the caller's shown group, not against [MainUiState.selectedGroupId],
     * keeps a tap on the visible card working while [resolveSelectedGroup] persists a
     * different group mid-flight. Re-entering the same target stays allowed so a failed
     * [resolveServer] can be retried by tapping the same card again.
     */
    private fun switchSubscription(groupId: String, fromId: String) {
        val state = uiState.value
        if (state.groups.none { it.id == groupId } || groupId == fromId) return
        switchServerJob?.cancel()
        switchModel.beginSwitch(state.selectedGroupId, state.selectedGuid)
        subscriptionIdChanged(groupId, selectDefault = false)
        switchServerJob = viewModelScope.launch {
            try {
                val resolved = withContext(ioDispatcher) { resolveServer(groupId) }
                ensureActive()
                switchModel.onSwitchResolved(groupId, resolved)
                if (resolved == null && !switchModel.isRunning && !switchModel.state.value.isConnecting) {
                    _uiState.update { it.copy(selectedGuid = null) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to select server for group: $groupId", error)
            }
        }
    }

    private suspend fun resolveServer(groupId: String): String? {
        val guids = loadGroup(groupId).map { it.guid }
        return resolveServerForSubscription(
            dataSource.getSubscriptionItem(groupId)?.selectedGuid,
            guids,
            dataSource.getSelectServer(),
        )
    }

    private fun undoSwitch() {
        val origin = switchModel.beginUndo { id -> uiState.value.groups.any { it.id == id } } ?: return
        switchServerJob?.cancel()
        subscriptionIdChanged(origin.groupId, selectDefault = false)
        switchServerJob = viewModelScope.launch {
            try {
                // The origin server may have been removed meanwhile: re-resolve by id instead of trusting it.
                val resolved = withContext(ioDispatcher) {
                    resolveServerForSubscription(origin.guid, dataSource.getServerGuidList(origin.groupId))
                }
                ensureActive()
                switchModel.onUndoResolved(origin, resolved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to undo switch to group: ${origin.groupId}", error)
            }
        }
    }

    fun refreshSelectedGuid() {
        _uiState.update { it.copy(selectedGuid = dataSource.getSelectServer()) }
    }

    fun removeServerAndRefresh(guid: String) {
        // The origin server of an open undo window is still what the core runs.
        if (guid == uiState.value.selectedGuid || guid == switchModel.origin?.guid) {
            toast(R.string.toast_action_not_allowed)
            return
        }
        viewModelScope.launch(ioDispatcher) {
            if (!isManualGroup(dataSource.decodeServerConfig(guid)?.subscriptionId)) {
                toast(R.string.toast_action_not_allowed)
                return@launch
            }
            dataSource.removeServer(guid)
            cacheMutex.withLock { groupDataCache.clear() }
            setupGroupTab(forceRefresh = true).join()
        }
    }

    fun moveServer(groupId: String, fromPosition: Int, toPosition: Int) {
        val groupState = mutableServerGroupState(groupId).value
        val servers = groupState.servers.toMutableList()
        if (!servers.moveItem(fromPosition, toPosition)) return
        val rows = groupState.rows.toMutableList()
        rows.moveItem(fromPosition, toPosition)
        val guids = servers.map { it.guid }
        mutableServerGroupState(groupId).value = ServerGroupUiState(servers, rows)
        // A drag emits several moves; serialize writes so an older order cannot overwrite a newer one.
        val previousPersistenceJob = serverOrderPersistenceJobs[groupId]
        serverOrderPersistenceJobs[groupId] = viewModelScope.launch(ioDispatcher) {
            previousPersistenceJob?.join()
            dataSource.encodeServerList(guids, groupId)
            cacheMutex.withLock { groupDataCache[groupId] = servers }
        }
    }

    // ---------- Testing ----------
    fun cancelAllPing() {
        bulkTestJob?.cancel()
        bulkTestJob = null
        testRequests.cancelBulk()
        testRequests.invalidateCurrent()
        cancelPendingTestResults()
        resetTestStatus()
        dataSource.cancelAllPing()
    }

    private fun resetTestStatus() {
        _uiState.update {
            it.copy(
                isTesting = testRequests.isTesting,
                status = if (testRequests.isTesting) MainStatus.Testing
                else if (it.isRunning) MainStatus.Connected else MainStatus.Disconnected
            )
        }
    }

    /**
     * Measures the delay of a group's servers. [groupId] defaults to the selected group; the home
     * screen passes the group it actually shows, which can differ from the stored selection.
     */
    fun testAllRealPing(onlyTcp: Boolean = false, groupId: String = uiState.value.selectedGroupId) {
        cancelAllPing()
        val servers = if (groupId == uiState.value.selectedGroupId) {
            currentServers()
        } else {
            mutableServerGroupState(groupId).value.servers
        }
        if (servers.isEmpty()) {
            return
        }
        val serverGuids = servers.map { it.guid }
        mutableServerGroupState(groupId).update { current ->
            current.copy(
                servers = current.servers.map { server ->
                    if (server.testDelayMillis == 0L) server
                    else server.copy(testDelayMillis = 0L)
                },
                rows = current.rows.map { row ->
                    if (row.testDelayMillis == 0L) row
                    else row.copy(testDelayMillis = 0L)
                }
            )
        }
        val request = testRequests.beginBulk(groupId)
        val message = TestServiceMessage(
            key = AppConfig.MSG_MEASURE_CONFIG_START,
            subscriptionId = groupId,
            serverGuids = emptyList(),
            onlyTcp = onlyTcp
        )
        _uiState.update {
            it.copy(
                isTesting = true,
                status = MainStatus.Testing
            )
        }
        bulkTestJob = viewModelScope.launch {
            withContext(ioDispatcher) {
                dataSource.clearAllTestDelayResults(serverGuids)
                val resetGuids = serverGuids.toHashSet()
                cacheMutex.withLock {
                    groupDataCache[groupId]?.let { cached ->
                        groupDataCache[groupId] = cached.map { server ->
                            if (server.guid !in resetGuids || server.testDelayMillis == 0L) server
                            else server.copy(testDelayMillis = 0L)
                        }
                    }
                }
            }
            dataSource.sendMsg2TestService(message, request.id)
        }
    }

    private fun cancelPendingTestResults() {
        testResultFlushJob?.cancel()
        testResultFlushJob = null
        pendingTestResults.clear()
    }

    fun testCurrentServerRealPing() {
        if (!uiState.value.isRunning) return
        val requestId = testRequests.beginCurrent()
        switchModel.onCheckStarted()
        _uiState.update { it.copy(isTesting = true, status = MainStatus.Testing) }
        dataSource.testCurrentServerRealPing(requestId)
    }

    /** The daemon drops a check while it restarts the core or a newer check replaces it. */
    private fun repeatCheck() {
        if (!switchModel.needsCheckAgain()) return
        viewModelScope.launch {
            delay(CHECK_RETRY_MS)
            if (switchModel.needsCheckAgain()) testCurrentServerRealPing()
        }
    }

    /** The user came back to the app: a server that was silent may answer by now. */
    private fun recheckServer() {
        if (uiState.value.isRunning && uiState.value.serverCheck == ServerCheck.FAILED) testCurrentServerRealPing()
    }

    private fun onTestsFinished(requestId: String) {
        if (testRequests.completeBulk(requestId) == null) return
        resetTestStatus()
        viewModelScope.launch(ioDispatcher) {
            cacheMutex.withLock { groupDataCache.clear() }
            reloadAllGroups(_uiState.value.groups.map { it.id })
        }
    }

    fun triggerLocateSelectedServer() {
        val selected = dataSource.getSelectServer() ?: return
        val profile = dataSource.decodeServerConfig(selected) ?: return
        val groupId = profile.subscriptionId
        if (_uiState.value.groups.none { it.id == groupId }) return
        viewModelScope.launch(ioDispatcher) {
            updateGroupUi(groupId, loadGroup(groupId))
            if (_uiState.value.selectedGroupId != groupId) {
                dataSource.setSelectedSubscriptionId(groupId)
            }
            val target = LocateTarget(groupId, selected)
            _uiState.update {
                it.copy(selectedGroupId = groupId, locateTarget = target)
            }
        }
    }

    private fun consumeLocateTarget() {
        _uiState.update { it.copy(locateTarget = null) }
    }

    // ---------- Running state ----------
    private fun updateRunningState(running: Boolean, clearTestingText: Boolean = true) {
        if (!running || clearTestingText) testRequests.invalidateCurrent()
        _uiState.update { state ->
            state.copy(
                isRunning = running,
                isTesting = testRequests.isTesting,
                status = if (!clearTestingText && state.isRunning == running) state.status
                else if (running) MainStatus.Connected else MainStatus.Disconnected
            )
        }
    }

    override fun onCleared() {
        setupGroupJob?.cancel()
        preloadJob?.cancel()
        selectedGroupLoadJob?.cancel()
        reloadJob?.cancel()
        switchServerJob?.cancel()
        switchModel.cancelSwitch()
        cancelAllPing()
        dataSource.close()
        super.onCleared()
    }

    // ---------- Factory ----------
    class Factory(private val application: Application, private val dataSource: MainDataSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
                return MainViewModel(application, dataSource) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }

    private companion object {
        const val TEST_RESULT_FLUSH_INTERVAL_MS = 500L
        const val CHECK_RETRY_MS = 2_000L

        /** How long the update button says that it is done. */
        const val UPDATE_DONE_MS = 2_000L
    }
}
