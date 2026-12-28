package pro.depworks.frostmost.core

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The addresses the apps connect to are written down only for someone who asked for a detailed log. */
class AccessLogTest {
    @Test
    fun onlyADetailedLogNamesTheConnections() {
        for (level in listOf(null, "", "warning", "error", "none")) assertEquals("none", accessLog(level), "level $level")
        for (level in listOf("info", "debug", "Info")) assertNull(accessLog(level), "level $level")
    }

    @Test
    fun aConfigurationOfTheUserKeepsWhatItSays() {
        assertEquals("""{"log":{"loglevel":"warning","access":"none"}}""", limited("""{"log":{"loglevel":"warning"}}"""))
        assertEquals("""{"log":{"access":"none"}}""", limited("""{"log":{}}"""))
        assertEquals("""{"log":{"access":"none","loglevel":"warning"}}""", limited("""{"log":{"access":"","loglevel":"warning"}}"""))
        for (kept in listOf(
            """{"log":{"loglevel":"info"}}""",
            """{"log":{"access":"/data/access.log","loglevel":"warning"}}""",
            """{"outbounds":[]}""",
        )) assertEquals(kept, limited(kept))
    }

    private fun limited(config: String) =
        JsonParser.parseString(config).asJsonObject.also(::limitAccessLog).toString()
}
