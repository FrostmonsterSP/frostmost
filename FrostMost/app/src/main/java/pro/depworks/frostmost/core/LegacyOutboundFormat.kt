package pro.depworks.frostmost.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import pro.depworks.frostmost.util.JsonUtil

/**
 * Rewrites the outbounds of a custom configuration from the form Xray refuses or ignores since 26.12: the endpoint
 * nested under `vnext` or `servers`, and `mux` beside the settings. Subscriptions and saved profiles still carry it.
 * Only the copy given to the core changes; the stored text stays as imported.
 * Remove when FrostMost may drop configurations written for cores older than 26.12.
 */
internal object LegacyOutboundFormat {
    private val nestedKeys = mapOf(
        "vless" to "vnext",
        "vmess" to "vnext",
        "trojan" to "servers",
        "shadowsocks" to "servers",
        "socks" to "servers",
        "http" to "servers",
    )

    fun upgrade(config: JsonObject) {
        val outbounds = config.get("outbounds")?.takeIf { it.isJsonArray }?.asJsonArray ?: return
        for (outbound in outbounds.mapNotNull { it.asObject() }) {
            val protocol = outbound.primitive("protocol")?.asString?.lowercase()
            val nestedKey = nestedKeys[protocol] ?: continue
            val settings = outbound.get("settings").asObject() ?: continue
            flatten(settings, nestedKey)
            if (nestedKey == "vnext") moveMux(outbound, settings)
        }
    }

    /** One endpoint with at most one user is all the core ever took; anything else is left for it to report. */
    private fun flatten(settings: JsonObject, nestedKey: String) {
        val endpoint = settings.get(nestedKey).onlyObject() ?: return
        val users = endpoint.get("users")
        val user = if (users == null) null else users.onlyObject() ?: return
        settings.remove(nestedKey)
        user?.entrySet()?.forEach { settings.add(it.key, it.value) }
        endpoint.entrySet().filter { it.key != "users" }.forEach { settings.add(it.key, it.value) }
    }

    private fun moveMux(outbound: JsonObject, settings: JsonObject) {
        val mux = outbound.remove("mux").asObject() ?: return
        if (settings.has("multiplex") || mux.primitive("enabled")?.asString?.toBoolean() != true) return
        val multiplex = CoreOutboundBuilder.buildMultiplex(
            concurrency = mux.primitive("concurrency")?.asString?.toIntOrNull() ?: 0,
            xudpConcurrency = mux.primitive("xudpConcurrency")?.asString?.toIntOrNull() ?: 0,
            xudpProxyUDP443 = mux.primitive("xudpProxyUDP443")?.asString,
        ) ?: return
        settings.add("multiplex", JsonUtil.parseString(JsonUtil.toJson(multiplex)))
    }

    private fun JsonElement?.asObject(): JsonObject? = this?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonElement?.onlyObject(): JsonObject? =
        this?.takeIf { it.isJsonArray }?.asJsonArray?.takeIf { it.size() == 1 }?.get(0).asObject()

    private fun JsonObject.primitive(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
}
