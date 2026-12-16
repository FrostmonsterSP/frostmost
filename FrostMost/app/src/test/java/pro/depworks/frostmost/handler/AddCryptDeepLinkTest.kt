package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Base64

/**
 * The `add`/`crypt` payload hosts share install-config's address contract: only an http(s) URL or a
 * config link is accepted, and forbidden schemes (`javascript:`, `file:`, `content:`, `data:`,
 * `intent:`) are rejected before the address reaches the importer.
 */
class AddCryptDeepLinkTest {
    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun parse(host: String?, value: String, scheme: String? = "fmost") =
        ImportClassifier.parseImportPayloadDeepLink(scheme, host, "/${encode(value)}")

    @Test
    fun addAcceptsHttpAndHttps() {
        assertEquals("https://a.b/s", parse("add", "https://a.b/s"))
        assertEquals("http://a.b/s", parse("add", "http://a.b/s"))
    }

    @Test
    fun addAcceptsConfigLinks() {
        assertEquals("vless://id@h:443#n", parse("add", "vless://id@h:443#n"))
        assertEquals("trojan://p@h:1#m", parse("add", "trojan://p@h:1#m"))
        assertEquals("hy2://p@h:443#n", parse("add", "hy2://p@h:443#n"))
        assertEquals("socks5://u:p@h:1080", parse("add", "socks5://u:p@h:1080"))
    }

    @Test
    fun cryptAcceptsHttpAndHttps() {
        assertEquals("https://a.b/s", parse("crypt", "https://a.b/s"))
        assertEquals("http://a.b/s", parse("crypt", "http://a.b/s"))
    }

    @Test
    fun cryptAcceptsConfigLinks() {
        assertEquals("vless://id@h:443#n", parse("crypt", "vless://id@h:443#n"))
    }

    @Test
    fun addRejectsForbiddenSchemes() {
        for (value in listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "content://com.android.provider/file",
            "data:text/plain;base64,AAAA",
            "intent://host#Intent;end",
        )) {
            assertNull(parse("add", value), "add should reject: $value")
        }
    }

    @Test
    fun cryptRejectsForbiddenSchemes() {
        for (value in listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "content://com.android.provider/file",
            "data:text/plain;base64,AAAA",
            "intent://host#Intent;end",
        )) {
            assertNull(parse("crypt", value), "crypt should reject: $value")
        }
    }

    @Test
    fun addAndCryptRejectUnknownSchemes() {
        for (host in listOf("add", "crypt")) {
            assertNull(parse(host, "ftp://a.b/file"), "host=$host")
            assertNull(parse(host, "smb://a.b/share"), "host=$host")
            assertNull(parse(host, "not a link at all"), "host=$host")
        }
    }

    @Test
    fun rejectsEmptyOrBlankPayload() {
        assertNull(parse("add", ""))
        assertNull(parse("crypt", ""))
        assertNull(parse("add", "   "))
    }

    @Test
    fun onlyAddAndCryptAreImportPayloadHosts() {
        // routing and split are wired in later tasks; this parser handles neither.
        assertNull(parse("routing", "https://a.b/s"))
        assertNull(parse("split", "https://a.b/s"))
        assertNull(parse("install-config", "https://a.b/s"))
        assertNull(parse("install-sub", "https://a.b/s"))
    }

    @Test
    fun rejectsWrongSchemeOrMissingHost() {
        assertNull(parse("add", "https://a.b/s", scheme = "http"))
        assertNull(ImportClassifier.parseImportPayloadDeepLink("fmost", null, null))
    }
}
