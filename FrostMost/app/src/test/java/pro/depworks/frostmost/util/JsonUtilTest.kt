package pro.depworks.frostmost.util

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class JsonUtilTest {

    @Test
    fun toJsonPrettyKeepsNumbersOfConfigArrayElements() {
        val configs = JsonUtil.fromJson(
            """[{"port":443,"tolerance":0.4,"offset":-0.5,"timestamp":1700000000000,"name":"0.4"}]""",
            Array<Any>::class.java
        )

        val output = JsonParser.parseString(JsonUtil.toJsonPretty(configs!![0])).asJsonObject

        assertEquals("443", output["port"].asString)
        assertEquals("0.4", output["tolerance"].asString)
        assertEquals("-0.5", output["offset"].asString)
        assertEquals("1700000000000", output["timestamp"].asString)
        assertEquals("0.4", output["name"].asString)
    }

    /** The core refuses `443.0` where it wants a whole number, and a link must keep its `&` and `=`. */
    @Test
    fun toJsonPrettyWritesWhatTheCoreAccepts() {
        val source = linkedMapOf(
            "port" to 443.0,
            "share" to 0.5,
            "large" to 1700000000000L,
            "path" to "/a?b=1&c=<d>'",
            "none" to null,
            "list" to listOf(1.0, 2.5),
        )

        assertEquals(
            """
            {
              "port": 443,
              "share": 0.5,
              "large": 1700000000000,
              "path": "/a?b=1&c=<d>'",
              "list": [
                1,
                2.5
              ]
            }
            """.trimIndent(),
            JsonUtil.toJsonPretty(source)
        )
        assertEquals(null, JsonUtil.toJsonPretty(null))
    }

    /** The check of all servers writes a configuration for each of them, several at a time. */
    @Test
    fun toJsonPrettyGivesTheSameFromSeveralThreads() {
        val source = mapOf("port" to 443.0, "nested" to mapOf("share" to 0.5))
        val expected = JsonUtil.toJsonPretty(source)

        val results = (1..200).toList().parallelStream().map { JsonUtil.toJsonPretty(source) }.toList()

        assertEquals(setOf(expected), results.toSet())
    }
}
