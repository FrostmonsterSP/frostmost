package pro.depworks.frostmost.util

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.LOOPBACK
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.dto.UrlContentRequest
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.IDN
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.TimeUnit

/** What a request brought: a caller that must tell a missing page from a failed request needs both. */
sealed interface UrlContent {
    data class Body(val text: String) : UrlContent
    data class HttpError(val code: Int) : UrlContent
    data object Unreachable : UrlContent
}

object HttpUtil {

    /**
     * Converts the domain part of a URL string to its IDN (Punycode, ASCII Compatible Encoding) format.
     *
     * For example, a URL like "https://例子.中国/path" will be converted to "https://xn--fsqu00a.xn--fiqs8s/path".
     *
     * @param str The URL string to convert (can contain non-ASCII characters in the domain).
     * @return The URL string with the domain part converted to ASCII-compatible (Punycode) format.
     */
    fun toIdnUrl(str: String): String {
        val url = URL(str)
        val host = url.host
        val asciiHost = IDN.toASCII(url.host, IDN.ALLOW_UNASSIGNED)
        if (host != asciiHost) {
            return str.replace(host, asciiHost)
        } else {
            return str
        }
    }

    /**
     * Converts a Unicode domain name to its IDN (Punycode, ASCII Compatible Encoding) format.
     * If the input is an IP address or already an ASCII domain, returns the original string.
     *
     * @param domain The domain string to convert (can include non-ASCII internationalized characters).
     * @return The domain in ASCII-compatible (Punycode) format, or the original string if input is an IP or already ASCII.
     */
    fun toIdnDomain(domain: String): String {
        // Return as is if it's a pure IP address (IPv4 or IPv6)
        if (Utils.isPureIpAddress(domain)) {
            return domain
        }

        // Return as is if already ASCII (English domain or already punycode)
        if (domain.all { it.code < 128 }) {
            return domain
        }

        // Otherwise, convert to ASCII using IDN
        return IDN.toASCII(domain, IDN.ALLOW_UNASSIGNED)
    }

    /**
     * Resolves a hostname to an IP address, returns original input if it's already an IP
     *
     * @param host The hostname or IP address to resolve
     * @param ipv6Preferred Whether to prefer IPv6 addresses, defaults to false
     * @return The resolved IP address or the original input (if it's already an IP or resolution fails)
     */
    fun resolveHostToIP(host: String, ipv6Preferred: Boolean = false): List<String>? {
        try {
            // If it's already an IP address, return it as a list
            if (Utils.isPureIpAddress(host)) {
                return null
            }

            // Get all IP addresses
            val addresses = InetAddress.getAllByName(host)
            if (addresses.isEmpty()) {
                return null
            }

            // Sort addresses based on preference
            val sortedAddresses = if (ipv6Preferred) {
                addresses.sortedWith(compareByDescending { it is Inet6Address })
            } else {
                addresses.sortedWith(compareBy { it is Inet6Address })
            }

            val ipList = sortedAddresses.mapNotNull { it.hostAddress }

            LogUtil.i(AppConfig.TAG, "Resolved IPs for $host: ${ipList.joinToString()}")

            return ipList
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to resolve host to IP", e)
            return null
        }
    }


    /**
     * Retrieves the content of a URL as a string.
     *
     * @param url The URL to fetch content from.
     * @param timeout The timeout value in milliseconds.
     * @param httpPort The HTTP port to use.
     * @param httpsOnly Refuse a URL that is not HTTPS and any redirect that leaves HTTPS.
     * @return The content of the URL as a string.
     */
    fun getUrlContent(request: UrlContentRequest, httpsOnly: Boolean = false): String? =
        (fetchUrl(request, httpsOnly) as? UrlContent.Body)?.text

    /** Like [getUrlContent], but names the failure. */
    fun fetchUrl(request: UrlContentRequest, httpsOnly: Boolean = false): UrlContent {
        val url = request.url ?: return UrlContent.Unreachable
        if (httpsOnly && !url.startsWith("https://", ignoreCase = true)) return UrlContent.Unreachable
        val client = buildOkHttpClient(request.timeout, request.httpPort, request.proxyUsername, request.proxyPassword, followRedirects = true, httpsOnly = httpsOnly)
        val requestBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Connection", "close")
        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    LogUtil.w(AppConfig.TAG, "Failed to get URL content, code=${response.code}")
                    return UrlContent.HttpError(response.code)
                }
                return UrlContent.Body(response.body.string())
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to get URL content", e)
        }
        return UrlContent.Unreachable
    }

    /**
     * Retrieves the content of a URL as a string with a custom User-Agent header.
     *
     * The custom request headers belong to the origin the user configured. Once a redirect leaves
     * that origin (scheme, host or port), they are no longer sent, also if the chain comes back.
     * A redirect from HTTPS to HTTP is refused.
     *
     * @param url The URL to fetch content from.
     * @param timeout The timeout value in milliseconds.
     * @param httpPort The HTTP port to use.
     * @param onResponseHeaders Receives the headers of the successful response that produced the returned content.
     * @return The content of the URL as a string.
     * @throws IOException If an I/O error occurs.
     */
    @Throws(IOException::class)
    fun getUrlContentWithUserAgent(
        request: UrlContentRequest,
        onResponseHeaders: ((Headers) -> Unit)? = null
    ): String {
        var currentUrl = request.url
        var redirects = 0
        val maxRedirects = 3
        val configuredOrigin = request.url?.let(::originOf)
        var sendCustomHeaders = true

        while (redirects++ < maxRedirects) {
            if (currentUrl == null) continue
            val client = buildOkHttpClient(request.timeout, request.httpPort, request.proxyUsername, request.proxyPassword, followRedirects = false)
            val finalUserAgent = if (request.userAgent.isNullOrBlank()) {
                // Identifies this app to servers that asked. It names the fork, not upstream: a
                // FrostMost request must not report itself as the upstream app.
                "${BuildConfig.FORK_APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
            } else {
                request.userAgent
            }
            val requestBuilder = Request.Builder()
                .url(currentUrl)
                .get()
                .header("User-agent", finalUserAgent)
                .header("Connection", "close")

            applyEmbeddedBasicAuthHeader(currentUrl, requestBuilder)


            // Fail closed: headers go out only while the hop's origin is known and equals the configured one.
            if (sendCustomHeaders && (configuredOrigin == null || originOf(currentUrl) != configuredOrigin)) {
                sendCustomHeaders = false
                LogUtil.d(AppConfig.TAG, "Redirect left the subscription origin, custom headers dropped")
            }
            if (sendCustomHeaders) {
                val headersMap = JsonUtil.parseHeadersToMap(request.requestHeaders)
                for ((key, value) in headersMap) {
                    try {
                        requestBuilder.header(key, value)
                    } catch (_: IllegalArgumentException) {
                    }
                }
            }


            client.newCall(requestBuilder.build()).execute().use { response ->
                when {
                    response.isRedirect -> {
                        val location = response.header("Location")
                        if (location.isNullOrEmpty()) {
                            throw IOException("Redirect location not found")
                        }
                        val next = resolveLocation(currentUrl, location)
                        if (next.isNullOrEmpty()) {
                            throw IOException("Failed to resolve redirect location")
                        }
                        // A subscription asked over HTTPS must not be read over a channel anyone can rewrite.
                        if (isHttps(currentUrl) && !isHttps(next)) {
                            throw IOException("Redirect from HTTPS to HTTP refused")
                        }
                        currentUrl = next
                        continue
                    }

                    response.isSuccessful -> {
                        onResponseHeaders?.invoke(response.headers)
                        return response.body?.string() ?: ""
                    }

                    else -> {
                        throw IOException("Request failed with status code ${response.code}")
                    }
                }
            }
        }
        throw IOException("Too many redirects")
    }

    private fun applyEmbeddedBasicAuthHeader(rawUrl: String, requestBuilder: Request.Builder) {
        val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return
        parsed.userInfo?.let { userInfo ->
            val colon = userInfo.indexOf(':')
            val user = runCatching {
                Utils.decodeURIComponent(if (colon >= 0) userInfo.substring(0, colon) else userInfo)
            }.getOrDefault(if (colon >= 0) userInfo.substring(0, colon) else userInfo)
            val pass = runCatching {
                Utils.decodeURIComponent(if (colon >= 0) userInfo.substring(colon + 1) else "")
            }.getOrDefault(if (colon >= 0) userInfo.substring(colon + 1) else "")
            requestBuilder.header("Authorization", Credentials.basic(user, pass))
        }
    }

    private fun buildOkHttpClient(
        timeout: Int,
        httpPort: Int,
        proxyUsername: String?,
        proxyPassword: String?,
        followRedirects: Boolean,
        httpsOnly: Boolean = false
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeout.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(timeout.toLong(), TimeUnit.MILLISECONDS)
            .followRedirects(followRedirects)
            // Without SSL redirects OkHttp returns an HTTPS -> HTTP redirect as the response,
            // which is not successful, so an HTTPS-only fetch fails instead of downgrading.
            .followSslRedirects(followRedirects && !httpsOnly)

        if (httpPort != 0) {
            builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(LOOPBACK, httpPort)))
            if (!proxyUsername.isNullOrBlank() && !proxyPassword.isNullOrBlank()) {
                val credentials = Credentials.basic(proxyUsername, proxyPassword)
                builder.proxyAuthenticator { _, response ->
                    val request = response.request
                    // The proxy is party to a CONNECT (OkHttp also calls this with a synthetic 407
                    // before it opens the tunnel) and to a plain HTTP request. A 407 on an HTTPS
                    // request comes from the origin through the tunnel: the proxy never sees it.
                    val proxyIsParty = request.method == "CONNECT" || !request.isHttps
                    if (!proxyIsParty || request.header("Proxy-Authorization") != null) {
                        null
                    } else {
                        request.newBuilder().header("Proxy-Authorization", credentials).build()
                    }
                }
                // A plain HTTP request that the proxy authorized can be redirected to HTTPS, and
                // OkHttp repeats its headers. Network interceptors run for the tunnelled request
                // only (not for CONNECT), so the origin behind the tunnel never gets the password.
                builder.addNetworkInterceptor { chain ->
                    val request = chain.request()
                    chain.proceed(
                        if (request.isHttps) request.newBuilder().removeHeader("Proxy-Authorization").build() else request
                    )
                }
            }
        }

        return builder.build()
    }

    /** The scheme, host and effective port of [url], or null when it does not parse. */
    private fun originOf(url: String): String? {
        // The same parser OkHttp sends the request with, so the origin checked is the origin contacted.
        val parsed = url.toHttpUrlOrNull() ?: return null
        return "${parsed.scheme}://${parsed.host}:${parsed.port}"
    }

    private fun isHttps(url: String): Boolean = url.toHttpUrlOrNull()?.isHttps == true

    private fun resolveLocation(baseUrl: String, raw: String): String? =
        baseUrl.toHttpUrlOrNull()?.resolve(raw)?.toString()

    fun downloadToFile(
        request: UrlContentRequest,
        targetFile: File,
        httpsOnly: Boolean = false,
        checkActive: (() -> Unit)? = null,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null,
    ): Boolean {
        val url = request.url ?: return false
        if (httpsOnly && !url.startsWith("https://", ignoreCase = true)) return false
        val client = buildOkHttpClient(request.timeout, request.httpPort, request.proxyUsername, request.proxyPassword, followRedirects = true, httpsOnly = httpsOnly)
        val requestBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Connection", "close")

        return try {
            checkActive?.invoke()
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    // No URL: a query or path can carry a token.
                    LogUtil.w(AppConfig.TAG, "Failed to download file, code=${response.code}")
                    return false
                }
                val total = response.body.contentLength()
                var downloaded = 0L
                response.body.byteStream().use { input ->
                    targetFile.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            checkActive?.invoke()
                            val count = input.read(buffer)
                            if (count == -1) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            onProgress?.invoke(downloaded, total)
                        }
                    }
                }
                true
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to download file", e)
            false
        }
    }
}
