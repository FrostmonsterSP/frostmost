package pro.depworks.frostmost.ui.main

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.core.LauncherManager
import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.ConnectionTestResult
import pro.depworks.frostmost.dto.RealPingResult
import pro.depworks.frostmost.dto.SubscriptionImportResult
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.dto.TestServiceMessage
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.dto.entities.ServerAffiliationInfo
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.extension.serializable
import pro.depworks.frostmost.handler.ProfileConfigManager
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.handler.GroupLists
import pro.depworks.frostmost.handler.GroupSettings
import pro.depworks.frostmost.handler.ListUpdate
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.isManualGroup
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.AppUpdateReminder
import pro.depworks.frostmost.handler.SentCopies
import pro.depworks.frostmost.handler.SubscriptionUpdater
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.util.HttpUtil
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.atomic.AtomicBoolean

class MainRepository(
    private val app: FrostMostApplication
) : MainDataSource {

    private val localizedContext: Context
        get() = AppLocaleManager.localizedContext(app)

    private val closed = AtomicBoolean(false)

    // Probe results are finite and must remain lossless until the ViewModel coalesces them.
    private val mainServiceEventChannel = Channel<MainServiceEvent>(Channel.UNLIMITED)

    override val mainServiceEvent: Flow<MainServiceEvent> = mainServiceEventChannel.receiveAsFlow()

    @Volatile
    private var isVisible = false

    private val serviceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val safeIntent = intent ?: return
            val requestId = safeIntent.getStringExtra(MessageHelper.EXTRA_REQUEST_ID).orEmpty()
            val event = when (safeIntent.getIntExtra("key", 0)) {
                AppConfig.MSG_STATE_RUNNING -> MainServiceEvent.StateRunning
                AppConfig.MSG_STATE_NOT_RUNNING -> MainServiceEvent.StateNotRunning
                AppConfig.MSG_STATE_START_SUCCESS -> MainServiceEvent.StateStartSuccess(requestId.ifEmpty { null })
                AppConfig.MSG_STATE_START_FAILURE -> MainServiceEvent.StateStartFailure(
                    requestId.ifEmpty { null },
                    StartFailure.fromCode(safeIntent.getStringExtra("content")),
                )

                AppConfig.MSG_STATE_RELOADING -> MainServiceEvent.StateReloading
                AppConfig.MSG_PROVIDER_MESSAGE_CHANGED -> MainServiceEvent.ProviderMessageChanged
                AppConfig.MSG_APP_UPDATE_FOUND -> {
                    // Whoever found it posts a notification only when no screen answers.
                    if (isVisible && isOrderedBroadcast) resultCode = Activity.RESULT_OK
                    MainServiceEvent.AppUpdateFound
                }
                AppConfig.MSG_STATE_RELOADED -> MainServiceEvent.StateReloaded
                AppConfig.MSG_STATE_LOST -> MainServiceEvent.StateLost(
                    LostReason.fromCode(safeIntent.getStringExtra("content"))
                )

                AppConfig.MSG_STATE_STOP_SUCCESS -> MainServiceEvent.StateStopSuccess
                AppConfig.MSG_MEASURE_DELAY_RESULT -> safeIntent
                    .serializable<ConnectionTestResult>("content")
                    ?.let { MainServiceEvent.MeasureDelayResult(it, requestId) }
                AppConfig.MSG_MEASURE_DELAY_CANCEL -> MainServiceEvent.MeasureDelayCancelled(requestId)

                AppConfig.MSG_MEASURE_CONFIG_SUCCESS -> safeIntent
                    .serializable<RealPingResult>("content")
                    ?.let { MainServiceEvent.MeasureConfigSuccess(it, requestId) }
                AppConfig.MSG_MEASURE_CONFIG_NOTIFY -> MainServiceEvent.MeasureConfigNotify(
                    safeIntent.getStringExtra("content").orEmpty(), requestId
                )

                AppConfig.MSG_MEASURE_CONFIG_FINISH -> MainServiceEvent.MeasureConfigFinish(
                    requestId
                )
                AppConfig.MSG_MEASURE_CONFIG_CANCEL -> MainServiceEvent.MeasureConfigCancelled(requestId)

                else -> null
            }
            event?.let { mainServiceEventChannel.trySend(it) }
        }
    }

    init {
        ContextCompat.registerReceiver(
            app,
            serviceReceiver,
            IntentFilter(AppConfig.BROADCAST_ACTION_ACTIVITY),
            Utils.receiverFlags()
        )
        MessageHelper.sendMsg2Service(app, AppConfig.MSG_REGISTER_CLIENT, "")
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching {
            MessageHelper.sendMsg2Service(app, AppConfig.MSG_UNREGISTER_CLIENT, "")
        }.onFailure {
            LogUtil.e(AppConfig.TAG, "Failed to unregister service client", it)
        }
        runCatching {
            app.unregisterReceiver(serviceReceiver)
        }.onFailure {
            LogUtil.e(AppConfig.TAG, "Failed to unregister main service receiver", it)
        }
        mainServiceEventChannel.close()
    }

    override fun getSelectedSubscriptionId(): String =
        MmkvManager.decodeSettingsString(AppConfig.CACHE_SUBSCRIPTION_ID, "").orEmpty()

    override fun setSelectedSubscriptionId(id: String) {
        MmkvManager.encodeSettings(AppConfig.CACHE_SUBSCRIPTION_ID, id)
    }

    override fun getSelectServer(): String? = MmkvManager.getSelectServer()

    override fun setSelectServer(guid: String) = MmkvManager.setSelectServer(guid)

    override fun rememberServer(groupId: String, guid: String) {
        if (groupId.isEmpty()) return // the pseudo group "All" has no stored item
        val item = MmkvManager.decodeSubscription(groupId) ?: return
        if (item.selectedGuid == guid) return
        MmkvManager.encodeSubscription(groupId, item.copy(selectedGuid = guid))
    }

    override fun getConfirmRemove(): Boolean =
        SettingsManager.confirmsRemoval()

    override fun getString(resId: Int): String = localizedContext.getString(resId)

    override fun getString(resId: Int, vararg formatArgs: Any): String =
        localizedContext.getString(resId, *formatArgs)

    override fun getSubscriptions(): List<SubscriptionCache> =
        MmkvManager.decodeSubscriptions()

    override fun getSubscriptionItem(id: String): SubscriptionItem? =
        MmkvManager.decodeSubscription(id)

    override fun rememberReadAnnounce(groupId: String, hash: Int) {
        val item = MmkvManager.decodeSubscription(groupId) ?: return
        MmkvManager.encodeSubscription(groupId, item.copy(readAnnounceHash = hash))
    }

    override fun getServerGuidList(groupId: String): List<String> =
        if (groupId.isEmpty()) {
            MmkvManager.decodeAllServerList()
        } else {
            MmkvManager.decodeServerList(groupId)
        }

    override fun decodeServerConfig(guid: String): ProfileItem? =
        MmkvManager.decodeServerConfig(guid)

    override fun decodeAffiliationInfo(guid: String): ServerAffiliationInfo? =
        MmkvManager.decodeServerAffiliationInfo(guid)

    override fun encodeServerList(guids: List<String>, groupId: String) =
        MmkvManager.encodeServerList(ArrayList(guids), groupId)

    override fun removeServer(guid: String) = MmkvManager.removeServer(guid)

    override fun removeInvalidServerByGuid(guid: String): Int =
        MmkvManager.removeInvalidServer(guid)

    override fun clearAllTestDelayResults(guids: List<String>) =
        MmkvManager.clearAllTestDelayResults(guids)

    override fun sortByTestResultsForSub(subId: String) {
        ProfileConfigManager.sortByTestResultsForSub(subId)
    }

    override suspend fun importBatchConfig(
        server: String?,
        subscriptionId: String,
        updateUI: Boolean
    ): Pair<Int, Int> = ProfileConfigManager.importBatchConfig(server, subscriptionId, updateUI)

    override fun importSubscriptionUrl(url: String): SubscriptionImportResult =
        ProfileConfigManager.importSubscriptionUrl(url)

    override fun isValidSubUrl(url: String): Boolean = Utils.isValidSubUrl(url)

    override fun previewSubscriptionTitle(url: String): String? = ProfileConfigManager.previewSubscriptionTitle(url)

    override fun groupSettings(groupId: String): HomeGroupSettings {
        val rules = GroupSettings.rules(groupId)
        val apps = GroupSettings.apps(groupId)
        return HomeGroupSettings(
            preset = SettingsManager.currentRoutingPreset(app, groupId),
            apps = homeApps(perApp = apps.enabled, bypass = apps.bypass, count = apps.packages.size),
            rulesSource = HomeListSource(rules.url, rules.isProtected),
            appsSource = HomeListSource(apps.url, apps.isProtected),
        )
    }

    override fun isActiveGroup(groupId: String): Boolean = GroupSettings.activeGroupId() == GroupSettings.groupIdOf(groupId)

    override fun applyRoutingPreset(groupId: String, type: RoutingType) =
        SettingsManager.resetRoutingRulesetsFromPresets(app, groupId, type)

    override fun resetRoutingRulesets(groupId: String, json: String): Boolean =
        SettingsManager.resetRoutingRulesets(groupId, json)

    override fun addRoutingRulesets(groupId: String, json: String): Boolean =
        SettingsManager.addRoutingRulesets(groupId, json)

    override fun applyAppsMode(groupId: String, mode: HomeAppsMode) {
        GroupSettings.updateApps(groupId) { stored ->
            val bypass = if (mode == HomeAppsMode.ALL) stored.bypass else mode == HomeAppsMode.BYPASS
            val changed = stored.copy(enabled = mode != HomeAppsMode.ALL, bypass = bypass)
            // Only a real choice protects the list from updates, not a tap on the mode it already has.
            if (changed == stored) null else changed.copy(isProtected = true)
        }
    }

    override fun applyBypassApps(groupId: String, packages: Set<String>): Boolean =
        GroupSettings.updateApps(groupId) {
            it.copy(enabled = true, bypass = true, packages = packages, isProtected = true)
        }

    override fun saveListAddress(groupId: String, list: HomeList, url: String): HomeListResult {
        val stored = when (list) {
            HomeList.RULES -> GroupLists.setRulesUrl(groupId, url)
            HomeList.APPS -> GroupLists.setAppsUrl(groupId, url)
        }
        if (!stored) return HomeListResult.BAD_ADDRESS
        scheduleManualLists(groupId)
        return if (url.isBlank()) HomeListResult.CLEARED else HomeListResult.SAVED
    }

    override fun updateList(groupId: String, list: HomeList): HomeListResult {
        scheduleManualLists(groupId)
        val update = when (list) {
            HomeList.RULES -> GroupLists.refreshRules(groupId, byUser = true)
            HomeList.APPS -> GroupLists.refreshApps(groupId, byUser = true)
        }
        return when (update) {
            ListUpdate.APPLIED -> HomeListResult.APPLIED
            ListUpdate.UNCHANGED -> HomeListResult.UNCHANGED
            ListUpdate.UNAVAILABLE -> HomeListResult.UNAVAILABLE
            ListUpdate.REJECTED -> HomeListResult.REJECTED
        }
    }

    override fun protectList(groupId: String, list: HomeList, isProtected: Boolean) {
        when (list) {
            HomeList.RULES -> GroupSettings.updateRules(groupId) { it.copy(isProtected = isProtected) }
            HomeList.APPS -> GroupSettings.updateApps(groupId) { it.copy(isProtected = isProtected) }
        }
        scheduleManualLists(groupId)
    }

    private fun scheduleManualLists(groupId: String) {
        if (isManualGroup(groupId)) SubscriptionUpdater.scheduleManualLists(app, manualRefresh = true)
    }

    override fun downloadRoutingRuleset(url: String): String? {
        val content = HttpUtil.getUrlContent(UrlContentRequest(url = url, timeout = 15000)) ?: return null
        val parsed = JsonUtil.fromJsonSafe(content, Array<RulesetItem>::class.java)
        return if (parsed.isNullOrEmpty()) null else content
    }

    override fun downloadTextContent(url: String): String? =
        // The only caller applies an app-bypass list: it must not arrive over plain HTTP.
        HttpUtil.getUrlContent(UrlContentRequest(url = url, timeout = 15000), httpsOnly = true)

    override fun updateConfigViaSubAll(): SubscriptionUpdateResult =
        ProfileConfigManager.updateConfigViaSubAll()

    override fun updateConfigViaSub(subscriptionCache: SubscriptionCache): SubscriptionUpdateResult =
        ProfileConfigManager.updateConfigViaSub(subscriptionCache)

    override fun shareNonCustomConfigsToClipboard(guids: List<String>): Int =
        ProfileConfigManager.shareNonCustomConfigsToClipboard(app, guids)

    override fun share2QRCode(guid: String): android.graphics.Bitmap? =
        ProfileConfigManager.share2QRCode(guid)

    override fun share2Clipboard(guid: String): Boolean =
        ProfileConfigManager.share2Clipboard(app, guid) == 0

    override fun restartService(onResult: (handled: Boolean) -> Unit) =
        MessageHelper.sendMsg2ServiceForResult(app, AppConfig.MSG_STATE_RESTART, "", onResult)

    override fun startService(attemptId: String): StartFailure? = LauncherManager.requestStart(app, attemptId)

    override fun stopService() = LauncherManager.stopService(app)

    override fun switchUndoMillis(): Long {
        val usual = HomeSwitchModel.SWITCH_UNDO_MS
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return usual
        val manager = app.getSystemService(AccessibilityManager::class.java) ?: return usual
        val flags = AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS
        return manager.getRecommendedTimeoutMillis(usual.toInt(), flags).toLong().coerceAtLeast(usual)
    }

    override fun sendMsg2Service(msgId: Int, content: String) =
        MessageHelper.sendMsg2Service(app, msgId, content)

    override fun sendMsg2TestService(msg: TestServiceMessage, requestId: String?) =
        MessageHelper.sendMsg2TestService(app, msg, requestId)

    override fun cancelAllPing() {
        sendMsg2TestService(
            TestServiceMessage(key = AppConfig.MSG_MEASURE_CONFIG_CANCEL)
        )
    }

    override fun testCurrentServerRealPing(requestId: String) {
        MessageHelper.sendMsg2ServiceForResult(app, AppConfig.MSG_MEASURE_DELAY, requestId) { handled ->
            if (!handled) mainServiceEventChannel.trySend(MainServiceEvent.MeasureDelayCancelled(requestId))
        }
    }

    override fun syncSubscriptions() {
        SubscriptionUpdater.sync(app)
    }

    override fun removeOldCopies() = SentCopies.removeOld(app.cacheDir)

    override fun scheduleAppUpdateCheck() = AppUpdateReminder.schedule(app)

    override suspend fun checkAppUpdate() = AppUpdateReminder.checkAsked(app)

    override fun setVisible(visible: Boolean) {
        isVisible = visible
    }

    override fun pendingAppUpdate(): AppUpdateOffer? = AppUpdateReminder.pendingOffer(app)

    override fun dismissAppUpdate(version: String) = AppUpdateReminder.dismiss(app, version)

    override fun initAssets() {
        SettingsManager.initAssets(app, app.assets)
    }
}
