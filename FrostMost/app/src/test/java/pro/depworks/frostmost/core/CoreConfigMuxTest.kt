package pro.depworks.frostmost.core

import android.content.Context
import android.content.res.AssetManager
import android.text.TextUtils
import android.util.Log
import com.google.gson.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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

/** The Mux settings of the generated configuration, in the form the core reads: `settings.multiplex`. */
class CoreConfigMuxTest : MmkvStorageTestCase() {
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
        settingsValues[AppConfig.PREF_MUX_ENABLED] = "true"
        settingsValues[AppConfig.PREF_MUX_CONCURRENCY] = "16"
        settingsValues[AppConfig.PREF_MUX_XUDP_CONCURRENCY] = "4"
        settingsValues[AppConfig.PREF_MUX_XUDP_QUIC] = "allow"
    }

    private fun proxy(type: EConfigType = EConfigType.VLESS, change: ProfileItem.() -> Unit = {}): JsonObject {
        val profile = ProfileItem.create(type).apply {
            remarks = "test"
            server = "192.0.2.1"
            serverPort = "443"
            password = "b831381d-6324-4d53-ad4f-8cda48b30811"
            method = if (type == EConfigType.VMESS) "auto" else "none"
            network = "tcp"
            change()
        }
        val result = mockStatic(Log::class.java).use {
            mockStatic(TextUtils::class.java).use { text ->
                text.`when`<Boolean> { TextUtils.isEmpty(any()) }.thenAnswer { it.getArgument<CharSequence>(0).isEmpty() }
                CoreConfigManager.getV2rayConfig(context, "server", profile)
            }
        }
        assertTrue(result.status, result.errorMessage)
        val outbounds = checkNotNull(JsonUtil.parseString(result.content)).asJsonObject.getAsJsonArray("outbounds")
        outbounds.forEach { assertFalse(it.asJsonObject.has("mux")) }
        return outbounds.first().asJsonObject
    }

    private fun JsonObject.multiplex(): JsonObject? = getAsJsonObject("settings").getAsJsonObject("multiplex")

    @Test
    fun vlessAndVmessCarryTheStoredPoolSizes() {
        for (type in listOf(EConfigType.VLESS, EConfigType.VMESS)) {
            val multiplex = checkNotNull(proxy(type).multiplex())

            assertEquals(16, multiplex["maxInnerConns"].asInt)
            assertEquals(4, multiplex["xudpMaxInnerConns"].asInt)
            assertEquals("allow", multiplex["xudpProxyUDP443"].asString)
        }
    }

    @Test
    fun visionFlowMultiplexesOnlyUdp() {
        val multiplex = checkNotNull(proxy { flow = "xtls-rprx-vision" }.multiplex())

        assertEquals(0, multiplex["maxInnerConns"].asInt)
        assertEquals(4, multiplex["xudpMaxInnerConns"].asInt)
    }

    @Test
    fun zeroTcpMeansTheDefaultAndNegativeTurnsAPoolOff() {
        settingsValues[AppConfig.PREF_MUX_CONCURRENCY] = "0"
        settingsValues[AppConfig.PREF_MUX_XUDP_CONCURRENCY] = "-1"
        val multiplex = checkNotNull(proxy().multiplex())
        assertEquals(8, multiplex["maxInnerConns"].asInt)
        assertEquals(0, multiplex["xudpMaxInnerConns"].asInt)

        settingsValues[AppConfig.PREF_MUX_CONCURRENCY] = "-1"
        assertEquals(null, proxy().multiplex())
    }

    @Test
    fun noMultiplexWhenTurnedOffOrNotSupported() {
        assertEquals(null, proxy { network = "xhttp" }.multiplex())
        assertEquals(null, proxy(EConfigType.TROJAN).multiplex())
        settingsValues[AppConfig.PREF_MUX_ENABLED] = "false"
        assertEquals(null, proxy().multiplex())
    }
}
