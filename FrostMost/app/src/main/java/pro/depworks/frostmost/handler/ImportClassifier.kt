package pro.depworks.frostmost.handler

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.fmt.WireguardFmt
import pro.depworks.frostmost.util.Utils
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64

/** What a piece of imported text is. */
sealed interface ImportKind {
    data class Subscription(val url: String) : ImportKind
    data object Config : ImportKind
    data object Routing : ImportKind
    data object Invalid : ImportKind
}

/** A validated address taken from a deep link. */
data class DeepLinkRequest(val url: String)

/** Pure classification of imported input and deep links; no storage, no Android types. */
object ImportClassifier {
    private const val HOST_INSTALL_SUB = "install-sub"
    private const val HOST_INSTALL_CONFIG = "install-config"

    /** `fmost://add/{base64url}`: import a config or subscription link, validated like install-config. */
    const val HOST_ADD = "add"

    /**
     * `fmost://crypt/{base64url}`: reserved for encrypted subscriptions. Its payload is accepted with
     * [HOST_ADD]'s address contract today. Base64URL here is transport encoding only — not encryption —
     * so the payload must never be treated as protected. A future encrypted format will be a separate,
     * versioned contract; when it lands, this host will validate against that contract instead.
     */
    const val HOST_CRYPT = "crypt"

    /** `fmost://routing/{base64url}`: import routing rules (wired in a later task). */
    const val HOST_ROUTING = "routing"

    /** `fmost://split/{base64url}`: split-app package list (wired in a later task). */
    const val HOST_SPLIT = "split"

    /** Deep-link scheme the new hosts ride on; mirrors `fork.linkScheme` (the manifest `${linkScheme}`). */
    private const val LINK_SCHEME = "fmost"

    /** The four new payload hosts. Their payload travels Base64URL-encoded in the link path. */
    val payloadHosts: Set<String> = setOf(HOST_ADD, HOST_CRYPT, HOST_ROUTING, HOST_SPLIT)

    // Link schemes importBatchConfig parses (ProfileConfigManager.configFmtParsers plus v2rayn://).
    // hysteria:// is deliberately absent: parseConfig does not handle it.
    private val configSchemes: List<String> = listOf(
        AppConfig.VMESS, AppConfig.SHADOWSOCKS, AppConfig.SOCKS, AppConfig.SOCKS4, AppConfig.SOCKS5,
        AppConfig.TROJAN, AppConfig.VLESS, AppConfig.WIREGUARD, AppConfig.HYSTERIA2, AppConfig.HY2,
        AppConfig.V2RAYNFMTS,
    )

    /**
     * @param decode base64 decoder returning an empty string on failure; injectable because
     * the default one needs the Android framework.
     */
    fun classify(text: String, decode: (String) -> String = Utils::decode): ImportKind {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ImportKind.Invalid

        // Before JSON: "[Interface]" starts with a bracket too.
        if (WireguardFmt.isConfFile(trimmed)) return ImportKind.Config
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return classifyJson(trimmed)

        classifyLines(trimmed)?.let { return it }

        // Same order as importBatchConfig: a base64 payload holding links or URLs.
        val decoded = decode(trimmed).trim()
        if (decoded.isNotEmpty()) classifyLines(decoded)?.let { return it }
        return ImportKind.Invalid
    }

    /**
     * install-sub accepts only http(s); install-config accepts http(s) and protocol links.
     * Anything else (including javascript:) is rejected.
     */
    fun parseDeepLink(host: String?, urlParam: String?): DeepLinkRequest? {
        val url = urlParam?.trim()
        if (url.isNullOrEmpty()) return null
        val accepted = when (host) {
            HOST_INSTALL_SUB -> isHttpUrl(url)
            HOST_INSTALL_CONFIG -> isImportableLink(url)
            else -> false
        }
        return if (accepted) DeepLinkRequest(url) else null
    }

    /**
     * Decodes and validates the payload of an `add` or `crypt` deep link, i.e.
     * `fmost://add/{base64url}` or `fmost://crypt/{base64url}`. The payload is the transported
     * address and is accepted only when it is an http(s) URL or a config link — the same set
     * install-config accepts — so forbidden schemes such as `javascript:`, `file:`, `content:`,
     * `data:`, and `intent:` are rejected before the address reaches the importer.
     *
     * Returns the validated address, or null when the link is malformed, carries an unknown
     * scheme or host, or its payload is not an acceptable address. Importing the address still
     * goes through the ordinary [classify]/openLink path; this function only validates.
     */
    fun parseImportPayloadDeepLink(scheme: String?, host: String?, encodedPath: String?): String? {
        if (host != HOST_ADD && host != HOST_CRYPT) return null
        val payload = parsePayloadDeepLink(scheme, host, encodedPath) ?: return null
        return payload.takeIf { isImportableLink(it) }
    }

    /**
     * Decodes and validates the payload of a `routing` deep link, i.e. `fmost://routing/{base64url}`.
     * The payload is an http(s) URL to a ruleset file the importer downloads, so only http(s) is
     * accepted — forbidden schemes such as `javascript:`, `file:`, `content:`, `data:`, and `intent:`
     * are rejected before the address reaches the downloader.
     *
     * Returns the validated URL, or null when the link is malformed, carries a wrong scheme or host,
     * or its payload is not an http(s) URL.
     */
    fun parseRoutingDeepLink(scheme: String?, host: String?, encodedPath: String?): String? {
        if (host != HOST_ROUTING) return null
        val payload = parsePayloadDeepLink(scheme, host, encodedPath) ?: return null
        return payload.takeIf { isHttpUrl(it) }
    }

    /**
     * Decodes and validates the payload of a `split` deep link, i.e. `fmost://split/{base64url}`.
     * The payload is an HTTPS URL to a text file holding Android package names, one per line. The list decides which
     * apps go around the VPN, so plain HTTP, which anyone on the way can rewrite, is refused like every other scheme.
     *
     * Returns the validated URL, or null when the link is malformed, carries a wrong scheme or host,
     * or its payload is not an HTTPS URL.
     */
    fun parseSplitDeepLink(scheme: String?, host: String?, encodedPath: String?): String? {
        if (host != HOST_SPLIT) return null
        val payload = parsePayloadDeepLink(scheme, host, encodedPath) ?: return null
        return payload.takeIf { isHttpUrl(it) && it.startsWith("https://", ignoreCase = true) }
    }

    /**
     * Decodes the payload of a new-host deep link (`fmost://add/{base64url}` and its siblings) into
     * the transported string, or null when the link is not a valid new-host link.
     *
     * The four hosts (`add`, `crypt`, `routing`, `split`) share one transport contract: the payload
     * is the UTF-8 bytes of the transported string, Base64URL-encoded with padding removed, and sits
     * in the path's single segment. For `crypt` Base64URL is transport encoding only — not encryption;
     * its current contract is byte-for-byte the same as `add`, and a future encrypted format will need
     * its own versioned contract. Base64URL must never be treated as a protected transfer.
     *
     * Strictness: the payload is decoded exactly once; no URL-decoding is applied afterwards and it is
     * never treated as form-urlencoded. Only one leading `/` is stripped from [encodedPath]; a second
     * segment is an error (the URL-safe alphabet never contains `/`). An empty payload, invalid
     * Base64URL, a wrong [scheme], or an unknown [host] all yield null. Decoded bytes are read as strict
     * UTF-8 (malformed sequences are rejected, never substituted).
     */
    fun parsePayloadDeepLink(scheme: String?, host: String?, encodedPath: String?): String? {
        if (scheme != LINK_SCHEME || host !in payloadHosts || encodedPath == null) return null
        if (!encodedPath.startsWith("/")) return null
        val segment = encodedPath.substring(1)
        if (segment.isEmpty() || '/' in segment) return null
        val bytes = try {
            Base64.getUrlDecoder().decode(segment)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return try {
            strictUtf8Decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            null
        }
    }

    /** UTF-8 that rejects, rather than replaces, malformed sequences. */
    private val strictUtf8Decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)

    private fun isConfigLink(line: String): Boolean =
        configSchemes.any { line.startsWith(it, ignoreCase = it == AppConfig.V2RAYNFMTS) }

    /** http(s) URL or a config link: the set install-config, `add`, and `crypt` accept. */
    private fun isImportableLink(text: String): Boolean = isHttpUrl(text) || hasConfigLink(text)

    private fun hasConfigLink(text: String): Boolean = text.lineSequence().any { isConfigLink(it.trim()) }

    /** Null when no line is an http(s) URL or a config link. */
    private fun classifyLines(text: String): ImportKind? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size == 1 && isHttpUrl(lines[0])) return ImportKind.Subscription(lines[0])
        // Several lines, or a URL among other text: Config keeps batch import (links and
        // subscription URLs in one paste) working through importBatchConfig.
        if (lines.any { isHttpUrl(it) || isConfigLink(it) }) return ImportKind.Config
        return null
    }

    private fun isHttpUrl(value: String): Boolean {
        if (value.any { it.isWhitespace() }) return false
        return try {
            val uri = URI(value)
            (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) && !uri.host.isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun classifyJson(text: String): ImportKind {
        val root = try {
            JsonParser.parseString(text)
        } catch (_: Exception) {
            return ImportKind.Invalid
        }
        return when {
            root is JsonObject -> ImportKind.Config
            root is JsonArray && isRoutingArray(root) -> ImportKind.Routing
            root is JsonArray -> ImportKind.Config
            else -> ImportKind.Invalid
        }
    }

    private fun isRoutingArray(array: JsonArray): Boolean =
        array.size() > 0 && array.all { it is JsonObject && it.has("outboundTag") }
}
