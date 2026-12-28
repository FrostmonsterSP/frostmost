package pro.depworks.frostmost.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Custom JSON of the formats released clients accepted, rewritten into the one the core reads. */
class LegacyOutboundFormatTest {
    private fun upgraded(outbound: String): JsonObject {
        val json = JsonParser.parseString("""{"outbounds":[$outbound]}""").asJsonObject
        LegacyOutboundFormat.upgrade(json)
        return json.getAsJsonArray("outbounds").first().asJsonObject
    }

    private fun assertUpgrades(legacy: String, expected: String) =
        assertEquals(JsonParser.parseString(expected), upgraded(legacy))

    @Test
    fun vnextBecomesFlatSettings() = assertUpgrades(
        """{"protocol":"vless","settings":{"vnext":[{"address":"a.example","port":443,
            "users":[{"id":"u","encryption":"none","flow":"xtls-rprx-vision","level":8}]}]}}""",
        """{"protocol":"vless","settings":{"address":"a.example","port":443,
            "id":"u","encryption":"none","flow":"xtls-rprx-vision","level":8}}""",
    )

    @Test
    fun serversBecomeFlatSettings() {
        assertUpgrades(
            """{"protocol":"shadowsocks","settings":{"servers":[{"address":"a.example","port":8388,
                "method":"aes-256-gcm","password":"p"}]}}""",
            """{"protocol":"shadowsocks","settings":{"address":"a.example","port":8388,
                "method":"aes-256-gcm","password":"p"}}""",
        )
        assertUpgrades(
            """{"protocol":"socks","settings":{"servers":[{"address":"a.example","port":1080,
                "users":[{"user":"n","pass":"p"}]}]}}""",
            """{"protocol":"socks","settings":{"address":"a.example","port":1080,"user":"n","pass":"p"}}""",
        )
    }

    @Test
    fun outboundMuxMovesIntoTheSettings() = assertUpgrades(
        """{"protocol":"vmess","settings":{"address":"a.example","port":443,"id":"u"},
            "mux":{"enabled":true,"concurrency":8,"xudpConcurrency":16,"xudpProxyUDP443":"skip"}}""",
        """{"protocol":"vmess","settings":{"address":"a.example","port":443,"id":"u",
            "multiplex":{"maxInnerConns":8,"xudpMaxInnerConns":16,"xudpProxyUDP443":"skip"}}}""",
    )

    @Test
    fun disabledMuxIsDropped() = assertUpgrades(
        """{"protocol":"vless","settings":{"id":"u"},"mux":{"enabled":false,"concurrency":-1}}""",
        """{"protocol":"vless","settings":{"id":"u"}}""",
    )

    /** Several endpoints were already refused by the core; its own message must still be the one shown. */
    @Test
    fun whatCannotBeConvertedIsLeftAsItWas() {
        val several = """{"protocol":"vless","settings":{"vnext":[{"address":"a"},{"address":"b"}]}}"""
        assertUpgrades(several, several)
        val dns = """{"protocol":"dns","settings":{"servers":["1.1.1.1"]}}"""
        assertUpgrades(dns, dns)
    }
}
