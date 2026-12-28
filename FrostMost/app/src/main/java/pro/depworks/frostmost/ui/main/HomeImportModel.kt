package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.DEFAULT_SUBSCRIPTION_ID
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.dto.SubscriptionImportResult
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.handler.ImportClassifier
import pro.depworks.frostmost.handler.ImportKind
import pro.depworks.frostmost.handler.SplitAppList
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Short messages the home models show; implemented by the ViewModel. */
internal interface HomeMessages {
    fun toast(resId: Int)
    fun toast(message: String)
    fun toastError(resId: Int)
    fun toastSuccess(resId: Int)
}

/** Imports of the home page: pasted text, links from outside, and the rules or apps that wait for a confirmation. */
internal class HomeImportModel(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MainUiState>,
    private val dataSource: MainDataSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val ports: HomePorts,
    private val messages: HomeMessages,
    private val launchLoading: (suspend CoroutineScope.() -> Unit) -> Unit,
) {
    /** One entry for pasted, scanned and file text; the type decides the path (see [ImportClassifier]). */
    fun applyImport(text: String) {
        launchLoading {
            withContext(ioDispatcher) {
                try {
                    when (val kind = ImportClassifier.classify(text)) {
                        is ImportKind.Subscription -> importSubscription(kind.url)
                        ImportKind.Config -> importConfigText(text)
                        ImportKind.Routing ->
                            uiState.update { it.copy(pendingRules = PendingRules.Import(uiState.value.selectedGroupId, text.trim())) }
                        ImportKind.Invalid -> messages.toastError(R.string.home_import_invalid)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Failed to apply import", e)
                    messages.toastError(R.string.toast_failure)
                }
            }
        }
    }

    private var linkJob: Job? = null

    /**
     * Entry for a link from outside. A subscription asks "Add «title»?" when others exist, and is added
     * at once on first run; anything else goes through the ordinary import. Never starts the VPN.
     */
    fun openLink(link: String) {
        linkJob?.cancel()
        linkJob = scope.launch(ioDispatcher) {
            try {
                val kind = ImportClassifier.classify(link)
                if (kind !is ImportKind.Subscription) {
                    applyImport(link)
                    return@launch
                }
                val stored = dataSource.getSubscriptions()
                // A repeated link just opens the subscription already added: no download, no question.
                existingSubscriptionGuid(stored, kind.url)?.let { guid ->
                    messages.toast(R.string.home_import_subscription_exists)
                    if (uiState.value.groups.none { it.id == guid }) ports.setupGroupTab().join()
                    ports.subscriptionIdChanged(guid)
                    return@launch
                }
                val has = hasSubscription(stored)
                if (!has) {
                    uiState.update { it.copy(importState = nextImportState(kind.url, false, null)) }
                    applyImport(kind.url)
                    return@launch
                }
                uiState.update { it.copy(importState = HomeImportState.Downloading(kind.url)) }
                val title = dataSource.previewSubscriptionTitle(kind.url)
                uiState.update { it.copy(importState = nextImportState(kind.url, true, title)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to open an import link", e)
                // Only a download this job started may be reset. A failure state published by
                // importSubscription (first run keeps it on screen with the address and a retry)
                // is the user's only way back, so it must survive an exception further down.
                uiState.update {
                    if (it.importState is HomeImportState.Downloading) it.copy(importState = HomeImportState.Idle) else it
                }
                messages.toastError(R.string.toast_failure)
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
    fun openRoutingLink(url: String) {
        linkJob?.cancel()
        linkJob = scope.launch(ioDispatcher) {
            try {
                val content = dataSource.downloadRoutingRuleset(url)
                if (content == null) {
                    messages.toastError(R.string.home_import_rules_failed)
                    return@launch
                }
                uiState.update { it.copy(pendingRules = PendingRules.AddRouting(uiState.value.selectedGroupId, content)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to download a routing ruleset", e)
                messages.toastError(R.string.toast_failure)
            }
        }
    }

    /**
     * Entry for a `split` deep link: downloads the app-bypass list over HTTPS, parses package names,
     * then asks for confirmation: a link of someone else must not take apps out of the VPN by itself.
     * A failed download or an empty/invalid list only shows an error and never changes stored settings.
     */
    fun openSplitLink(url: String) {
        linkJob?.cancel()
        linkJob = scope.launch(ioDispatcher) {
            try {
                val content = dataSource.downloadTextContent(url) ?: run {
                    messages.toastError(R.string.home_split_failed)
                    return@launch
                }
                val entries = SplitAppList.read(content) ?: run {
                    messages.toastError(R.string.home_split_failed)
                    return@launch
                }
                val pending = PendingRules.BypassApps(uiState.value.selectedGroupId, entries.entries, entries.skipped)
                uiState.update { it.copy(pendingRules = pending) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to load a bypass list from a link", e)
                messages.toastError(R.string.home_split_failed)
            }
        }
    }

    fun prefillImport(text: String) = uiState.update { it.copy(importDraft = text) }

    fun clearImportDraft() = uiState.update { it.copy(importDraft = null, importDraftFailure = null) }

    fun confirmLink() {
        (uiState.value.importState as? HomeImportState.Confirm)?.let { applyImport(it.url) }
    }

    fun dismissLink() {
        // Confirming dismisses this dialog while the import is already Downloading; the
        // download runs in its own job, so dismissing must not cancel it. Only a link that
        // has not started importing yet still owns linkJob.
        if (uiState.value.importState !is HomeImportState.Downloading) {
            linkJob?.cancel()
            uiState.update { it.copy(importState = HomeImportState.Idle) }
        }
    }

    fun retryImport() {
        (uiState.value.importState as? HomeImportState.Failed)?.let { applyImport(it.url) }
    }

    fun applyRoutingPreset(action: MainAction.ApplyRoutingPreset) =
        uiState.update { it.copy(pendingRules = PendingRules.Preset(action.groupId, action.type)) }

    fun dismissRules() = uiState.update { it.copy(pendingRules = null) }

    /** The predicate behind the first-run screen; reads storage: call off the main thread. */
    private fun isFirstRunNow(): Boolean = isFirstRun(hasSubscriptions(), dataSource.getServerGuidList("").size)

    /**
     * Blocking; runs on the IO dispatcher of [applyImport]. The new subscription becomes the selected
     * one; the service is never started or restarted. Progress and, on first run, failure go to [MainUiState.importState].
     */
    private suspend fun importSubscription(url: String) {
        if (!dataSource.isValidSubUrl(url)) {
            messages.toastError(R.string.home_import_insecure_url)
            uiState.update { it.copy(importState = HomeImportState.Idle) }
            return
        }
        val firstRun = isFirstRunNow()
        uiState.update { it.copy(importState = HomeImportState.Downloading(url)) }
        try {
            val guid = when (val result = dataSource.importSubscriptionUrl(url)) {
                is SubscriptionImportResult.Added -> {
                    messages.toastSuccess(R.string.home_import_subscription_added)
                    result.guid
                }
                is SubscriptionImportResult.AlreadyExists -> {
                    messages.toast(R.string.home_import_subscription_exists)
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
            ports.setupGroupTab(forceRefresh = true).join()
            ports.subscriptionIdChanged(guid)
        } finally {
            // Success, a thrown error and cancellation all end the "downloading" state; a failure keeps its own.
            uiState.update { if (it.importState is HomeImportState.Downloading) it.copy(importState = HomeImportState.Idle) else it }
        }
    }

    /** First run keeps the error on its screen; otherwise the address returns to the Add sheet with the error and a retry. */
    private fun reportImportFailure(url: String, firstRun: Boolean, reason: SubscriptionFailure) {
        uiState.update {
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
                messages.toast(dataSource.getString(R.string.title_import_config_count, count))
                ports.setupGroupTab(forceRefresh = true).join()
                ports.subscriptionIdChanged(DEFAULT_SUBSCRIPTION_ID)
            }

            countSub > 0 -> ports.setupGroupTab(forceRefresh = true)
            else -> messages.toastError(R.string.home_import_nothing_added)
        }
    }

    /** Applies the confirmed rules or list of apps, then shows them and restarts a VPN connected to their group. */
    fun confirmRules() {
        val pending = uiState.value.pendingRules ?: return
        val apps = pending as? PendingRules.BypassApps
        uiState.update { it.copy(pendingRules = null) }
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
                        messages.toastError(if (apps != null) R.string.home_split_failed else R.string.home_import_rules_failed)
                        return@withContext
                    }
                    if (apps != null) messages.toast(dataSource.getString(R.string.home_split_applied, apps.packages.size, apps.skipped))
                    else messages.toastSuccess(R.string.toast_success)
                    ports.refreshGroupSettings()
                    ports.restartIfConnected(pending.groupId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Failed to replace the routing rules", e)
                    messages.toastError(R.string.toast_failure)
                }
            }
        }
    }
}
