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

    private fun config(guid: String): JsonObject {
        val result = mockStatic(Log::class.java).use {
            mockStatic(TextUtils::class.java).use { text ->
                text.`when`<Boolean> { TextUtils.isEmpty(any()) }.thenAnswer { it.getArgument<CharSequence>(0).isEmpty() }
                CoreConfigManager.getV2rayConfig(context, guid)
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
}
