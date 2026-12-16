package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.nio.charset.CodingErrorAction
import java.util.Base64

/** Mirrors the fmost deep-link payload transport: UTF-8 -> Base64URL without padding. */
class DeepLinkPayloadTest {
    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun parse(host: String?, path: String?, scheme: String? = "fmost") =
        ImportClassifier.parsePayloadDeepLink(scheme, host, path)

    @Test
    fun decodesPayloadForAllFourHosts() {
        val link = "vless://id@host:443#name"
        for (host in listOf("add", "crypt", "routing", "split")) {
            assertEquals(link, parse(host, "/${encode(link)}"), "host=$host")
        }
    }

    @Test
    fun roundTripIsByteEqual() {
        val inputs = listOf(
            "https://example.com/sub",
            "vless://id@host:443?encryption=none#n\u00e4me",
            "ss://YWVzLTI1Ni1nY206dGVzdA@host:8388#tag",
        )
        for (input in inputs) {
            assertEquals(input, parse("add", "/${encode(input)}"))
            assertEquals(input, parse("routing", "/${encode(input)}"))
        }
    }

    @Test
    fun roundTripSurvivesSpecialCharacters() {
        // `+`, `/`, `=`, `%` are legal inside Base64URL payloads; `?`, `#`, `&` survive because
        // the whole payload is transported in the path, never form-urlencoded.
        val input = "https://a.b/x?q=a+b&c=d%2Fe#frag=one/two%25"
        assertEquals(input, parse("add", "/${encode(input)}"))
    }

    @Test
    fun rejectsEmptyPayload() {
        assertNull(parse("add", "/"))
        assertNull(parse("add", ""))
        assertNull(parse("add", null))
    }

    @Test
    fun rejectsInvalidBase64() {
        assertNull(parse("add", "/!!!!"))
        assertNull(parse("add", "/a b"))
    }

    @Test
    fun rejectsInvalidUtf8() {
        val invalid = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x41)
        val path = "/" + Base64.getUrlEncoder().withoutPadding().encodeToString(invalid)
        assertNull(parse("add", path))
    }

    @Test
    fun decodesPayloadExactlyOnce() {
        // A payload whose decoded text looks like more Base64URL must not be decoded a second time.
        val inner = encode("vless://id@h:443#n")
        assertEquals(inner, parse("add", "/${encode(inner)}"))
    }

    @Test
    fun rejectsExtraPathSegments() {
        val link = encode("https://a.b/s")
        assertNull(parse("add", "/$link/extra"))
        assertNull(parse("add", "//$link"))
    }

    @Test
    fun rejectsWrongScheme() {
        val link = encode("https://a.b/s")
        assertNull(parse("add", "/$link", scheme = "http"))
        assertNull(parse("add", "/$link", scheme = "fmostx"))
        assertNull(parse("add", "/$link", scheme = null))
    }

    @Test
    fun rejectsUnknownHost() {
        val link = encode("https://a.b/s")
        assertNull(parse("install-config", "/$link"))
        assertNull(parse("install-sub", "/$link"))
        assertNull(parse("other", "/$link"))
        assertNull(parse(null, "/$link"))
    }

    @Test
    fun strictUtf8RejectsLoneSurrogates() {
        // Cesu-8-style encoded surrogate halves are not valid UTF-8.
        val bytes = byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte()) // U+D800
        val path = "/" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        assertNull(parse("add", path))
    }

    @Test
    fun decoderIsStrict() {
        // Sanity: the production decoder must use REPORT, not REPLACE (checked indirectly above).
        val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        assertEquals("ok", decoder.decode(java.nio.ByteBuffer.wrap("ok".toByteArray(Charsets.UTF_8))).toString())
    }
}