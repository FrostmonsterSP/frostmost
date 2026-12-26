package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig

class SettingsResetTest : MmkvStorageTestCase() {
    private val alerts =
        listOf(AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION)

    @BeforeEach
    fun storeFlags() {
        whenever(settings.encode(any<String>(), any<Boolean>())).thenAnswer {
            settingsValues[it.getArgument(0)] = it.getArgument<Boolean>(1).toString()
            true
        }
    }

    @Test
    fun aNewInstallationWarnsAboutTrafficAndExpiry() {
        SettingsManager.ensureDefaultSettings()
        assertEquals(listOf("true", "true"), alerts.map(settingsValues::get))
    }

    @Test
    fun anExistingInstallationKeepsItsChoiceOrItsSilence() {
        settingsValues[AppConfig.PREF_MODE] = AppConfig.VPN
        SettingsManager.ensureDefaultSettings()
        assertEquals(listOf(null, null), alerts.map(settingsValues::get))

        settingsValues[alerts[0]] = "false"
        SettingsManager.ensureDefaultSettings()
        assertEquals("false", settingsValues[alerts[0]])
    }

    @Test
    fun aResetReturnsThePageAndLeavesRulesAndApps() {
        val kept = mapOf(
            AppConfig.PREF_ROUTING_RULESET to "[rules]",
            AppConfig.PREF_ROUTING_DOMAIN_STRATEGY to "IPIfNonMatch",
            AppConfig.PREF_PER_APP_PROXY to "true",
            AppConfig.PREF_BYPASS_APPS to "true",
            AppConfig.PREF_PER_APP_PROXY_SET to "[apps]",
            AppConfig.PREF_SPLIT_APP_LIST_URL to "https://example.com/list",
        )
        settingsValues.putAll(kept)
        settingsValues[AppConfig.PREF_MODE] = "Proxy only"
        settingsValues[AppConfig.PREF_REMOTE_DNS] = "9.9.9.9"
        settingsValues[AppConfig.PREF_SOCKS_PASSWORD] = "secret"
        settingsValues[AppConfig.PREF_HOME_SCENE] = "crystal"
        subValues["group"] = "{}"
        profileValues["server"] = "{}"

        SettingsManager.resetSettings()

        assertEquals(AppConfig.VPN, settingsValues[AppConfig.PREF_MODE])
        assertEquals(AppConfig.DNS_PROXY, settingsValues[AppConfig.PREF_REMOTE_DNS])
        // As on a new installation: a pair of its own, never the former secret.
        assertNotEquals("secret", checkNotNull(SettingsManager.getProxyCredentials()).password)
        assertFalse(AppConfig.PREF_HOME_SCENE in settingsValues)
        assertEquals(kept, settingsValues.filterKeys(kept::containsKey))
        assertEquals(setOf("group"), subValues.keys.toSet())
        assertEquals(setOf("server"), profileValues.keys.toSet())
    }
}
