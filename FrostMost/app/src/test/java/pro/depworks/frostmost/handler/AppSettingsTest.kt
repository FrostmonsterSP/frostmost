package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig

/**
 * The lists here are written out on purpose: they are what 1.2 does. A changed line is a change for the user, so it
 * must be made here by hand and not follow the code.
 */
class AppSettingsTest : MmkvStorageTestCase() {
    /** Key and what its screen shows while nothing is stored. */
    private val shown: Map<String, Any> = mapOf(
        AppConfig.PREF_SNIFFING_ENABLED to true,
        AppConfig.PREF_ROUTE_ONLY_ENABLED to false,
        AppConfig.PREF_LOCAL_DNS_ENABLED to true,
        AppConfig.PREF_FAKE_DNS_ENABLED to false,
        AppConfig.PREF_APPEND_HTTP_PROXY to false,
        AppConfig.PREF_VPN_DNS to "",
        AppConfig.PREF_VPN_BYPASS_LAN to AppConfig.DEFAULT_VPN_BYPASS_LAN,
        AppConfig.PREF_VPN_INTERFACE_ADDRESS_CONFIG_INDEX to "0",
        AppConfig.PREF_VPN_MTU to "",
        AppConfig.PREF_MUX_ENABLED to false,
        AppConfig.PREF_MUX_CONCURRENCY to "8",
        AppConfig.PREF_MUX_XUDP_CONCURRENCY to AppConfig.DEFAULT_MUX_XUDP_CONCURRENCY,
        AppConfig.PREF_MUX_XUDP_QUIC to "reject",
        AppConfig.PREF_FRAGMENT_ENABLED to false,
        AppConfig.PREF_FRAGMENT_PACKETS to "tlshello",
        AppConfig.PREF_FRAGMENT_LENGTH to "50-100",
        AppConfig.PREF_FRAGMENT_INTERVAL to "10-20",
        AppConfig.PREF_FRAGMENT_MAXSPLIT to "10",
        AppConfig.PREF_OBSERVATORY_LEAST_PING_INTERVAL to AppConfig.OBSERVATORY_LEAST_PING_INTERVAL,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_INTERVAL to AppConfig.OBSERVATORY_LEAST_LOAD_INTERVAL,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_METHOD to AppConfig.OBSERVATORY_LEAST_LOAD_METHOD,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_SAMPLING to AppConfig.OBSERVATORY_LEAST_LOAD_SAMPLING,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_TIMEOUT to AppConfig.OBSERVATORY_LEAST_LOAD_TIMEOUT,
        AppConfig.PREF_MODE to AppConfig.VPN,
        AppConfig.PREF_ROOT_MODE_ENABLE to false,
        AppConfig.PREF_ROOT_LAN_SHARING to false,
        AppConfig.PREF_HEV_TUNNEL_LOGLEVEL to AppConfig.DEFAULT_HEV_TUNNEL_LOGLEVEL,
        AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT to "",
        AppConfig.PREF_USE_HEV_TUNNEL to true,
        AppConfig.PREF_ENABLE_LOCAL_PROXY to true,
        AppConfig.PREF_SOCKS_PORT to "",
        AppConfig.PREF_DYNAMIC_SOCKS_PORT to false,
        AppConfig.PREF_SOCKS_USERNAME to "",
        AppConfig.PREF_SOCKS_PASSWORD to "",
        AppConfig.PREF_SOCKS_ENABLE_UDP to AppConfig.DEFAULT_SOCKS_ENABLE_UDP,
        AppConfig.PREF_PROXY_SHARING to false,
        AppConfig.PREF_SPEED_ENABLED to false,
        AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION to false,
        AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION to false,
        AppConfig.PREF_CONFIRM_REMOVE to true,
        AppConfig.PREF_UI_MODE_NIGHT to "0",
        AppConfig.PREF_DYNAMIC_COLOR to true,
        AppConfig.PREF_IPV6_ENABLED to false,
        AppConfig.PREF_PREFER_IPV6 to false,
        AppConfig.PREF_REMOTE_DNS to "",
        AppConfig.PREF_DOMESTIC_DNS to "",
        AppConfig.PREF_DNS_HOSTS to "",
        AppConfig.PREF_LOGLEVEL to "warning",
        AppConfig.PREF_OUTBOUND_DOMAIN_RESOLVE_METHOD to AppConfig.DEFAULT_OUTBOUND_DOMAIN_RESOLVE_METHOD,
        AppConfig.PREF_IS_BOOTED to true,
        AppConfig.PREF_DELAY_TEST_URL to "",
        AppConfig.PREF_UPDATE_SUBSCRIPTION to false,
        AppConfig.PREF_AUTO_TEST_AFTER_UPDATE_SUBSCRIPTION to false,
        AppConfig.PREF_AUTO_SORT_AFTER_TEST to false,
        AppConfig.PREF_ROUTING_DOMAIN_STRATEGY to "AsIs",
    )

    /** Belong to the screens, the update and the check of servers: the running core does not read them. */
    private val withoutRestart = setOf(
        AppConfig.PREF_CONFIRM_REMOVE,
        AppConfig.PREF_UI_MODE_NIGHT,
        AppConfig.PREF_DYNAMIC_COLOR,
        AppConfig.PREF_IS_BOOTED,
        AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION,
        AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION,
        AppConfig.PREF_UPDATE_SUBSCRIPTION,
        AppConfig.PREF_AUTO_TEST_AFTER_UPDATE_SUBSCRIPTION,
        AppConfig.PREF_AUTO_SORT_AFTER_TEST,
    )

    /** Changed in the window of the subscriptions and on the screen of the rules, so the reset of the settings page leaves them. */
    private val keptByReset = setOf(
        AppConfig.PREF_UPDATE_SUBSCRIPTION,
        AppConfig.PREF_AUTO_TEST_AFTER_UPDATE_SUBSCRIPTION,
        AppConfig.PREF_AUTO_SORT_AFTER_TEST,
        AppConfig.PREF_ROUTING_DOMAIN_STRATEGY,
    )

    /** What the first start writes, the settings page then shows. */
    private val written = mapOf(
        AppConfig.PREF_MODE to AppConfig.VPN,
        AppConfig.PREF_VPN_DNS to AppConfig.DNS_VPN,
        AppConfig.PREF_VPN_MTU to AppConfig.VPN_MTU.toString(),
        AppConfig.PREF_SOCKS_PORT to AppConfig.PORT_SOCKS,
        AppConfig.PREF_REMOTE_DNS to AppConfig.DNS_PROXY,
        AppConfig.PREF_DOMESTIC_DNS to AppConfig.DNS_DIRECT,
        AppConfig.PREF_DELAY_TEST_URL to AppConfig.DELAY_TEST_URL,
        AppConfig.PREF_HEV_TUNNEL_RW_TIMEOUT to AppConfig.HEVTUN_RW_TIMEOUT,
        AppConfig.PREF_MUX_CONCURRENCY to "8",
        AppConfig.PREF_MUX_XUDP_CONCURRENCY to AppConfig.DEFAULT_MUX_XUDP_CONCURRENCY,
        AppConfig.PREF_FRAGMENT_LENGTH to "50-100",
        AppConfig.PREF_FRAGMENT_INTERVAL to "10-20",
        AppConfig.PREF_FRAGMENT_MAXSPLIT to "10",
        AppConfig.PREF_OBSERVATORY_LEAST_PING_INTERVAL to AppConfig.OBSERVATORY_LEAST_PING_INTERVAL,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_INTERVAL to AppConfig.OBSERVATORY_LEAST_LOAD_INTERVAL,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_METHOD to AppConfig.OBSERVATORY_LEAST_LOAD_METHOD,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_SAMPLING to AppConfig.OBSERVATORY_LEAST_LOAD_SAMPLING,
        AppConfig.PREF_OBSERVATORY_LEAST_LOAD_TIMEOUT to AppConfig.OBSERVATORY_LEAST_LOAD_TIMEOUT,
    )

    @BeforeEach
    fun storeSwitches() {
        whenever(settings.encode(any<String>(), any<Boolean>())).thenAnswer {
            settingsValues[it.getArgument(0)] = it.getArgument<Boolean>(1).toString()
            true
        }
        SettingsChangeManager.consumeRestartService()
        SettingsChangeManager.consumeSetupGroupTab()
    }

    @Test
    fun everySettingOfAScreenIsDescribedOnce() {
        assertEquals(shown.keys.sorted(), AppSettings.all.map { it.key }.filter { it != AppConfig.PREF_HOME_SCENE && it != AppConfig.PREF_LANGUAGE }.sorted())
    }

    @Test
    fun aScreenShowsTheSameDefaultsAsBefore() {
        assertEquals(shown, AppSettings.all.filter { it.key in shown }.associate { it.key to it.default() })
    }

    /** With a resolver of the user for the VPN the core must not answer in its place. */
    @Test
    fun theDefaultOfLocalDnsFollowsTheResolverOfTheVpn() {
        fun localDns() = AppSettings.all.firstOrNull { it.key == AppConfig.PREF_LOCAL_DNS_ENABLED }?.default?.invoke()
        settingsValues[AppConfig.PREF_VPN_DNS] = "9.9.9.9"
        assertEquals(false, localDns())
        settingsValues[AppConfig.PREF_VPN_DNS] = AppConfig.DNS_VPN
        assertEquals(true, localDns())
    }

    @Test
    fun aChangeRestartsTheVpnOnlyWhereTheCoreReadsIt() {
        val restarting = shown.keys.filterTo(mutableSetOf()) {
            SettingsChangeManager.notifySettingChanged(it)
            SettingsChangeManager.consumeRestartService()
        }
        assertEquals(shown.keys - withoutRestart, restarting)
        SettingsChangeManager.notifySettingChanged(AppConfig.PREF_LANGUAGE)
        assertEquals(false, SettingsChangeManager.consumeRestartService())
    }

    /** A key nobody has described may be one the core reads: a needless restart is better than a change without effect. */
    @Test
    fun anUnknownKeyRestartsTheVpn() {
        SettingsChangeManager.notifySettingChanged("pref_unknown")
        assertEquals(true, SettingsChangeManager.consumeRestartService())
    }

    @Test
    fun theDescriptionSaysWhatRestartsAndWhatIsReset() {
        val described = AppSettings.all.filter { it.key in shown }
        assertEquals(withoutRestart, described.filterNot { it.restartsCore }.map { it.key }.toSet())
        assertEquals(keptByReset, described.filterNot { it.isResettable }.map { it.key }.toSet())
        assertEquals(written, AppSettings.all.mapNotNull { setting -> setting.storedDefault?.let { setting.key to it } }.toMap())
    }

    @Test
    fun aResetForgetsEverySettingOfThePageAndNothingElse() {
        // An existing installation, so that nothing of a new one is written over the result.
        val before = (shown.keys + AppConfig.PREF_HOME_SCENE + AppConfig.PREF_LANGUAGE + "pref_unknown").associateWith { "changed" }
        settingsValues.putAll(before)
        SettingsManager.resetSettings()
        val kept = keptByReset + AppConfig.PREF_LANGUAGE + "pref_unknown"
        assertEquals(kept, settingsValues.filterValues { it == "changed" }.keys)
        val fresh = setOf(
            AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION,
            AppConfig.PREF_SOCKS_USERNAME, AppConfig.PREF_SOCKS_PASSWORD,
        )
        assertEquals(written, settingsValues - kept - fresh)
    }

    @Test
    fun theFirstStartWritesTheDefaultsAndKeepsWhatTheUserHas() {
        settingsValues[AppConfig.PREF_MODE] = "Proxy only"
        settingsValues[AppConfig.PREF_REMOTE_DNS] = "9.9.9.9"
        settingsValues[AppConfig.PREF_SOCKS_PORT] = ""
        SettingsManager.ensureDefaultSettings()
        assertEquals(
            written + mapOf(AppConfig.PREF_MODE to "Proxy only", AppConfig.PREF_REMOTE_DNS to "9.9.9.9"),
            settingsValues,
        )
    }
}
