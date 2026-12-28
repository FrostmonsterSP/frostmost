package pro.depworks.frostmost.handler

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Synthetic data in the form release 1.1.1 stores it. The release cannot be asked again, so the files never follow a
 * change of the code: a migration must read them as they are.
 */
internal object StoredData {
    private const val ROOT = "/stored-1.1.1"

    fun resource(path: String): String? = javaClass.getResource("$ROOT/$path")?.readText()

    val stores: JsonObject = JsonParser.parseString(checkNotNull(resource("storage.json"))).asJsonObject

    fun store(id: String): Map<String, JsonElement> = stores.getAsJsonObject(id).asMap()

    /** Every value is a string in MMKV; what is not one in the file is JSON the app wrote as text. */
    fun copyTo(id: String, values: MutableMap<String, String>) =
        store(id).forEach { (key, value) -> values[key] = if (value.isJsonPrimitive) value.asString else value.toString() }
}
