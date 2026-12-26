package pro.depworks.frostmost.core

import android.content.Context
import android.content.res.AssetManager
import android.text.TextUtils
import android.util.Log
import com.google.gson.JsonObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.ConfigResult
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.util.JsonUtil
import java.io.File

/** Who may enter through the local proxy of the generated configuration. */
class CoreConfigLocalProxyTest : MmkvStorageTestCase() {
    private val context = mock<Context>()

    @BeforeEach
    fun prepareApp() {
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
        settingsValues[AppConfig.PREF_MODE] = AppConfig.VPN
        settingsValues[AppConfig.PREF_SOCKS_USERNAME] = "user"
        settingsValues[AppConfig.PREF_SOCKS_PASSWORD] = "secret"
        SettingsManager.prepareSystemHttpProxy(false)
    }

    @AfterEach
    fun closeSystemProxy() {
        SettingsManager.prepareSystemHttpProxy(false)
    }

    private fun parse(build: () -> ConfigResult): JsonObject {
        val result = mockStatic(Log::class.java).use {
            mockStatic(TextUtils::class.java).use { text ->
                text.`when`<Boolean> { TextUtils.isEmpty(any()) }.thenAnswer { it.getArgument<CharSequence>(0).isEmpty() }
                build()
            }
        }
        assertTrue(result.status, result.errorMessage)
        return checkNotNull(JsonUtil.parseString(result.content)).asJsonObject
    }

    private fun profile(type: EConfigType) = ProfileItem.create(type).apply {
        remarks = "test"
        server = "192.0.2.1"
        serverPort = "443"
        password = "b831381d-6324-4d53-ad4f-8cda48b30811"
        method = "none"
        network = "tcp"
    }

    private fun config() = parse { CoreConfigManager.getV2rayConfig(context, "server", profile(EConfigType.VLESS)) }

    private fun custom(vararg inbounds: String): JsonObject {
        rawValues["server"] = """{"inbounds":[${inbounds.joinToString()}],"outbounds":[]}"""
        return parse { CoreConfigManager.getV2rayConfig(context, "server", profile(EConfigType.CUSTOM)) }
    }

    private fun JsonObject.inbounds() = getAsJsonArray("inbounds").map { it.asJsonObject }

    private fun JsonObject.login(): String? {
        val settings = getAsJsonObject("settings") ?: return null
        if (settings["auth"]?.asString != "password") return null
        return settings.getAsJsonArray("accounts").single().asJsonObject.let { "${it["user"].asString}:${it["pass"].asString}" }
    }

    @Test
    fun thePairClosesTheInboundAndItsAbsenceLeavesItOpen() {
        assertEquals("user:secret", config().inbounds().single().login())

        settingsValues.remove(AppConfig.PREF_SOCKS_PASSWORD)
        assertNull(config().inbounds().single().login())
    }

    /** The tunnel offers only the pair, so an inbound without it would refuse the whole traffic. */
    @Test
    fun aCustomConfigurationTakesThePairOnThePortOfTheTunnel() {
        val port = AppConfig.PORT_SOCKS
        for (inbound in listOf(
            """{"port":$port,"protocol":"socks","settings":{"auth":"noauth","udp":true}}""",
            """{"port":"$port","protocol":"mixed"}""",
        )) {
            assertEquals("user:secret", custom(inbound).inbounds().single().login())
        }
        assertTrue(
            custom("""{"port":$port,"protocol":"socks","settings":{"auth":"noauth","udp":true}}""")
                .inbounds().single().getAsJsonObject("settings")["udp"].asBoolean
        )
    }

    @Test
    fun aCustomConfigurationKeepsItsOwnAccountsAndOtherInbounds() {
        val own = """{"port":${AppConfig.PORT_SOCKS},"protocol":"socks","settings":{"auth":"password","accounts":[{"user":"a","pass":"b"}]}}"""
        val other = """{"port":2080,"protocol":"socks","settings":{"auth":"noauth"}}"""
        val range = """{"port":"3000-3005","protocol":"http"}"""
        assertEquals(listOf("a:b", null, null), custom(own, other, range).inbounds().map { it.login() })
    }

    @Test
    fun withoutAPairACustomConfigurationIsNotTouched() {
        settingsValues.remove(AppConfig.PREF_SOCKS_USERNAME)
        assertNull(custom("""{"port":${AppConfig.PORT_SOCKS},"protocol":"socks"}""").inbounds().single()["settings"])
    }

    /** Android cannot give a password to the system proxy, so it gets an entrance of its own that the network cannot reach. */
    @Test
    fun theSystemProxyGetsItsOwnLoopbackEntrance() {
        settingsValues[AppConfig.PREF_PROXY_SHARING] = "true"
        val port = checkNotNull(SettingsManager.prepareSystemHttpProxy(true))
        assertNotEquals(SettingsManager.getSocksPort(), port)

        val shared = """{"port":${AppConfig.PORT_SOCKS},"protocol":"socks"}"""
        for (config in listOf(config(), custom(shared))) {
            val system = config.inbounds().single { it["port"].asString == port.toString() }
            assertEquals("http", system["protocol"].asString)
            assertEquals(AppConfig.LOOPBACK, system["listen"].asString)
            assertNull(system.login())
            assertEquals("user:secret", config.inbounds().first().login())
        }

        // The system proxy belongs to the VPN interface.
        settingsValues[AppConfig.PREF_MODE] = "Proxy only"
        assertEquals(1, config().inbounds().size)
    }

    @Test
    fun withoutAPairTheSystemProxyUsesTheCommonPort() {
        settingsValues.remove(AppConfig.PREF_SOCKS_PASSWORD)
        assertEquals(SettingsManager.getHttpPort(), SettingsManager.prepareSystemHttpProxy(true))
        assertEquals(1, config().inbounds().size)
        assertNull(SettingsManager.prepareSystemHttpProxy(false))
    }

    @Test
    fun aCopiedConfigurationCarriesNeitherThePairNorAnOpenEntrance() {
        settingsValues[AppConfig.PREF_PROXY_SHARING] = "true"
        profileValues["server"] = JsonUtil.toJson(profile(EConfigType.VLESS))
        val result = parse { CoreConfigManager.getShareableConfig(context, "server") }
        assertFalse("secret" in result.toString())
        assertEquals(AppConfig.LOOPBACK, result.inbounds().single()["listen"].asString)

        profileValues["server"] = JsonUtil.toJson(profile(EConfigType.CUSTOM))
        rawValues["server"] = """{"inbounds":[{"port":${AppConfig.PORT_SOCKS},"protocol":"socks"}],"outbounds":[]}"""
        assertFalse("secret" in parse { CoreConfigManager.getShareableConfig(context, "server") }.toString())
    }
}
