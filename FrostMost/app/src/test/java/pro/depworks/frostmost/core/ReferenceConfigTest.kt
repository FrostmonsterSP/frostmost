package pro.depworks.frostmost.core

import android.content.Context
import android.content.res.AssetManager
import android.text.TextUtils
import android.util.Log
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.Executable
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.ConfigResult
import pro.depworks.frostmost.enums.BalancerStrategyType
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import pro.depworks.frostmost.handler.StoredData
import java.io.File

/**
 * The configuration the core gets for the stored servers of 1.1.1. A change of the storage must leave these files as they
 * are. After an intended change of the configuration, review `build/reference-configs` and copy it over
 * `src/test/resources/stored-1.1.1/configs`.
 */
class ReferenceConfigTest : MmkvStorageTestCase() {
    private val context = mock<Context>()
    private val written = File("build/reference-configs")

    @BeforeEach
    fun installStoredData() {
        val assets = mock<AssetManager>()
        whenever(context.assets).thenReturn(assets)
        whenever(assets.open(any())).thenAnswer { File("src/main/assets", it.getArgument<String>(0)).inputStream() }
        whenever(settings.decodeBool(any(), any())).thenAnswer {
            settingsValues[it.getArgument(0)]?.toBoolean() ?: it.getArgument<Boolean>(1)
        }
        whenever(settings.decodeBool(any())).thenAnswer { settingsValues[it.getArgument(0)]?.toBoolean() ?: false }
        whenever(settings.decodeString(any(), anyOrNull())).thenAnswer {
            settingsValues[it.getArgument(0)] ?: it.getArgument<String?>(1)
        }
        StoredData.copyTo("MAIN", mainValues)
        StoredData.copyTo("SUB", subValues)
        StoredData.copyTo("PROFILE_FULL_CONFIG", profileValues)
        StoredData.copyTo("SERVER_RAW", rawValues)
        StoredData.copyTo("SETTING", settingsValues)
        settingsValues[AppConfig.PREF_SOCKS_USERNAME] = "synthetic-user"
        settingsValues[AppConfig.PREF_SOCKS_PASSWORD] = "synthetic-password"
        settingsValues[AppConfig.PREF_MUX_ENABLED] = "true"
    }

    private fun config(
        guid: String,
        build: (Context, String) -> ConfigResult = { context, id -> CoreConfigManager.getV2rayConfig(context, id) },
    ): JsonObject {
        val result = mockStatic(Log::class.java).use {
            mockStatic(TextUtils::class.java).use { text ->
                text.`when`<Boolean> { TextUtils.isEmpty(any()) }.thenAnswer { it.getArgument<CharSequence>(0).isEmpty() }
                build(context, guid)
            }
        }
        assertTrue(result.status, result.errorMessage)
        return JsonParser.parseString(result.content).asJsonObject
    }

    private fun compare(name: String, actual: JsonElement) = Executable {
        written.mkdirs()
        val pretty = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(actual) + "\n"
        File(written, "$name.json").writeText(pretty)
        val expected = StoredData.resource("configs/$name.json")?.let(JsonParser::parseString)
        assertTrue(expected == actual, "$name is not the reference, see ${written.path}/$name.json")
    }

    /** Only a custom JSON has inbounds and DNS of its own; those of the other servers are in [everyModeOfOneServer]. */
    @Test
    fun everyServerInVpnMode() {
        val servers = StoredData.store("PROFILE_FULL_CONFIG").map { (guid, profile) ->
            val config = config(guid)
            val type = profile.asJsonObject["configType"].asString.lowercase()
            if (type != "custom") listOf("log", "policy", "inbounds", "dns").forEach(config::remove)
            compare("server-${guid.takeLast(2)}-$type", config)
        }
        assertAll(servers)
    }

    @Test
    fun everyModeOfOneServer() {
        val guid = StoredData.store("PROFILE_FULL_CONFIG").keys.first()
        val modes = mapOf(
            "vpn-hev" to emptyMap(),
            "vpn-xray-tun" to mapOf(AppConfig.PREF_USE_HEV_TUNNEL to "false"),
            "proxy" to mapOf(AppConfig.PREF_MODE to "Proxy only"),
            "root" to mapOf(AppConfig.PREF_MODE to "Proxy only", AppConfig.PREF_ROOT_MODE_ENABLE to "true"),
        ).map { (name, changes) ->
            settingsValues += changes
            compare("mode-$name", config(guid)).also { settingsValues -= changes.keys }
        }
        assertAll(modes)
    }

    /** The settings that change the DNS, the routing and the probes of a configuration. */
    @Test
    fun everySettingOfDnsAndRouting() {
        val server = StoredData.store("PROFILE_FULL_CONFIG").keys.first()
        val rules = """[
            {"id":"a","remarks":"Block","outboundTag":"block","domain":["domain:ads.invalid","geosite:category-ads-all"]},
            {"id":"b","remarks":"Direct","outboundTag":"direct","domain":["geosite:cn","geosite:geolocation-cn","domain:local.invalid"]},
            {"id":"c","remarks":"Direct IP","outboundTag":"direct","ip":["geoip:cn","geoip:private","192.0.2.0/24"]},
            {"id":"d","remarks":"Proxy","outboundTag":"proxy","domain":["domain:example.invalid"],"process":["com.example.app"]},
            {"id":"e","remarks":"No such server","outboundTag":"Nowhere","domain":["domain:lost.invalid"]},
            {"id":"f","remarks":"Off","outboundTag":"direct","enabled":false,"domain":["domain:off.invalid"]}
        ]"""
        val dns = mapOf(
            AppConfig.PREF_ROUTING_RULESET to rules,
            AppConfig.PREF_REMOTE_DNS to "https://1.1.1.1/dns-query,8.8.8.8",
            AppConfig.PREF_DOMESTIC_DNS to "77.88.8.8,77.88.8.1",
            AppConfig.PREF_DNS_HOSTS to "host.invalid:192.0.2.7, six.invalid:2001:db8::1,broken",
            AppConfig.PREF_LOCAL_DNS_ENABLED to "true",
        )
        val fakeDns = dns + (AppConfig.PREF_FAKE_DNS_ENABLED to "true")
        val variants = mapOf(
            "dns-off" to dns + (AppConfig.PREF_LOCAL_DNS_ENABLED to "false"),
            "dns-hev" to dns,
            "dns-fake-hev" to fakeDns,
            "dns-fake-xray-tun" to fakeDns + (AppConfig.PREF_USE_HEV_TUNNEL to "false"),
            "dns-fake-proxy" to fakeDns + (AppConfig.PREF_MODE to "Proxy only"),
            "dns-root" to dns + mapOf(AppConfig.PREF_MODE to "Proxy only", AppConfig.PREF_ROOT_MODE_ENABLE to "true"),
            "routing-strategy" to mapOf(
                AppConfig.PREF_ROUTING_RULESET to rules,
                AppConfig.PREF_ROUTING_DOMAIN_STRATEGY to "IPOnDemand",
                AppConfig.PREF_SPEED_ENABLED to "true",
                AppConfig.PREF_LOGLEVEL to "debug",
            ),
        ).map { (name, changes) -> withSettings(changes) { compare("setting-$name", config(server)) } }
        assertAll(variants)
    }

    /** Every strategy of a group of servers, with the domain strategy that adds a rule of its own. */
    @Test
    fun everyStrategyOfAGroupOfServers() {
        val (guid, stored) = StoredData.store("PROFILE_FULL_CONFIG").entries.first { (_, profile) ->
            profile.asJsonObject["configType"].asString == "POLICYGROUP"
        }
        val probes = mapOf(
            AppConfig.PREF_OBSERVATORY_LEAST_PING_INTERVAL to "2m",
            AppConfig.PREF_OBSERVATORY_LEAST_LOAD_INTERVAL to "wrong",
            AppConfig.PREF_OBSERVATORY_LEAST_LOAD_SAMPLING to "5",
            AppConfig.PREF_OBSERVATORY_LEAST_LOAD_TIMEOUT to "9s",
            AppConfig.PREF_DELAY_TEST_URL to "https://probe.invalid/204",
            AppConfig.PREF_ROUTING_DOMAIN_STRATEGY to "IPIfNonMatch",
        )
        val strategies = BalancerStrategyType.entries.map { strategy ->
            profileValues[guid] = stored.deepCopy().asJsonObject
                .apply { addProperty("policyGroupType", strategy.policyGroupTypeValue) }.toString()
            withSettings(probes) { compare("group-${strategy.policyGroupType}", config(guid)) }
        }
        assertAll(strategies)
    }

    /** The check of a server and the copy the user shares are built by the same code as the running configuration. */
    @Test
    fun theOtherPurposesOfAConfiguration() {
        val guid = StoredData.store("PROFILE_FULL_CONFIG").keys.first()
        assertAll(
            compare("purpose-speedtest", config(guid, CoreConfigManager::getV2rayConfig4Speedtest)),
            compare("purpose-sharing", config(guid, CoreConfigManager::getShareableConfig)),
        )
    }

    private fun withSettings(changes: Map<String, String>, check: () -> Executable): Executable {
        val before = settingsValues.toMap()
        settingsValues += changes
        return check().also {
            settingsValues.clear()
            settingsValues += before
        }
    }
}
