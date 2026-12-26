package pro.depworks.frostmost.ui.main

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
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.AppUpdateReminder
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

    override fun removeAllServer(): Int = MmkvManager.removeAllServer()

    override fun removeInvalidServerByGuid(guid: String): Int =
        MmkvManager.removeInvalidServer(guid)

    override fun removeInvalidServersInGroup(groupId: String): Int =
        if (groupId.isEmpty()) {
            MmkvManager.removeInvalidServer("")
        } else {
            getServerGuidList(groupId).sumOf(::removeInvalidServerByGuid)
        }

    override fun clearAllTestDelayResults(guids: List<String>) =
        MmkvManager.clearAllTestDelayResults(guids)

    override fun sortByTestResultsForSub(subId: String) {
        ProfileConfigManager.sortByTestResultsForSub(subId)
    }

    override fun getSubsList(): List<String> = MmkvManager.decodeSubsList()

    override suspend fun importBatchConfig(
        server: String?,
        subscriptionId: String,
        updateUI: Boolean
    ): Pair<Int, Int> = ProfileConfigManager.importBatchConfig(server, subscriptionId, updateUI)

    override fun importSubscriptionUrl(url: String): SubscriptionImportResult =
        ProfileConfigManager.importSubscriptionUrl(url)

    override fun isValidSubUrl(url: String): Boolean = Utils.isValidSubUrl(url)

    override fun previewSubscriptionTitle(url: String): String? = ProfileConfigManager.previewSubscriptionTitle(url)

    override fun applyRoutingPreset(type: RoutingType) = SettingsManager.resetRoutingRulesetsFromPresets(app, type)

    override fun resetRoutingRulesets(json: String): Boolean = SettingsManager.resetRoutingRulesets(json)

    override fun addRoutingRulesets(json: String): Boolean = SettingsManager.addRoutingRulesets(json)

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

    override fun currentRoutingPreset(): RoutingType? = SettingsManager.currentRoutingPreset(app)

    override fun syncSubscriptions() {
        SubscriptionUpdater.sync(app)
    }

    override fun scheduleAppUpdateCheck() = AppUpdateReminder.schedule(app)

    override fun pendingAppUpdate(): AppUpdateOffer? = AppUpdateReminder.pendingOffer(app)

    override fun dismissAppUpdate(version: String) = AppUpdateReminder.dismiss(app, version)

    override fun initAssets() {
        SettingsManager.initAssets(app, app.assets)
    }
}
