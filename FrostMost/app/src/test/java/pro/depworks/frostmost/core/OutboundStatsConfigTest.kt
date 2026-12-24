package pro.depworks.frostmost.core

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OutboundStatsConfigTest {
    private fun enabled(json: String) =
        JsonParser.parseString(json).asJsonObject.also(CoreConfigManager::enableOutboundStats)

    private val system = """"system":{"statsOutboundUplink":true,"statsOutboundDownlink":true}"""

    @Test
    fun countersAreAddedToAConfigurationWithoutThem() {
        assertEquals(JsonParser.parseString("""{"stats":{},"policy":{$system}}"""), enabled("{}"))
    }

    @Test
    fun theUsersPolicyIsKept() {
        assertEquals(
            JsonParser.parseString(
                """{"stats":{},"policy":{"levels":{"0":{"connIdle":60}},
                    "system":{"statsInboundUplink":true,"statsOutboundUplink":true,"statsOutboundDownlink":true}}}""",
            ),
            enabled(
                """{"policy":{"levels":{"0":{"connIdle":60}},
                    "system":{"statsInboundUplink":true,"statsOutboundUplink":false}}}""",
            ),
        )
    }

    @Test
    fun malformedSectionsAreReplaced() {
        assertEquals(
            JsonParser.parseString("""{"stats":{},"policy":{$system}}"""),
            enabled("""{"stats":null,"policy":[]}"""),
        )
    }
}
