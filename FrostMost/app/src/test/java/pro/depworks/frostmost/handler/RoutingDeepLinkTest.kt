package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Base64

/**
 * The `routing` deep link transports an http(s) URL to a ruleset file in its Base64URL payload. Only
 * that host decodes to an address here, and only an http(s) URL is accepted — the same transport
 * contract as `add`/`crypt`, tightened to addresses the downloader may fetch.
 */
class RoutingDeepLinkTest {
    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun parse(value: String, scheme: String? = "fmost") =
        ImportClassifier.parseRoutingDeepLink(scheme, "routing", "/${encode(value)}")

    @Test
    fun acceptsHttpAndHttpsUrls() {
        assertEquals("https://example.com/rules.json", parse("https://example.com/rules.json"))
        assertEquals("http://example.com/rules", parse("http://example.com/rules"))
    }

    @Test
    fun rejectsForbiddenSchemes() {
        for (value in listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "content://com.android.provider/file",
            "data:text/plain;base64,AAAA",
            "intent://host#Intent;end",
        )) {
            assertNull(parse(value), "routing should reject: $value")
        }
    }

    @Test
    fun rejectsNonUrlPayload() {
        assertNull(parse("vless://id@h:443#n"))
        assertNull(parse("not a url"))
        assertNull(parse("   "))
        assertNull(parse(""))
    }

    @Test
    fun rejectsUnknownSchemeOrHost() {
        assertNull(parse("https://example.com/rules.json", scheme = "http"))
        assertNull(ImportClassifier.parseRoutingDeepLink("fmost", "add", "/${encode("https://e.c/r")}"))
        assertNull(ImportClassifier.parseRoutingDeepLink("fmost", null, null))
    }
}
