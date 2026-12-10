package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Base64

/**
 * The `split` deep link transports an http(s) URL to an app-bypass list in its Base64URL payload. Only
 * that host decodes to an address here, and only an http(s) URL is accepted — the same transport
 * contract as `add`/`crypt`, tightened to addresses the downloader may fetch.
 */
class SplitDeepLinkTest {
    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun parse(value: String, scheme: String? = "fmost") =
        ImportClassifier.parseSplitDeepLink(scheme, "split", "/${encode(value)}")

    @Test
    fun acceptsHttpAndHttpsUrls() {
        assertEquals("https://example.com/list", parse("https://example.com/list"))
        assertEquals("http://example.com/list", parse("http://example.com/list"))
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
            assertNull(parse(value), "split should reject: $value")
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
        assertNull(parse("https://example.com/list", scheme = "http"))
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "add", "/${encode("https://e.c/l")}"))
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", null, null))
    }
}
