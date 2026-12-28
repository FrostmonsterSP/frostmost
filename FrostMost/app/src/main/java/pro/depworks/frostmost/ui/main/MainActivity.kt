package pro.depworks.frostmost.ui.main

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.lifecycle.lifecycleScope
import pro.depworks.frostmost.ui.base.EXTRA_SUBSCRIPTION_ID
import pro.depworks.frostmost.FrostMostApplication
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.LauncherManager
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.enums.PermissionType
import pro.depworks.frostmost.extension.toast
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.ProfileConfigManager
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsChangeManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.SubscriptionInfoParser
import pro.depworks.frostmost.ui.AboutActivity
import pro.depworks.frostmost.ui.backup.BackupActivity
import pro.depworks.frostmost.ui.base.HelperBaseComponentActivity
import pro.depworks.frostmost.ui.checkupdate.CheckUpdateActivity
import pro.depworks.frostmost.ui.logcat.LogcatActivity
import pro.depworks.frostmost.ui.base.EXTRA_GROUP_ID
import pro.depworks.frostmost.ui.perappproxy.PerAppProxyActivity
import pro.depworks.frostmost.ui.routing.RoutingEditActivity
import pro.depworks.frostmost.ui.routing.RoutingSettingActivity
import pro.depworks.frostmost.ui.server.ProfileEditorResult
import pro.depworks.frostmost.ui.server.ServerCustomConfigActivity
import pro.depworks.frostmost.ui.server.ServerGroupActivity
import pro.depworks.frostmost.ui.server.ServerHttpActivity
import pro.depworks.frostmost.ui.server.ServerHysteria2Activity
import pro.depworks.frostmost.ui.server.ServerProxyChainActivity
import pro.depworks.frostmost.ui.server.ServerShadowsocksActivity
import pro.depworks.frostmost.ui.server.ServerSocksActivity
import pro.depworks.frostmost.ui.server.ServerTrojanActivity
import pro.depworks.frostmost.ui.server.ServerVlessActivity
import pro.depworks.frostmost.ui.server.ServerVmessActivity
import pro.depworks.frostmost.ui.server.ServerWireguardActivity
import pro.depworks.frostmost.ui.settings.SettingsActivity
import pro.depworks.frostmost.ui.subscription.SubEditActivity
import pro.depworks.frostmost.ui.subscription.SubSettingActivity
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

class MainActivity : HelperBaseComponentActivity() {

    companion object {
        /** Address from a deep link or "share" for the home screen to import; "" when the link was not acceptable. */
        const val EXTRA_IMPORT_LINK = "pro.depworks.frostmost.extra.IMPORT_LINK"

        /** http(s) URL a `routing` deep link downloads its ruleset from (see [MainAction.OpenRoutingLink]). */
        const val EXTRA_IMPORT_ROUTING_LINK = "pro.depworks.frostmost.extra.IMPORT_ROUTING_LINK"

        /** http(s) URL a `split` deep link downloads its app-bypass list from (see [MainAction.OpenSplitLink]). */
        const val EXTRA_IMPORT_SPLIT_LINK = "pro.depworks.frostmost.extra.IMPORT_SPLIT_LINK"
    }

    /** The page is painted with the subscription accent while connected, so it owns the side insets. */
    override val drawsToSideEdges = true

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.Factory(application, MainRepository(application as FrostMostApplication))
    }

    private val vpnPermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) requestNotificationsThenStart()
            else mainViewModel.onAction(MainAction.VpnPermissionDenied)
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { startV2Ray() }

    private val sectionStores: SectionStores by viewModels()
    private var navigator: FrostNavigator? = null

    private fun sectionClosed(data: Intent?) {
        val action = data?.getStringExtra(ProfileEditorResult.EXTRA_ACTION)
        val savedSelection = action == ProfileEditorResult.ACTION_SAVED &&
            data.getStringExtra(ProfileEditorResult.EXTRA_GUID) == mainViewModel.uiState.value.selectedGuid
        val restart = SettingsChangeManager.consumeRestartService()
        val refresh = SettingsChangeManager.consumeSetupGroupTab()
        mainViewModel.refreshUiSettings()
        // Only "Manual" has servers to edit, so a saved one is seen there.
        if (action == ProfileEditorResult.ACTION_SAVED) {
            mainViewModel.onAction(MainAction.SelectGroup(AppConfig.DEFAULT_SUBSCRIPTION_ID))
        }
        if (refresh || action != null) mainViewModel.onAction(MainAction.RefreshGroups)
        if (restart || savedSelection || data?.getBooleanExtra(ProfileEditorResult.EXTRA_RESTART_SERVICE, false) == true) {
            LauncherManager.restartService(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mainViewModel.onAction(MainAction.Initialize)
        if (savedInstanceState == null) mainViewModel.refreshUiSettings()

        // Only a fresh launch: after recreation the extra was already handled (and cleared).
        if (savedInstanceState == null) handleImportLink(intent)
    }

    override fun onStart() {
        super.onStart()
        mainViewModel.onAction(MainAction.Visible(true))
        mainViewModel.onAction(MainAction.RefreshAppUpdate)
        mainViewModel.onAction(MainAction.RecheckServer)
    }

    override fun onStop() {
        mainViewModel.onAction(MainAction.Visible(false))
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra(EXTRA_IMPORT_LINK) || intent.hasExtra(EXTRA_IMPORT_ROUTING_LINK) ||
            intent.hasExtra(EXTRA_IMPORT_SPLIT_LINK)
        ) navigator?.home()
        setIntent(intent)
        handleImportLink(intent)
    }

    /**
     * Hands a link from [pro.depworks.frostmost.ui.UrlSchemeActivity] to the view model, then removes the extra so
     * recreation or a later onNewIntent does not import it again. A blank value means an invalid link.
     */
    private fun handleImportLink(source: Intent) {
        if (source.hasExtra(EXTRA_IMPORT_ROUTING_LINK)) {
            val routing = source.getStringExtra(EXTRA_IMPORT_ROUTING_LINK).orEmpty()
            source.removeExtra(EXTRA_IMPORT_ROUTING_LINK)
            if (routing.isNotEmpty()) mainViewModel.onAction(MainAction.OpenRoutingLink(routing))
            return
        }
        if (source.hasExtra(EXTRA_IMPORT_SPLIT_LINK)) {
            val split = source.getStringExtra(EXTRA_IMPORT_SPLIT_LINK).orEmpty()
            source.removeExtra(EXTRA_IMPORT_SPLIT_LINK)
            if (split.isNotEmpty()) mainViewModel.onAction(MainAction.OpenSplitLink(split))
            return
        }
        if (!source.hasExtra(EXTRA_IMPORT_LINK)) return
        val link = source.getStringExtra(EXTRA_IMPORT_LINK).orEmpty()
        source.removeExtra(EXTRA_IMPORT_LINK)
        mainViewModel.onAction(MainAction.OpenLink(link))
    }

    @Composable
    override fun ScreenContent() {
        BackHandler { moveTaskToBack(false) }
        val host = rememberNavigator(sectionStores, ::sectionClosed)
        androidx.compose.runtime.SideEffect { navigator = host }
        HomeScreen(
            navigator = host,
            mainViewModel = mainViewModel,
            onAction = { action ->
                when (action) {
                    MainAction.ToggleService -> handleFabAction()
                    MainAction.TestCurrentServer -> handleLayoutTestClick()
                    MainAction.ImportQRcode -> importQRcode()
                    MainAction.ImportClipboard -> importClipboard()
                    MainAction.ImportConfigLocal -> importConfigLocal()
                    is MainAction.ImportManually -> importManually(action.type)
                    MainAction.RestartService -> LauncherManager.restartServiceIfRunning(this) {
                        toast(R.string.home_restart_off)
                    }
                    MainAction.LocateSelectedServer -> mainViewModel.triggerLocateSelectedServer()
                    is MainAction.EditServer -> editServer(action.guid, action.profile)
                    is MainAction.ShareClipboard -> shareToClipboard(action.guid)
                    is MainAction.ShareFullContent -> shareFullContentAsync(action.guid)
                    is MainAction.OpenSubscriptionLink -> openSubscriptionLink(action.url)
                    MainAction.RequestVpnPermission -> requestVpnPermission()
                    is MainAction.CopyIssueReport -> copyIssueReport(action.issue)
                    MainAction.StartAppUpdate -> {
                        mainViewModel.onAction(action)
                        // Over an open screen, not instead of it: a form there may hold unsaved text.
                        navigator?.let { it.open(CheckUpdateActivity.installIntent(this), MainDestination.CheckUpdate.takeIf { _ -> it.isHome }) }
                    }
                    else -> mainViewModel.onAction(action)
                }
            },
            onNavigate = { route -> navigateTo(route) },
            onEditSubscription = { id -> editSubscription(id) },
            onOpenForGroup = { route, groupId -> navigateTo(route, groupId) },
            onAddRoutingRule = { groupId -> addRoutingRule(groupId) },
        )
    }

    /** "Configure" uses the existing subscription editor in this first version. */
    private fun editSubscription(subId: String) {
        navigator?.open(Intent(this, SubEditActivity::class.java).putExtra(EXTRA_SUBSCRIPTION_ID, subId), MainDestination.Subscriptions)
    }

    /** The rule editor over the list of rules, so the saved rule is seen among the others. */
    private fun addRoutingRule(groupId: String) {
        navigateTo(MainDestination.Routing, groupId)
        navigator?.open(Intent(this, RoutingEditActivity::class.java).putExtra(EXTRA_GROUP_ID, groupId))
    }

    private fun shareToClipboard(guid: String): Boolean =
        ProfileConfigManager.share2Clipboard(this, guid) == 0

    private fun shareFullContentAsync(guid: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val result = ProfileConfigManager.shareFullContent2Clipboard(this@MainActivity, guid)
            withContext(Dispatchers.Main) {
                if (result == 0) toastSuccess(R.string.toast_success)
                else toastError(R.string.toast_failure)
            }
        }
    }

    private fun openSubscriptionLink(url: String) {
        // Links come from a remote panel, so only http(s) and tg:// are ever handed to ACTION_VIEW.
        val safeUrl = SubscriptionInfoParser.sanitizeLink(url) ?: return
        Utils.openUri(this, safeUrl)
    }

    private fun navigateTo(destination: MainDestination, groupId: String? = null) {
        val intent = when (destination) {
            MainDestination.Subscriptions -> Intent(this, SubSettingActivity::class.java)
            MainDestination.PerAppProxy -> Intent(this, PerAppProxyActivity::class.java)
            MainDestination.Routing -> Intent(this, RoutingSettingActivity::class.java)
            MainDestination.Settings -> Intent(this, SettingsActivity::class.java)
            MainDestination.Appearance ->
                Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_APPEARANCE_ONLY, true)
            MainDestination.Logcat -> Intent(this, LogcatActivity::class.java)
            MainDestination.CheckUpdate -> Intent(this, CheckUpdateActivity::class.java)
            MainDestination.BackupRestore -> Intent(this, BackupActivity::class.java)
            MainDestination.About -> Intent(this, AboutActivity::class.java)
        }
        if (groupId != null) intent.putExtra(EXTRA_GROUP_ID, groupId)
        navigator?.open(intent, destination)
    }

    private fun handleFabAction() {
        val state = mainViewModel.uiState.value
        if (state.isRunning || state.isConnecting) mainViewModel.stopConnecting() else requestServiceStart()
    }

    private fun requestServiceStart() {
        if (state().selectedGuid.isNullOrEmpty()) {
            mainViewModel.reportNoServer()
            return
        }
        // Android's own question does not say what the VPN is for, so the app does it first.
        if (SettingsManager.isVpnMode() && VpnService.prepare(this) != null) {
            mainViewModel.onAction(MainAction.ExplainVpnPermission)
        } else {
            requestNotificationsThenStart()
        }
    }

    private fun state(): MainUiState = mainViewModel.uiState.value

    private fun requestVpnPermission() {
        mainViewModel.onAction(MainAction.DismissVpnExplanation)
        val intent = VpnService.prepare(this)
        if (intent == null) requestNotificationsThenStart() else vpnPermission.launch(intent)
    }

    /**
     * The notification of the running VPN is the first one that matters, so this is where the app asks.
     * It asks once and starts whatever the answer: Android runs the service without the permission too.
     */
    private fun requestNotificationsThenStart() {
        val ask = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !MmkvManager.decodeSettingsBool(AppConfig.PREF_NOTIFICATIONS_ASKED)
        if (!ask) {
            startV2Ray()
            return
        }
        MmkvManager.encodeSettings(AppConfig.PREF_NOTIFICATIONS_ASKED, true)
        notificationPermission.launch(PermissionType.POST_NOTIFICATIONS.getPermission())
    }

    /** Reads nothing that could identify the subscription, so the text can go to any support chat. */
    private fun copyIssueReport(issue: ConnectionIssue) {
        val mode = MmkvManager.decodeSettingsString(AppConfig.PREF_MODE) ?: AppConfig.VPN
        Utils.setClipboard(this, issueReport(issue, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, Build.VERSION.SDK_INT, mode, Instant.now()))
        toastSuccess(R.string.toast_success)
    }

    private fun handleLayoutTestClick() {
        if (mainViewModel.uiState.value.isRunning) {
            mainViewModel.testCurrentServerRealPing()
        }
    }

    private fun startV2Ray() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN
        ) {
            checkAndRequestPermission(PermissionType.ACCESS_LOCAL_NETWORK) {}
        }
        mainViewModel.startConnecting()
    }

    private fun importManually(createConfigType: Int) {
        val intent = when (createConfigType) {
            EConfigType.POLICYGROUP.value -> Intent(this, ServerGroupActivity::class.java)
            EConfigType.PROXYCHAIN.value -> Intent(this, ServerProxyChainActivity::class.java)
            EConfigType.VMESS.value -> Intent(this, ServerVmessActivity::class.java)
            EConfigType.VLESS.value -> Intent(this, ServerVlessActivity::class.java)
            EConfigType.SHADOWSOCKS.value -> Intent(this, ServerShadowsocksActivity::class.java)
            EConfigType.SOCKS.value -> Intent(this, ServerSocksActivity::class.java)
            EConfigType.HTTP.value -> Intent(this, ServerHttpActivity::class.java)
            EConfigType.TROJAN.value -> Intent(this, ServerTrojanActivity::class.java)
            EConfigType.WIREGUARD.value -> Intent(this, ServerWireguardActivity::class.java)
            EConfigType.HYSTERIA2.value -> Intent(this, ServerHysteria2Activity::class.java)
            else -> Intent(this, ServerHttpActivity::class.java).apply {
                putExtra("createConfigType", createConfigType)
            }
        }.apply {
            // What the user adds never goes into a subscription, whichever card is open.
            putExtra("subscriptionId", AppConfig.DEFAULT_SUBSCRIPTION_ID)
            putExtra(ServerGroupActivity.EXTRA_MEMBERS_OF, mainViewModel.uiState.value.selectedGroupId)
        }
        navigator?.open(intent, MainDestination.Subscriptions)
    }

    private fun importQRcode() {
        launchQRCodeScanner { scanResult ->
            if (scanResult != null) {
                mainViewModel.onAction(MainAction.PrefillImport(scanResult))
            }
        }
    }

    private fun importClipboard() {
        try {
            val text = Utils.getClipboard(this)
            mainViewModel.onAction(MainAction.PrefillImport(text))
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to import config from clipboard", e)
        }
    }

    private fun importConfigLocal() {
        launchFileChooser { uri ->
            if (uri == null) return@launchFileChooser
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (text != null) withContext(Dispatchers.Main) { mainViewModel.onAction(MainAction.PrefillImport(text)) }
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Failed to read content from URI", e)
                }
            }
        }
    }

    private fun editServer(guid: String, profile: ProfileItem) {
        val activityClass = when (profile.configType) {
            EConfigType.CUSTOM -> ServerCustomConfigActivity::class.java
            EConfigType.POLICYGROUP -> ServerGroupActivity::class.java
            EConfigType.PROXYCHAIN -> ServerProxyChainActivity::class.java
            EConfigType.VMESS -> ServerVmessActivity::class.java
            EConfigType.VLESS -> ServerVlessActivity::class.java
            EConfigType.SHADOWSOCKS -> ServerShadowsocksActivity::class.java
            EConfigType.SOCKS -> ServerSocksActivity::class.java
            EConfigType.HTTP -> ServerHttpActivity::class.java
            EConfigType.TROJAN -> ServerTrojanActivity::class.java
            EConfigType.WIREGUARD -> ServerWireguardActivity::class.java
            EConfigType.HYSTERIA2 -> ServerHysteria2Activity::class.java
            else -> ServerHttpActivity::class.java
        }
        val intent = Intent(this, activityClass).apply {
            putExtra("guid", guid)
            putExtra("isRunning", mainViewModel.uiState.value.isRunning)
            putExtra("createConfigType", profile.configType.value)
        }
        navigator?.open(intent, MainDestination.Subscriptions)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_B) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
