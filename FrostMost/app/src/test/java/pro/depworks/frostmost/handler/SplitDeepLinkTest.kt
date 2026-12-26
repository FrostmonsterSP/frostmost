package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.nio.charset.Charset
import java.util.Base64

/**
 * The `split` deep link transports an HTTPS URL to an app-bypass list in its Base64URL payload. Only
 * that host decodes to such a URL — forbidden schemes such as `javascript:`, `file:`, `content:`,
 * `data:`, and `intent:` are rejected before the address reaches the downloader.
 */
class SplitDeepLinkTest {
    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun parse(value: String, scheme: String? = "fmost") =
        ImportClassifier.parseSplitDeepLink(scheme, "split", "/${encode(value)}")

    @Test
    fun acceptsOnlyHttpsUrls() {
        assertEquals("https://example.com/list", parse("https://example.com/list"))
        assertEquals("HTTPS://example.com/list", parse("HTTPS://example.com/list"))
        assertNull(parse("http://example.com/list"))
    }

    @Test
    fun acceptsUrlWithSpecialCharacters() {
        val input = "https://example.com/list?q=a+b&c=d%2Fe#frag=one/two%25"
        assertEquals(input, parse(input))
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

    @Test
    fun rejectsInvalidBase64Url() {
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", "/!!!!"))
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", "/a b"))
    }

    @Test
    fun rejectsInvalidUtf8() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x41)
        val path = "/" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", path))
    }

    @Test
    fun rejectsPathWithoutLeadingSlash() {
        val link = encode("https://example.com/list")
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", link))
    }

    @Test
    fun rejectsEmptyPath() {
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", "/"))
    }

    @Test
    fun rejectsMultiSegmentPath() {
        val link = encode("https://example.com/list")
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", "/$link/extra"))
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", "//$link"))
    }

    @Test
    fun strictDecoderRejectsLoneSurrogates() {
        val bytes = byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte()) // U+D800
        val path = "/" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        assertNull(ImportClassifier.parseSplitDeepLink("fmost", "split", path))
    }
}
