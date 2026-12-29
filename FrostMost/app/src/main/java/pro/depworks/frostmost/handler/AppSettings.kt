package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig

/**
 * One setting of the app, described in one place: its key, its value while nothing is stored and what a change of it means.
 * The key is persisted: never rename one.
 */
sealed class AppSetting<T : Any>(
    val key: String,
    /** What a screen shows while nothing is stored. */
    val default: () -> T,
    /** Written by the first start where the key is empty, so that the user finds a value to edit. */
    val storedDefault: String?,
    /** The running core reads it, so the VPN must restart to apply a change. */
    val restartsCore: Boolean,
    /** "Reset settings" removes it. */
    val isResettable: Boolean,
) {
    abstract fun read(): T
    abstract fun write(value: T)
}

class SwitchSetting(
    key: String,
    storedDefault: String? = null,
    restartsCore: Boolean = true,
    isResettable: Boolean = true,
    default: () -> Boolean,
) : AppSetting<Boolean>(key, default, storedDefault, restartsCore, isResettable) {
    override fun read(): Boolean = MmkvManager.decodeSettingsBool(key, default())
    override fun write(value: Boolean) {
        MmkvManager.encodeSettings(key, value)
    }
}

class TextSetting(
    key: String,
    storedDefault: String? = null,
    restartsCore: Boolean = true,
    isResettable: Boolean = true,
    default: () -> String,
) : AppSetting<String>(key, default, storedDefault, restartsCore, isResettable) {
    override fun read(): String = default().let { MmkvManager.decodeSettingsString(key, it) ?: it }
    override fun write(value: String) {
        MmkvManager.encodeSettings(key, value)
    }
}

/**
 * Every setting the user changes on a screen. Declare one only through [switch] or [text]: they put it into [all],
 * which the reset, the first start and the restart of the VPN read.
 */
object AppSettings {
    // Stays above the settings: an object initializes its properties from the top down.
    private val declared = mutableListOf<AppSetting<*>>()

    val all: List<AppSetting<*>> get() = declared

    // Mode. The first of all: a stored mode marks an installation that is not new, so the first start writes it first.
    val mode = text(AppConfig.PREF_MODE, storedDefault = AppConfig.VPN) { AppConfig.VPN }
    val rootMode = switch(AppConfig.PREF_ROOT_MODE_ENABLE) { false }
    val rootLanSharing = switch(AppConfig.PREF_ROOT_LAN_SHARING) { false }

    // Appearance.
    val uiModeNight = text(AppConfig.PREF_UI_MODE_NIGHT, restartsCore = false) { "0" }
    val dynamicColor = switch(AppConfig.PREF_DYNAMIC_COLOR, restartsCore = false) { true }

    /** The picture of the home page; `ThemeManager` writes it, and an empty value reads as the default picture. */
    val homeScene = text(AppConfig.PREF_HOME_SCENE, restartsCore = false) { "" }

    /** `AppLocaleManager` owns it, so it also resets it. */
    val language = text(AppConfig.PREF_LANGUAGE, restartsCore = false, isResettable = false) { "auto" }

    // Connection.
    val isBooted = switch(AppConfig.PREF_IS_BOOTED, restartsCore = false) { true }

    // Notifications.
    val speedEnabled = switch(AppConfig.PREF_SPEED_ENABLED) { false }
    val trafficAlerts = switch(AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, restartsCore = false) { false }
    val expiryAlerts = switch(AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION, restartsCore = false) { false }

    // Other.
    val confirmRemove = switch(AppConfig.PREF_CONFIRM_REMOVE, restartsCore = false) { true }

    // VPN.
    val ipv6Enabled = switch(AppConfig.PREF_IPV6_ENABLED) { false }
    val preferIpv6 = switch(AppConfig.PREF_PREFER_IPV6) { false }
    val localDns = switch(AppConfig.PREF_LOCAL_DNS_ENABLED) { SettingsManager.localDnsDefault() }
    val fakeDns = switch(AppConfig.PREF_FAKE_DNS_ENABLED) { false }
    val vpnDns = text(AppConfig.PREF_VPN_DNS, storedDefault = AppConfig.DNS_VPN) { "" }
    val appendHttpProxy = switch(AppConfig.PREF_APPEND_HTTP_PROXY) { false }
    val vpnBypassLan = text(AppConfig.PREF_VPN_BYPASS_LAN) { AppConfig.DEFAULT_VPN_BYPASS_LAN }
    val vpnInterfaceAddress = text(AppConfig.PREF_VPN_INTERFACE_ADDRESS_CONFIG_INDEX) { "0" }
    val vpnMtu = text(AppConfig.PREF_VPN_MTU, storedDefault = AppConfig.VPN_MTU.toString()) { "" }
    val useHevTun = switch(AppConfig.PREF_USE_HEV_TUNNEL) { true }
    val hevTunLogLevel = text(AppConfig.PREF_HEV_TUNNEL_LOGLEVEL) { AppConfig.DEFAULT_HEV_TUNNEL_LOGLEVEL }
    val hevTunRwTimeout = text(AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT, storedDefault = AppConfig.HEVTUN_RW_TIMEOUT) { "" }

    // Core.
    val sniffingEnabled = switch(AppConfig.PREF_SNIFFING_ENABLED) { true }
    val routeOnlyEnabled = switch(AppConfig.PREF_ROUTE_ONLY_ENABLED) { false }
    val enableLocalProxy = switch(AppConfig.PREF_ENABLE_LOCAL_PROXY) { true }
    val proxySharing = switch(AppConfig.PREF_PROXY_SHARING) { false }
    val dynamicSocksPort = switch(AppConfig.PREF_DYNAMIC_SOCKS_PORT) { false }
    val socksPort = text(AppConfig.PREF_SOCKS_PORT, storedDefault = AppConfig.PORT_SOCKS) { "" }
    val socksUsername = text(AppConfig.PREF_SOCKS_USERNAME) { "" }
    val socksPassword = text(AppConfig.PREF_SOCKS_PASSWORD) { "" }
    val socksEnableUdp = switch(AppConfig.PREF_SOCKS_ENABLE_UDP) { AppConfig.DEFAULT_SOCKS_ENABLE_UDP }
    val remoteDns = text(AppConfig.PREF_REMOTE_DNS, storedDefault = AppConfig.DNS_PROXY) { "" }
    val domesticDns = text(AppConfig.PREF_DOMESTIC_DNS, storedDefault = AppConfig.DNS_DIRECT) { "" }
    val dnsHosts = text(AppConfig.PREF_DNS_HOSTS) { "" }
    val coreLogLevel = text(AppConfig.PREF_LOGLEVEL) { "warning" }
    val outboundResolveMethod =
        text(AppConfig.PREF_OUTBOUND_DOMAIN_RESOLVE_METHOD) { AppConfig.DEFAULT_OUTBOUND_DOMAIN_RESOLVE_METHOD }

    // Mux.
    val mux = switch(AppConfig.PREF_MUX_ENABLED) { false }
    val muxConcurrency = text(AppConfig.PREF_MUX_CONCURRENCY, storedDefault = "8") { "8" }
    val muxXudpConcurrency =
        text(
            AppConfig.PREF_MUX_XUDP_CONCURRENCY,
            storedDefault = AppConfig.DEFAULT_MUX_XUDP_CONCURRENCY,
        ) { AppConfig.DEFAULT_MUX_XUDP_CONCURRENCY }
    val muxXudpQuic = text(AppConfig.PREF_MUX_XUDP_QUIC) { "reject" }

    // Fragment.
    val fragment = switch(AppConfig.PREF_FRAGMENT_ENABLED) { false }
    val fragmentPackets = text(AppConfig.PREF_FRAGMENT_PACKETS) { "tlshello" }
    val fragmentLength = text(AppConfig.PREF_FRAGMENT_LENGTH, storedDefault = "50-100") { "50-100" }
    val fragmentInterval = text(AppConfig.PREF_FRAGMENT_INTERVAL, storedDefault = "10-20") { "10-20" }
    val fragmentMaxSplit = text(AppConfig.PREF_FRAGMENT_MAXSPLIT, storedDefault = "10") { "10" }

    // Observatory.
    val observatoryLeastPingInterval =
        text(
            AppConfig.PREF_OBSERVATORY_LEAST_PING_INTERVAL,
            storedDefault = AppConfig.OBSERVATORY_LEAST_PING_INTERVAL,
        ) { AppConfig.OBSERVATORY_LEAST_PING_INTERVAL }
    val observatoryLeastLoadInterval =
        text(
            AppConfig.PREF_OBSERVATORY_LEAST_LOAD_INTERVAL,
            storedDefault = AppConfig.OBSERVATORY_LEAST_LOAD_INTERVAL,
        ) { AppConfig.OBSERVATORY_LEAST_LOAD_INTERVAL }
    val observatoryLeastLoadMethod =
        text(
            AppConfig.PREF_OBSERVATORY_LEAST_LOAD_METHOD,
            storedDefault = AppConfig.OBSERVATORY_LEAST_LOAD_METHOD,
        ) { AppConfig.OBSERVATORY_LEAST_LOAD_METHOD }
    val observatoryLeastLoadSampling =
        text(
            AppConfig.PREF_OBSERVATORY_LEAST_LOAD_SAMPLING,
            storedDefault = AppConfig.OBSERVATORY_LEAST_LOAD_SAMPLING,
        ) { AppConfig.OBSERVATORY_LEAST_LOAD_SAMPLING }
    val observatoryLeastLoadTimeout =
        text(
            AppConfig.PREF_OBSERVATORY_LEAST_LOAD_TIMEOUT,
            storedDefault = AppConfig.OBSERVATORY_LEAST_LOAD_TIMEOUT,
        ) { AppConfig.OBSERVATORY_LEAST_LOAD_TIMEOUT }

    // Checks.
    val delayTestUrl = text(AppConfig.PREF_DELAY_TEST_URL, storedDefault = AppConfig.DELAY_TEST_URL) { "" }

    /** On the screen of the rules, and one for all groups. The reset of the settings page leaves it. */
    val routingDomainStrategy = text(AppConfig.PREF_ROUTING_DOMAIN_STRATEGY, isResettable = false) { "AsIs" }

    // Window of the subscriptions update: not on the settings page, so its reset leaves them.
    val updateSubscription =
        switch(AppConfig.PREF_UPDATE_SUBSCRIPTION, restartsCore = false, isResettable = false) { false }
    val autoTestAfterUpdateSubscription =
        switch(AppConfig.PREF_AUTO_TEST_AFTER_UPDATE_SUBSCRIPTION, restartsCore = false, isResettable = false) { false }
    val autoSortAfterTest =
        switch(AppConfig.PREF_AUTO_SORT_AFTER_TEST, restartsCore = false, isResettable = false) { false }

    private fun switch(
        key: String,
        restartsCore: Boolean = true,
        isResettable: Boolean = true,
        default: () -> Boolean,
    ): SwitchSetting =
        SwitchSetting(key, restartsCore = restartsCore, isResettable = isResettable, default = default)
            .also { declared += it }

    private fun text(
        key: String,
        storedDefault: String? = null,
        restartsCore: Boolean = true,
        isResettable: Boolean = true,
        default: () -> String,
    ): TextSetting =
        TextSetting(key, storedDefault, restartsCore, isResettable, default).also { declared += it }
}
