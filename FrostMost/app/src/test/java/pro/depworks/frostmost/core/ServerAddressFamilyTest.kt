package pro.depworks.frostmost.core

import com.google.gson.Gson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.dto.V2rayConfig.OutboundBean

/** Over UDP the core takes one address at random and tries no other, so it must be offered one family at a time. */
class ServerAddressFamilyTest {
    private fun sockopt(json: String, preferIpv6: Boolean = false) =
        Gson().fromJson(json, OutboundBean::class.java).also { chooseAddressFamily(it, preferIpv6) }.ensureSockopt()

    @Test
    fun aTcpServerIsTriedOverBothFamilies() {
        val chosen = sockopt("""{"tag":"proxy","protocol":"vless","streamSettings":{"network":"tcp"}}""", preferIpv6 = true)
        assertEquals("UseIP", chosen.domainStrategy)
        assertEquals(true, chosen.happyEyeballs?.prioritizeIPv6)
    }

    @Test
    fun aUdpServerTakesTheOtherFamilyOnlyWithoutThePreferredOne() {
        listOf(
            """{"tag":"proxy","protocol":"hysteria","streamSettings":{"network":"hysteria"}}""",
            """{"tag":"proxy","protocol":"vmess","streamSettings":{"network":"kcp"}}""",
            """{"tag":"proxy","protocol":"wireguard"}""",
            """{"tag":"proxy","protocol":"vless","streamSettings":{"network":"xhttp","security":"tls","tlsSettings":{"alpn":["h3"]}}}""",
        ).forEach { json ->
            assertEquals("UseIPv4v6", sockopt(json).domainStrategy, json)
            assertEquals("UseIPv6v4", sockopt(json, preferIpv6 = true).domainStrategy, json)
            assertNull(sockopt(json).happyEyeballs, json)
        }
    }

    @Test
    fun xhttpIsUdpOnlyWhenNothingButHttp3IsAllowed() {
        val json = """{"tag":"proxy","protocol":"vless","streamSettings":{"network":"xhttp","security":"tls","tlsSettings":{"alpn":["h3","h2"]}}}"""
        assertEquals("UseIP", sockopt(json).domainStrategy)
    }
}
