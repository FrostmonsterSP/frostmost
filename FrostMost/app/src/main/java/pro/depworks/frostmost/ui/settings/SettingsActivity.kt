package pro.depworks.frostmost.ui.settings

import pro.depworks.frostmost.ui.main.scene.resolveScene
import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.ui.compose.FrostChoiceModal
import pro.depworks.frostmost.ui.compose.FrostConfirmModal
import pro.depworks.frostmost.ui.compose.FrostQrModal
import pro.depworks.frostmost.ui.compose.FrostListGroup
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSearchField
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.PreferenceGroupHeader
import pro.depworks.frostmost.ui.main.accentColor
import pro.depworks.frostmost.ui.main.scene.HomeSceneKind
import pro.depworks.frostmost.ui.main.scene.HomeScenePreview
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.VPN
import pro.depworks.frostmost.R
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.MmkvManager.rememberMmkvBool
import pro.depworks.frostmost.handler.MmkvManager.rememberMmkvString
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.root.RootManager
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.CollapsiblePreferenceGroupHeader
import pro.depworks.frostmost.ui.compose.FrostScreenPadding
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.HomeMotionEnterSpec
import pro.depworks.frostmost.ui.compose.SettingsMenuItem
import pro.depworks.frostmost.ui.compose.ThemeManager
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.launch

class SettingsActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::SettingsSection)

    companion object {
        /** Opens only the section "Appearance", which has a button of its own in the menu and the rail. */
        internal const val EXTRA_APPEARANCE_ONLY = "appearanceOnly"
    }
}

internal class SettingsSection(environment: SectionEnvironment) : SectionController(environment) {
    private val viewModel: SettingsViewModel by sectionViewModel()

    override fun initialize() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.refreshSystemVpnSettingsAvailability()
                viewModel.refreshLanAddress()
            }
        }
    }

    private fun resetSettings() = viewModel.resetSettings {
        ThemeManager.refresh()
        toastSuccess(R.string.settings_reset_done)
        // Last: another language recreates the activity.
        AppLocaleManager.setApplicationLanguage("auto")
    }

    private fun copyProxyAddress(address: String) {
        Utils.setClipboard(this, address)
        toastSuccess(R.string.toast_proxy_address_copied)
    }

    private fun openSystemVpnSettings() {
        try {
            startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
        } catch (error: ActivityNotFoundException) {
            reportSystemVpnSettingsFailure(error)
        } catch (error: SecurityException) {
            reportSystemVpnSettingsFailure(error)
        }
    }

    private fun reportSystemVpnSettingsFailure(error: RuntimeException) {
        LogUtil.e(AppConfig.TAG, "Cannot open system VPN settings", error)
        toastError(R.string.toast_system_vpn_settings_unavailable)
    }

    @Composable
    override fun ScreenContent() {
        val resets by viewModel.resets.collectAsStateWithLifecycle()
        key(resets) {
            SettingsScreen(
                viewModel = viewModel,
                onBackClick = { finish() },
                onModeHelpClicked = { Utils.openUri(this, AppConfig.APP_WIKI_MODE) },
                onSystemVpnSettingsClicked = ::openSystemVpnSettings,
                onCopyProxyAddress = ::copyProxyAddress,
                onReset = ::resetSettings,
                appearanceOnly = intent.getBooleanExtra(SettingsActivity.EXTRA_APPEARANCE_ONLY, false),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onModeHelpClicked: () -> Unit,
    onSystemVpnSettingsClicked: () -> Unit,
    onCopyProxyAddress: (String) -> Unit,
    onReset: () -> Unit,
    appearanceOnly: Boolean = false,
) {
    val scrollState = rememberScrollState()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val systemVpnSettingsAvailable by viewModel.systemVpnSettingsAvailable.collectAsStateWithLifecycle()
    val storedScene by ThemeManager.homeScene.collectAsStateWithLifecycle()
    val homeScene = resolveScene(storedScene)
    var search by rememberSaveable { mutableStateOf("") }
    var expertExpanded by rememberSaveable { mutableStateOf(false) }
    val lanAddress by viewModel.lanAddress.collectAsStateWithLifecycle()
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var confirmNewCredentials by rememberSaveable { mutableStateOf(false) }
    var confirmProxyQr by rememberSaveable { mutableStateOf(false) }
    val proxyQrCode by viewModel.proxyQrCode.collectAsStateWithLifecycle()

    var localDns by rememberMmkvBool(AppConfig.PREF_LOCAL_DNS_ENABLED, SettingsManager.localDnsDefault())
    var fakeDns by rememberMmkvBool(AppConfig.PREF_FAKE_DNS_ENABLED, false)
    var appendHttpProxy by rememberMmkvBool(AppConfig.PREF_APPEND_HTTP_PROXY, false)
    var vpnDns by rememberMmkvString(AppConfig.PREF_VPN_DNS, "")
    var vpnBypassLan by rememberMmkvString(AppConfig.PREF_VPN_BYPASS_LAN, AppConfig.DEFAULT_VPN_BYPASS_LAN)
    var vpnInterfaceAddress by rememberMmkvString(AppConfig.PREF_VPN_INTERFACE_ADDRESS_CONFIG_INDEX, "0")
    var vpnMtu by rememberMmkvString(AppConfig.PREF_VPN_MTU, "")

    var mux by rememberMmkvBool(AppConfig.PREF_MUX_ENABLED, false)
    var muxConcurrency by rememberMmkvString(AppConfig.PREF_MUX_CONCURRENCY, "8")
    var muxXudpConcurrency by rememberMmkvString(AppConfig.PREF_MUX_XUDP_CONCURRENCY, AppConfig.DEFAULT_MUX_XUDP_CONCURRENCY)
    var muxXudpQuic by rememberMmkvString(AppConfig.PREF_MUX_XUDP_QUIC, "reject")

    var fragment by rememberMmkvBool(AppConfig.PREF_FRAGMENT_ENABLED, false)
    var fragmentPackets by rememberMmkvString(AppConfig.PREF_FRAGMENT_PACKETS, "tlshello")
    var fragmentLength by rememberMmkvString(AppConfig.PREF_FRAGMENT_LENGTH, "50-100")
    var fragmentInterval by rememberMmkvString(AppConfig.PREF_FRAGMENT_INTERVAL, "10-20")
    var fragmentMaxSplit by rememberMmkvString(AppConfig.PREF_FRAGMENT_MAXSPLIT, "10")
    var observatoryLeastPingInterval by rememberMmkvString(AppConfig.PREF_OBSERVATORY_LEAST_PING_INTERVAL, AppConfig.OBSERVATORY_LEAST_PING_INTERVAL)
    var observatoryLeastLoadInterval by rememberMmkvString(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_INTERVAL, AppConfig.OBSERVATORY_LEAST_LOAD_INTERVAL)
    var observatoryLeastLoadMethod by rememberMmkvString(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_METHOD, AppConfig.OBSERVATORY_LEAST_LOAD_METHOD)
    var observatoryLeastLoadSampling by rememberMmkvString(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_SAMPLING, AppConfig.OBSERVATORY_LEAST_LOAD_SAMPLING)
    var observatoryLeastLoadTimeout by rememberMmkvString(AppConfig.PREF_OBSERVATORY_LEAST_LOAD_TIMEOUT, AppConfig.OBSERVATORY_LEAST_LOAD_TIMEOUT)

    var mode by rememberMmkvString(AppConfig.PREF_MODE, VPN)
    var enableRootMode by rememberMmkvBool(AppConfig.PREF_ROOT_MODE_ENABLE, false)
    var lanSharing by rememberMmkvBool(AppConfig.PREF_ROOT_LAN_SHARING, false)

    var hevTunLogLevel by rememberMmkvString(AppConfig.PREF_HEV_TUNNEL_LOGLEVEL, AppConfig.DEFAULT_HEV_TUNNEL_LOGLEVEL)
    var hevTunRwTimeout by rememberMmkvString(AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT, "")
    var useHevTun by rememberMmkvBool(AppConfig.PREF_USE_HEV_TUNNEL, true)

    var enableLocalProxy by rememberMmkvBool(AppConfig.PREF_ENABLE_LOCAL_PROXY, true)
    var socksPort by rememberMmkvString(AppConfig.PREF_SOCKS_PORT, "")
    var dynamicSocksPort by rememberMmkvBool(AppConfig.PREF_DYNAMIC_SOCKS_PORT, false)
    var socksUsername by rememberMmkvString(AppConfig.PREF_SOCKS_USERNAME, "")
    var socksPassword by rememberMmkvString(AppConfig.PREF_SOCKS_PASSWORD, "")
    var socksEnableUdp by rememberMmkvBool(AppConfig.PREF_SOCKS_ENABLE_UDP, AppConfig.DEFAULT_SOCKS_ENABLE_UDP)
    var proxySharing by rememberMmkvBool(AppConfig.PREF_PROXY_SHARING, false)

    var speedEnabled by rememberMmkvBool(AppConfig.PREF_SPEED_ENABLED, false)
    var trafficAlerts by rememberMmkvBool(AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, false)
    var expiryAlerts by rememberMmkvBool(AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION, false)
    var confirmRemove by rememberMmkvBool(AppConfig.PREF_CONFIRM_REMOVE, true)
    var language by remember {
        mutableStateOf(
            MmkvManager.decodeSettingsString(AppConfig.PREF_LANGUAGE, "auto") ?: "auto"
        )
    }
    var uiModeNight by rememberMmkvString(AppConfig.PREF_UI_MODE_NIGHT, "0")
    var dynamicColor by rememberMmkvBool(AppConfig.PREF_DYNAMIC_COLOR, true)

    var ipv6Enabled by rememberMmkvBool(AppConfig.PREF_IPV6_ENABLED, false)
    var preferIpv6 by rememberMmkvBool(AppConfig.PREF_PREFER_IPV6, false)
    var sniffingEnabled by rememberMmkvBool(AppConfig.PREF_SNIFFING_ENABLED, true)
    var routeOnlyEnabled by rememberMmkvBool(AppConfig.PREF_ROUTE_ONLY_ENABLED, false)
    var remoteDns by rememberMmkvString(AppConfig.PREF_REMOTE_DNS, "")
    var domesticDns by rememberMmkvString(AppConfig.PREF_DOMESTIC_DNS, "")
    var dnsHosts by rememberMmkvString(AppConfig.PREF_DNS_HOSTS, "")
    var coreLogLevel by rememberMmkvString(AppConfig.PREF_LOGLEVEL, "warning")
    var outboundResolveMethod by rememberMmkvString(AppConfig.PREF_OUTBOUND_DOMAIN_RESOLVE_METHOD, AppConfig.DEFAULT_OUTBOUND_DOMAIN_RESOLVE_METHOD)

    var isBooted by rememberMmkvBool(AppConfig.PREF_IS_BOOTED, true)
    var delayTestUrl by rememberMmkvString(AppConfig.PREF_DELAY_TEST_URL, "")

    val isVpn = mode == VPN
    val hevTunEnabled = isVpn && useHevTun
    val localProxyForced = hevTunEnabled
    val effectiveLocalProxy = enableLocalProxy || localProxyForced
    val muxXudpConcurrencyInt = muxXudpConcurrency.toIntOrNull() ?: AppConfig.DEFAULT_MUX_XUDP_CONCURRENCY.toInt()

    val dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    LaunchedEffect(dynamicColorSupported) {
        if (!dynamicColorSupported && dynamicColor) {
            dynamicColor = false
            ThemeManager.setDynamicColorEnabled(false)
        }
    }

    val sections = listOf(
        settingsSection(R.string.settings_section_connection) {
            switch(
                title = R.string.title_pref_is_booted,
                summary = R.string.summary_pref_is_booted,
                checked = isBooted,
                onCheckedChange = { isBooted = it },
            )
            if (systemVpnSettingsAvailable) {
                menu(
                    title = R.string.title_system_vpn_settings,
                    subtitle = R.string.summary_system_vpn_settings,
                    onClick = onSystemVpnSettingsClicked,
                )
            }
        },
        settingsSection(R.string.settings_section_notifications) {
            switch(
                title = R.string.title_pref_speed_enabled,
                summary = R.string.summary_pref_speed_enabled,
                checked = speedEnabled,
                onCheckedChange = { speedEnabled = it },
            )
            switch(
                title = R.string.title_pref_subscription_traffic_notification,
                summary = R.string.summary_pref_subscription_traffic_notification,
                checked = trafficAlerts,
                onCheckedChange = { trafficAlerts = it },
            )
            switch(
                title = R.string.title_pref_subscription_expiry_notification,
                summary = R.string.summary_pref_subscription_expiry_notification,
                checked = expiryAlerts,
                onCheckedChange = { expiryAlerts = it },
            )
        },
        settingsSection(R.string.settings_section_view) {
            list(
                title = R.string.title_pref_ui_mode_night,
                entries = R.array.ui_mode_night,
                values = R.array.ui_mode_night_value,
                selectedValue = uiModeNight,
                onSelected = {
                    uiModeNight = it
                    ThemeManager.setThemeMode(it)
                },
            )
            switch(
                title = R.string.title_pref_dynamic_color,
                summary = R.string.summary_pref_dynamic_color,
                checked = dynamicColor,
                enabled = dynamicColorSupported,
                onCheckedChange = {
                    dynamicColor = it
                    ThemeManager.setDynamicColorEnabled(it)
                },
            )
            row(R.string.settings_scene) {
                SceneItem(selected = homeScene, onSelected = viewModel::chooseHomeScene)
            }
            list(
                title = R.string.title_language,
                entries = R.array.language_select,
                values = R.array.language_select_value,
                selectedValue = language,
                onSelected = {
                    language = it
                    AppLocaleManager.setApplicationLanguage(it)
                },
            )
        },
        settingsSection(R.string.settings_section_other) {
            switch(
                title = R.string.title_pref_confirm_remove,
                summary = R.string.summary_pref_confirm_remove,
                checked = confirmRemove,
                onCheckedChange = { confirmRemove = it },
            )
            menu(
                title = R.string.settings_reset,
                subtitle = R.string.settings_reset_note,
                onClick = { confirmReset = true },
            )
        },
    )
    val expertSections = listOf(
        settingsSection(R.string.title_vpn_settings) {
            switch(
                title = R.string.title_pref_ipv6_enabled,
                summary = R.string.summary_pref_ipv6_enabled,
                checked = ipv6Enabled,
                onCheckedChange = { ipv6Enabled = it },
            )
            switch(
                title = R.string.title_pref_prefer_ipv6,
                summary = R.string.summary_pref_prefer_ipv6,
                checked = preferIpv6,
                onCheckedChange = { preferIpv6 = it },
            )
            switch(
                title = R.string.title_pref_local_dns_enabled,
                summary = R.string.summary_pref_local_dns_enabled,
                checked = localDns,
                enabled = isVpn,
                onCheckedChange = { localDns = it },
            )
            switch(
                title = R.string.title_pref_fake_dns_enabled,
                summary = R.string.summary_pref_fake_dns_enabled,
                checked = fakeDns,
                enabled = isVpn && localDns,
                onCheckedChange = { fakeDns = it },
            )
            edit(
                title = R.string.title_pref_vpn_dns,
                value = vpnDns,
                enabled = isVpn && !localDns,
                onValueChanged = { vpnDns = it },
            )
            switch(
                title = R.string.title_pref_append_http_proxy,
                summary = R.string.summary_pref_append_http_proxy,
                checked = appendHttpProxy,
                enabled = effectiveLocalProxy,
                onCheckedChange = { appendHttpProxy = it },
            )
            list(
                title = R.string.title_pref_vpn_bypass_lan,
                entries = R.array.vpn_bypass_lan,
                values = R.array.vpn_bypass_lan_value,
                selectedValue = vpnBypassLan,
                enabled = isVpn,
                onSelected = { vpnBypassLan = it },
            )
            list(
                title = R.string.title_pref_vpn_interface_address,
                entries = R.array.vpn_interface_address,
                values = R.array.vpn_interface_address_value,
                selectedValue = vpnInterfaceAddress,
                enabled = isVpn,
                onSelected = { vpnInterfaceAddress = it },
            )
            edit(
                title = R.string.title_pref_vpn_mtu,
                value = vpnMtu,
                enabled = isVpn,
                keyboardNumber = true,
                onValueChanged = { vpnMtu = it },
            )
            switch(
                title = R.string.title_pref_use_hev_tunnel,
                summary = R.string.summary_pref_use_hev_tunnel,
                checked = useHevTun,
                enabled = isVpn,
                onCheckedChange = {
                    useHevTun = it
                    if (it && !enableLocalProxy) {
                        enableLocalProxy = true
                    }
                },
            )
            list(
                title = R.string.title_pref_hev_tunnel_loglevel,
                entries = R.array.hev_tunnel_loglevel,
                values = R.array.hev_tunnel_loglevel,
                selectedValue = hevTunLogLevel,
                enabled = hevTunEnabled,
                onSelected = { hevTunLogLevel = it },
            )
            edit(
                title = R.string.title_pref_hev_tunnel_rw_timeout,
                value = hevTunRwTimeout,
                enabled = hevTunEnabled,
                keyboardNumber = true,
                onValueChanged = { hevTunRwTimeout = it },
            )
        },
        settingsSection(R.string.title_core_settings) {
            switch(
                title = R.string.title_pref_sniffing_enabled,
                summary = R.string.summary_pref_sniffing_enabled,
                checked = sniffingEnabled,
                onCheckedChange = { sniffingEnabled = it },
            )
            switch(
                title = R.string.title_pref_route_only_enabled,
                summary = R.string.summary_pref_route_only_enabled,
                checked = routeOnlyEnabled,
                onCheckedChange = { routeOnlyEnabled = it },
            )
            switch(
                title = R.string.title_pref_enable_local_proxy,
                summary = R.string.summary_pref_enable_local_proxy,
                checked = enableLocalProxy,
                enabled = !localProxyForced,
                onCheckedChange = {
                    if (!localProxyForced) {
                        enableLocalProxy = it
                        if (!it && appendHttpProxy) {
                            appendHttpProxy = false
                        }
                    }
                },
            )
            switch(
                title = R.string.title_pref_proxy_sharing_enabled,
                summary = R.string.summary_pref_proxy_sharing_enabled,
                checked = proxySharing,
                enabled = effectiveLocalProxy,
                onCheckedChange = { shared ->
                    if (shared) {
                        viewModel.allowProxySharing {
                            socksUsername = it.username
                            socksPassword = it.password
                            proxySharing = true
                        }
                    } else {
                        proxySharing = false
                    }
                },
            )
            switch(
                title = R.string.title_pref_dynamic_socks_port,
                summary = R.string.summary_pref_dynamic_socks_port,
                checked = dynamicSocksPort,
                enabled = effectiveLocalProxy,
                onCheckedChange = { dynamicSocksPort = it },
            )
            edit(
                title = R.string.title_pref_socks_port,
                value = socksPort,
                enabled = effectiveLocalProxy && !dynamicSocksPort,
                keyboardNumber = true,
                onValueChanged = { socksPort = it },
            )
            // With a dynamic port the address changes with every connection, so there is nothing to copy.
            if (effectiveLocalProxy && !dynamicSocksPort) {
                row(R.string.settings_proxy_address_copy) {
                    val address = localProxyAddress(proxySharing, lanAddress, socksPort)
                    SettingsMenuItem(
                        title = stringResource(R.string.settings_proxy_address_copy),
                        subtitle = address,
                        onClick = { onCopyProxyAddress(address) },
                    )
                }
                // Nobody else can reach a proxy that is closed to the network.
                if (proxySharing) {
                    val note = if (lanAddress != null) R.string.settings_proxy_qr_summary else R.string.settings_proxy_qr_no_network
                    row(R.string.settings_proxy_qr, note) {
                        SettingsMenuItem(
                            title = stringResource(R.string.settings_proxy_qr),
                            subtitle = stringResource(note),
                            enabled = lanAddress != null,
                            onClick = { confirmProxyQr = true },
                        )
                    }
                }
            }
            edit(
                title = R.string.title_pref_socks_username,
                value = socksUsername,
                enabled = effectiveLocalProxy,
                onValueChanged = { value ->
                    viewModel.validateProxyCredential(value, proxySharing)?.let { socksUsername = it }
                },
            )
            edit(
                title = R.string.title_pref_socks_password,
                value = socksPassword,
                enabled = effectiveLocalProxy,
                isPassword = true,
                onValueChanged = { value ->
                    viewModel.validateProxyCredential(value, proxySharing)?.let { socksPassword = it }
                },
            )
            if (effectiveLocalProxy) {
                menu(R.string.settings_proxy_credentials_renew) { confirmNewCredentials = true }
            }
            switch(
                title = R.string.title_pref_socks_enable_udp,
                summary = R.string.summary_pref_socks_enable_udp,
                checked = socksEnableUdp,
                enabled = effectiveLocalProxy,
                onCheckedChange = { socksEnableUdp = it },
            )
            edit(
                title = R.string.title_pref_remote_dns,
                value = remoteDns,
                onValueChanged = { remoteDns = it },
            )
            edit(
                title = R.string.title_pref_domestic_dns,
                value = domesticDns,
                onValueChanged = { domesticDns = it },
            )
            edit(
                title = R.string.title_pref_dns_hosts,
                value = dnsHosts,
                onValueChanged = { dnsHosts = it },
            )
            list(
                title = R.string.title_core_loglevel,
                entries = R.array.core_loglevel,
                values = R.array.core_loglevel,
                selectedValue = coreLogLevel,
                onSelected = { coreLogLevel = it },
            )
            list(
                title = R.string.title_outbound_domain_resolve_method,
                entries = R.array.outbound_domain_resolve_method,
                values = R.array.outbound_domain_resolve_method_value,
                selectedValue = outboundResolveMethod,
                onSelected = { outboundResolveMethod = it },
            )
        },
        settingsSection(R.string.title_mux_settings) {
            switch(
                title = R.string.title_pref_mux_enabled,
                summary = R.string.summary_pref_mux_enabled,
                checked = mux,
                onCheckedChange = { mux = it },
            )
            edit(
                title = R.string.title_pref_mux_concurrency,
                value = muxConcurrency,
                enabled = mux,
                keyboardNumber = true,
                onValueChanged = { muxConcurrency = it },
            )
            edit(
                title = R.string.title_pref_mux_xudp_concurrency,
                value = muxXudpConcurrency,
                enabled = mux,
                keyboardNumber = true,
                onValueChanged = { muxXudpConcurrency = it },
            )
            list(
                title = R.string.title_pref_mux_xudp_quic,
                entries = R.array.mux_xudp_quic_entries,
                values = R.array.mux_xudp_quic_value,
                selectedValue = muxXudpQuic,
                enabled = mux && muxXudpConcurrencyInt >= 0,
                onSelected = { muxXudpQuic = it },
            )
        },
        settingsSection(R.string.title_fragment_settings) {
            switch(
                title = R.string.title_pref_fragment_enabled,
                checked = fragment,
                onCheckedChange = { fragment = it },
            )
            list(
                title = R.string.title_pref_fragment_packets,
                entries = R.array.fragment_packets,
                values = R.array.fragment_packets,
                selectedValue = fragmentPackets,
                enabled = fragment,
                onSelected = { fragmentPackets = it },
            )
            edit(
                title = R.string.title_pref_fragment_length,
                value = fragmentLength,
                enabled = fragment,
                onValueChanged = { fragmentLength = it },
            )
            edit(
                title = R.string.title_pref_fragment_interval,
                value = fragmentInterval,
                enabled = fragment,
                onValueChanged = { fragmentInterval = it },
            )
            edit(
                title = R.string.title_pref_fragment_maxsplit,
                value = fragmentMaxSplit,
                enabled = fragment,
                keyboardNumber = true,
                onValueChanged = { fragmentMaxSplit = it },
            )
        },
        settingsSection(R.string.title_observatory_settings) {
            edit(
                title = R.string.title_pref_observatory_least_ping_interval,
                value = observatoryLeastPingInterval,
                onValueChanged = {
                    viewModel.validateObservatoryDuration(it)?.let { value ->
                        observatoryLeastPingInterval = value
                    }
                },
            )
            edit(
                title = R.string.title_pref_observatory_least_load_interval,
                value = observatoryLeastLoadInterval,
                onValueChanged = {
                    viewModel.validateObservatoryDuration(it)?.let { value ->
                        observatoryLeastLoadInterval = value
                    }
                },
            )
            list(
                title = R.string.title_pref_observatory_least_load_method,
                entries = R.array.observatory_least_load_method,
                values = R.array.observatory_least_load_method,
                selectedValue = observatoryLeastLoadMethod,
                onSelected = { observatoryLeastLoadMethod = it },
            )
            edit(
                title = R.string.title_pref_observatory_least_load_sampling,
                value = observatoryLeastLoadSampling,
                keyboardNumber = true,
                onValueChanged = {
                    viewModel.validateObservatorySampling(it)?.let { value ->
                        observatoryLeastLoadSampling = value
                    }
                },
            )
            edit(
                title = R.string.title_pref_observatory_least_load_timeout,
                value = observatoryLeastLoadTimeout,
                onValueChanged = {
                    viewModel.validateObservatoryDuration(it)?.let { value ->
                        observatoryLeastLoadTimeout = value
                    }
                },
            )
        },
        settingsSection(R.string.settings_section_checks) {
            edit(
                title = R.string.title_pref_delay_test_url,
                value = delayTestUrl,
                onValueChanged = { delayTestUrl = it },
            )
        },
        settingsSection(R.string.title_mode_settings) {
            list(
                title = R.string.title_mode,
                entries = R.array.mode_entries,
                values = R.array.mode_value,
                selectedValue = mode,
                onSelected = { mode = it },
            )
            menu(
                title = R.string.title_mode_help,
                onClick = onModeHelpClicked,
            )
            switch(
                title = R.string.title_root_mode_enabled,
                summary = R.string.summary_root_mode_enabled,
                checked = enableRootMode,
                onCheckedChange = { newValue ->
                    if (newValue && !RootManager.cachedRoot()) {
                        viewModel.checkAndRequestRoot {
                            enableRootMode = true
                        }
                    } else {
                        enableRootMode = newValue
                    }
                },
            )
            switch(
                title = R.string.title_root_lan_sharing,
                summary = R.string.summary_root_lan_sharing,
                checked = lanSharing,
                onCheckedChange = { newValue ->
                    if (newValue && !RootManager.cachedRoot()) {
                        viewModel.checkAndRequestRoot {
                            lanSharing = true
                        }
                    } else {
                        lanSharing = newValue
                    }
                },
            )
        },
    )

    val query = search.trim()
    val resources = LocalResources.current
    val found = if (query.isEmpty()) null else (sections + expertSections).mapNotNull { section ->
        section.matching(query) { resources.getString(it) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppTopBar(
                title = stringResource(if (appearanceOnly) R.string.settings_section_view else R.string.title_settings),
                onBackClick = onBackClick,
                isLoading = isLoading
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScrollbar(scrollState)
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(FrostScreenPadding)
        ) {
            if (appearanceOnly) {
                // The bar already says what these rows are.
                FrostListGroup {
                    sections.first { it.title == R.string.settings_section_view }.rows.forEach { row -> key(row.title) { row.content() } }
                }
                return@Column
            }
            FrostSearchField(
                query = search,
                onQueryChange = { search = it },
                label = stringResource(R.string.settings_search),
                modifier = Modifier.fillMaxWidth(),
            )
            when {
                found == null -> SettingsGrid {
                    sections.forEach { SettingsSection(it) }
                    ExpertSettings(
                        sections = expertSections,
                        expanded = expertExpanded,
                        onExpandedChange = { expertExpanded = it },
                    )
                }

                found.isEmpty() -> Text(
                    stringResource(R.string.settings_search_nothing, query),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = FrostSpacing.xxl)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                else -> SettingsGrid { found.forEach { SettingsSection(it) } }
            }
        }
    }

    if (confirmNewCredentials) {
        FrostConfirmModal(
            title = stringResource(R.string.settings_proxy_credentials_renew),
            message = stringResource(R.string.settings_proxy_credentials_renew_confirm),
            confirmLabel = stringResource(R.string.settings_proxy_credentials_renew_action),
            onConfirm = {
                confirmNewCredentials = false
                viewModel.renewProxyCredentials {
                    socksUsername = it.username
                    socksPassword = it.password
                }
            },
            onDismiss = { confirmNewCredentials = false },
        )
    }

    if (confirmProxyQr) {
        val appName = stringResource(R.string.app_name)
        FrostConfirmModal(
            title = stringResource(R.string.settings_proxy_qr),
            message = stringResource(R.string.settings_proxy_qr_confirm),
            confirmLabel = stringResource(R.string.settings_proxy_qr_action),
            onConfirm = {
                confirmProxyQr = false
                lanAddress?.let { viewModel.showProxyQrCode(it, appName) }
            },
            onDismiss = { confirmProxyQr = false },
        )
    }
    FrostQrModal(bitmap = proxyQrCode, onDismiss = viewModel::dismissProxyQrCode)

    if (confirmReset) {
        FrostConfirmModal(
            title = stringResource(R.string.settings_reset),
            message = stringResource(R.string.settings_reset_confirm),
            confirmLabel = stringResource(R.string.settings_reset_action),
            onConfirm = {
                confirmReset = false
                onReset()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

/** The row of the picture and its choice, where every option shows itself. */
@Composable
private fun SceneItem(selected: HomeSceneKind?, onSelected: (HomeSceneKind?) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    SettingsMenuItem(
        title = stringResource(R.string.settings_scene),
        subtitle = stringResource(sceneLabel(selected)),
        onClick = { choosing = true },
    )
    if (choosing) {
        val accent = Color(accentColor(0, dark = LocalDarkTheme.current))
        FrostChoiceModal(
            title = stringResource(R.string.settings_scene),
            options = HomeSceneKind.entries + null,
            optionLabel = { stringResource(sceneLabel(it)) },
            optionPicture = { kind ->
                HomeScenePreview(
                    kind, accent, seed = 0,
                    Modifier.size(ScenePreviewWidth, ScenePreviewHeight).clip(FrostRadius.inner).background(accent),
                )
            },
            selected = selected,
            onSelected = onSelected,
            onDismiss = { choosing = false },
        )
    }
}

private val ScenePreviewWidth = 104.dp
private val ScenePreviewHeight = 60.dp

@StringRes
private fun sceneLabel(kind: HomeSceneKind?): Int = when (kind) {
    HomeSceneKind.BRIDGE -> R.string.settings_scene_bridge
    HomeSceneKind.ARCHES -> R.string.settings_scene_arches
    HomeSceneKind.AURORA -> R.string.settings_scene_aurora
    HomeSceneKind.CRYSTAL -> R.string.settings_scene_crystal
    null -> R.string.settings_scene_none
}

/** A group of settings: a title and a card with its rows. */
@Composable
private fun SettingsSection(section: SettingsSectionRows) {
    Column {
        PreferenceGroupHeader(stringResource(section.title))
        FrostListGroup {
            section.rows.forEach { row ->
                // A dialog opened from a row belongs to that row, whatever the search leaves above it.
                key(row.title) { row.content() }
            }
        }
    }
}

/** What most people never change, closed until asked for. */
@Composable
private fun ExpertSettings(
    sections: List<SettingsSectionRows>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.animateContentSize(animationSpec = HomeMotionEnterSpec)) {
        CollapsiblePreferenceGroupHeader(
            title = stringResource(R.string.settings_section_expert),
            expanded = expanded,
            onExpandedChange = onExpandedChange,
        )
        if (expanded) {
            sections.forEach { SettingsSection(it) }
        } else {
            Text(
                stringResource(R.string.settings_section_expert_note),
                modifier = Modifier.padding(horizontal = FrostSpacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val SETTINGS_COLUMN_MIN = 360.dp

internal fun settingsColumns(width: Dp) =
    if (width >= SETTINGS_COLUMN_MIN * 2 + FrostSpacing.l) 2 else 1

// Keep a single composition and scroll owner when the window crosses the column threshold.
@Composable
private fun SettingsGrid(content: @Composable () -> Unit) {
    BoxWithConstraints {
        val columns = settingsColumns(maxWidth)
        Layout(content = content) { items, constraints ->
            val gap = FrostSpacing.l.roundToPx()
            val width = (constraints.maxWidth - gap * (columns - 1)) / columns
            val cell = constraints.copy(minWidth = width, maxWidth = width, minHeight = 0)
            val heights = IntArray(columns)
            val positions = IntArray(items.size)
            val cards = items.mapIndexed { index, item ->
                val column = index % columns
                positions[index] = heights[column]
                item.measure(cell).also { heights[column] += it.height }
            }
            layout(constraints.maxWidth, heights.max()) {
                cards.forEachIndexed { index, card ->
                    card.placeRelative((index % columns) * (width + gap), positions[index])
                }
            }
        }
    }
}
