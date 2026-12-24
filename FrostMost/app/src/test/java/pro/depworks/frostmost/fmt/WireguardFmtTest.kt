package pro.depworks.frostmost.fmt

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.handler.ImportClassifier
import pro.depworks.frostmost.handler.ImportKind

class WireguardFmtTest {
    private fun conf(endpoint: String = "vpn.example.com:51820") = """
        [Interface]
        PrivateKey = cHJpdmF0ZQ==
        Address = 10.0.0.2/32
        DNS = 1.1.1.1
        MTU = 1280

        [Peer]
        PublicKey = cHVibGlj
        AllowedIPs = 0.0.0.0/0
        Endpoint = $endpoint
    """.trimIndent()

    private fun classify(text: String) = ImportClassifier.classify(text) { "" }

    @Test
    fun confFileIsAConfiguration() {
        assertEquals(ImportKind.Config, classify(conf()))
        assertEquals(ImportKind.Config, classify("# my server\n\n" + conf()))
        assertEquals(ImportKind.Config, classify("\uFEFF" + conf().replace("\n", "\r\n")))
        assertEquals(ImportKind.Config, classify(conf().replace("[Interface]", "[interface]")))
    }

    @Test
    fun confWithoutAPeerAndJsonArraysAreNotConfFiles() {
        assertEquals(ImportKind.Invalid, classify("[Interface]\nPrivateKey = a"))
        assertFalse(WireguardFmt.isConfFile("[{\"outbounds\":[]}]"))
        assertEquals(ImportKind.Config, classify("[{\"outbounds\":[]}]"))
    }

    @Test
    fun confFileSurvivesExportAndImport() {
        val parsed = WireguardFmt.parseWireguardConfFile("\uFEFF# c\n" + conf())
        assertEquals("vpn.example.com", parsed.server)
        assertEquals("51820", parsed.serverPort)
        assertEquals("cHJpdmF0ZQ==", parsed.secretKey)
        assertEquals("cHVibGlj", parsed.publicKey)
        assertEquals("10.0.0.2/32", parsed.localAddress)
        assertEquals("1.1.1.1", parsed.remoteDNS)
        assertEquals(1280, parsed.mtu)
    }

    @Test
    fun endpointKeepsAnIpv6Host() {
        val parsed = WireguardFmt.parseWireguardConfFile(conf("[2001:db8::1]:51820"))
        assertEquals("2001:db8::1", parsed.server)
        assertEquals("51820", parsed.serverPort)
    }
}
