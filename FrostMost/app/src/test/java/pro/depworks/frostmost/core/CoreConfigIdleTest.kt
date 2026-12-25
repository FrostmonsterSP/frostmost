package pro.depworks.frostmost.core

import android.content.Context
import android.content.res.AssetManager
import android.text.TextUtils
import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import pro.depworks.frostmost.util.JsonUtil
import java.io.File

/** What the generated configuration does while the phone lies idle: how often it uses the radio. */
class CoreConfigIdleTest : MmkvStorageTestCase() {
    private val context = mock<Context>()

    @BeforeEach
    fun prepareApp() {
        val assets = mock<AssetManager>()
        whenever(context.assets).thenReturn(assets)
        whenever(assets.open(any())).thenAnswer { File("src/main/assets", it.getArgument<String>(0)).inputStream() }
        whenever(settings.decodeBool(any(), any())).thenAnswer {
            settingsValues[it.getArgument(0)]?.toBoolean() ?: it.getArgument<Boolean>(1)
        }
        whenever(settings.decodeString(any(), anyOrNull())).thenAnswer {
            settingsValues[it.getArgument(0)] ?: it.getArgument<String?>(1)
        }
        settingsValues[AppConfig.PREF_MODE] = AppConfig.VPN
    }

    private fun profile(type: EConfigType) = ProfileItem.create(type).apply {
        remarks = "test"
        server = "192.0.2.1"
        serverPort = "443"
        password = "b831381d-6324-4d53-ad4f-8cda48b30811"
        method = "none"
        network = "tcp"
        secretKey = "c2VjcmV0"
        publicKey = "cHVibGlj"
    }

    private fun config(type: EConfigType = EConfigType.VLESS): JsonObject {
        val result = mockStatic(Log::class.java).use {
            mockStatic(TextUtils::class.java).use { text ->
                text.`when`<Boolean> { TextUtils.isEmpty(any()) }.thenAnswer { it.getArgument<CharSequence>(0).isEmpty() }
                CoreConfigManager.getV2rayConfig(context, "server", profile(type))
            }
        }
        assertTrue(result.status, result.errorMessage)
        return checkNotNull(JsonUtil.parseString(result.content)).asJsonObject
    }

    private fun JsonObject.outbound(tag: String): JsonObject? =
        getAsJsonArray("outbounds").map { it.asJsonObject }.firstOrNull { it["tag"].asString == tag }

    private fun JsonObject.keepAliveIdle(tag: String): Int? =
        outbound(tag)?.getAsJsonObject("streamSettings")?.getAsJsonObject("sockopt")?.get("tcpKeepAliveIdle")?.asInt

    private fun JsonObject.sendsDnsToCore(): Boolean =
        (getAsJsonObject("routing")["rules"] as JsonArray).map { it.asJsonObject }
            .any { it["outboundTag"]?.asString == "dns-out" && it["port"]?.asString == "53" }

    @Test
    fun aSilentConnectionLivesForHalfAnHourThroughTheServerAndDirectly() {
        val levels = config().getAsJsonObject("policy").getAsJsonObject("levels")

        // 8 is the level of the inbounds and the proxies, 0 the one of the direct outbound. The core applies 0 only when it
        // cannot splice the two sockets, as behind its own TUN; behind HEV it lifts the limit itself.
        assertEquals(listOf(1800, 1800), listOf("8", "0").map { levels.getAsJsonObject(it)?.get("connIdle")?.asInt })
    }

    @Test
    fun anIdleConnectionIsProbedEveryFiveMinutes() {
        val config = config()

        assertEquals(300, config.keepAliveIdle(AppConfig.TAG_PROXY))
        assertEquals(300, config.keepAliveIdle(AppConfig.TAG_DIRECT))
    }

    @Test
    fun wireGuardHasNoTcpConnectionToProbe() {
        assertNull(config(EConfigType.WIREGUARD).keepAliveIdle(AppConfig.TAG_PROXY))
    }

    @Test
    fun theCoreAnswersDnsUntilTheUserTurnsItOff() {
        assertTrue(config().sendsDnsToCore())

        settingsValues[AppConfig.PREF_LOCAL_DNS_ENABLED] = "false"
        assertFalse(config().sendsDnsToCore())
    }

    /** With the core answering, the VPN DNS setting has no effect, so a new default must not switch it off. */
    @Test
    fun aVpnResolverTheUserChoseIsKept() {
        settingsValues[AppConfig.PREF_VPN_DNS] = "94.140.14.14"
        assertFalse(config().sendsDnsToCore())

        settingsValues[AppConfig.PREF_LOCAL_DNS_ENABLED] = "true"
        assertTrue(config().sendsDnsToCore())
    }

    @Test
    fun modesWithoutTheVpnInterfaceKeepTheirDns() {
        settingsValues[AppConfig.PREF_MODE] = "Proxy only"

        assertNull(config().outbound("dns-out"))
    }

    @Test
    fun otherRecordTypesReachTheResolverThroughTheServer() {
        val dns = checkNotNull(config().outbound("dns-out"))
        val rules = dns.getAsJsonObject("settings")?.getAsJsonArray("rules")?.map {
            it.asJsonObject["action"].asString to it.asJsonObject["qType"]?.asString
        }

        assertEquals(listOf("hijack" to "1,28", "return" to "65", "direct" to null), rules)
        assertEquals(
            AppConfig.TAG_PROXY,
            dns.getAsJsonObject("streamSettings").getAsJsonObject("sockopt")["dialerProxy"].asString,
        )
    }
}
