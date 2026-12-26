package pro.depworks.frostmost.util

import android.util.Log
import okhttp3.Credentials
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.util.Collections
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

/**
 * The credentials of the local proxy belong to the proxy. They must never reach the origin behind it,
 * not inside an established TLS tunnel and not after a redirect from plain HTTP to HTTPS.
 *
 * The origins speak real TLS with a self-signed test certificate (`resources/tls`, CN=localhost, SAN
 * 127.0.0.1) that the JVM trusts through the standard trust store properties for the length of the class.
 * The proxy is a minimal HTTP proxy: it answers 407 until it sees the credentials, then forwards a
 * plain request to [ProxyServer.onPlain] or tunnels a CONNECT to the requested address.
 */
class HttpUtilTlsProxyTest : MmkvStorageTestCase() {

    private lateinit var log: MockedStatic<Log>
    private val closeables = mutableListOf<AutoCloseable>()

    @BeforeEach
    fun muteLog() {
        log = mockStatic(Log::class.java) { call ->
            when (call.method.returnType) {
                Int::class.javaPrimitiveType -> 0
                Boolean::class.javaPrimitiveType -> false
                else -> null
            }
        }
    }

    @AfterEach
    fun cleanUp() {
        closeables.forEach(AutoCloseable::close)
        log.close()
    }

    @Test
    fun httpsOriginBehindTheProxyNeverSeesProxyCredentials() {
        val origin = tls { ok("body") }
        val proxy = proxy()

        assertEquals("body", HttpUtil.getUrlContentWithUserAgent(proxied(proxy, origin.url("/sub"))))
        assertEquals("body", HttpUtil.getUrlContent(proxied(proxy, origin.url("/text"))))

        assertEquals(2, origin.requests.size)
        assertTrue(origin.requests.all { it.header("Proxy-Authorization") == null }, "origin got the proxy password")
        assertTrue(proxy.connects.any { it.header("Proxy-Authorization") == PROXY_AUTH }, "the proxy must be authorized")
    }

    @Test
    fun httpsDownloadBehindTheProxyNeverSeesProxyCredentials(@TempDir dir: File) {
        val origin = tls { ok("body") }
        val proxy = proxy()

        assertTrue(HttpUtil.downloadToFile(proxied(proxy, origin.url("/file")), File(dir, "file")))

        assertEquals("body", File(dir, "file").readText())
        assertNull(origin.requests.single().header("Proxy-Authorization"))
    }

    @Test
    fun a407FromTheOriginInsideTheTunnelIsNotAnswered(@TempDir dir: File) {
        val origin = tls { status(407, "Proxy-Authenticate: Basic realm=\"origin\"\r\n") }
        val proxy = proxy()

        runCatching { HttpUtil.getUrlContentWithUserAgent(proxied(proxy, origin.url("/sub"))) }
        HttpUtil.getUrlContent(proxied(proxy, origin.url("/text")))
        HttpUtil.downloadToFile(proxied(proxy, origin.url("/file")), File(dir, "file"))

        assertEquals(3, origin.requests.size, "each fetch asks the origin once and must not retry")
        assertTrue(origin.requests.all { it.header("Proxy-Authorization") == null }, "origin got the proxy password")
    }

    @Test
    fun redirectFromPlainHttpToHttpsDropsProxyCredentials() {
        val origin = tls { ok("body") }
        val proxy = proxy { _ -> redirect(origin.url("/landing")) }

        assertEquals("body", HttpUtil.getUrlContent(proxied(proxy, "http://fm-origin.invalid/a")))
        assertEquals("body", HttpUtil.getUrlContentWithUserAgent(proxied(proxy, "http://fm-origin.invalid/b")))

        assertEquals(2, proxy.plain.count { it.header("Proxy-Authorization") == PROXY_AUTH }, "plain HTTP is authorized at the proxy")
        assertEquals(2, origin.requests.size)
        assertTrue(origin.requests.all { it.header("Proxy-Authorization") == null }, "origin got the proxy password")
    }

    @Test
    fun redirectFromPlainHttpToHttpsKeepsTheDownloadWorking(@TempDir dir: File) {
        val origin = tls { ok("body") }
        val proxy = proxy { _ -> redirect(origin.url("/landing")) }

        assertTrue(HttpUtil.downloadToFile(proxied(proxy, "http://fm-origin.invalid/c"), File(dir, "file")))

        assertNull(origin.requests.single().header("Proxy-Authorization"))
    }

    @Test
    fun plainHttpStillAnswersTheProxyChallenge() {
        val proxy = proxy { _ -> ok("body") }

        assertEquals("body", HttpUtil.getUrlContent(proxied(proxy, "http://fm-origin.invalid/a")))

        assertEquals(PROXY_AUTH, proxy.plain.last().header("Proxy-Authorization"))
    }

    @Test
    fun withoutProxyHttpsFetchWorksWithoutProxyHeaders() {
        val origin = tls { ok("body") }

        assertEquals("body", HttpUtil.getUrlContentWithUserAgent(UrlContentRequest(url = origin.url("/sub"), timeout = 5000)))

        assertNull(origin.requests.single().header("Proxy-Authorization"))
    }

    @Test
    fun httpsOnlyRefusesAnHttpsToHttpDowngrade(@TempDir dir: File) {
        val plain = FakePlain { ok("com.example") }
        val origin = tls { redirect(plain.url("/list")) }

        assertNull(HttpUtil.getUrlContent(UrlContentRequest(url = origin.url("/list"), timeout = 5000), httpsOnly = true))
        assertFalse(HttpUtil.downloadToFile(UrlContentRequest(url = origin.url("/list"), timeout = 5000), File(dir, "f"), httpsOnly = true))

        assertEquals(0, plain.requests.size, "the plain HTTP target must not be requested")
    }

    @Test
    fun aSubscriptionIsNotRedirectedFromHttpsToHttp() {
        val plain = FakePlain { ok("servers") }
        val origin = tls { redirect(plain.url("/sub")) }

        assertThrows<IOException> {
            HttpUtil.getUrlContentWithUserAgent(UrlContentRequest(url = origin.url("/sub"), timeout = 5000))
        }

        assertEquals(0, plain.requests.size, "the plain HTTP target must not be requested")
    }

    @Test
    fun aSubscriptionFollowsAnHttpsToHttpsRedirect() {
        val target = tls { ok("servers") }
        val origin = tls { redirect(target.url("/sub")) }

        assertEquals("servers", HttpUtil.getUrlContentWithUserAgent(UrlContentRequest(url = origin.url("/sub"), timeout = 5000)))
    }

    @Test
    fun httpsOnlyFollowsAnHttpsToHttpsRedirect(@TempDir dir: File) {
        val target = tls { ok("com.example") }
        val origin = tls { redirect(target.url("/list")) }

        assertEquals("com.example", HttpUtil.getUrlContent(UrlContentRequest(url = origin.url("/list"), timeout = 5000), httpsOnly = true))
        assertTrue(HttpUtil.downloadToFile(UrlContentRequest(url = origin.url("/list"), timeout = 5000), File(dir, "f"), httpsOnly = true))
        assertEquals("com.example", File(dir, "f").readText())
    }

    private fun proxied(proxy: ProxyServer, url: String) = UrlContentRequest(
        url = url,
        timeout = 5000,
        httpPort = proxy.port,
        proxyUsername = PROXY_USER,
        proxyPassword = PROXY_PASSWORD,
    )

    private fun tls(respond: (Head) -> String) = TlsServer(respond).also { closeables += it }

    private fun proxy(onPlain: (Head) -> String = { ok("plain") }) = ProxyServer(onPlain).also { closeables += it }

    private fun ok(body: String) = "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"

    private fun redirect(location: String) =
        "HTTP/1.1 302 Found\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"

    private fun status(code: Int, extra: String = "") =
        "HTTP/1.1 $code Error\r\n${extra}Content-Length: 0\r\nConnection: close\r\n\r\n"

    class Head(val raw: String) {
        fun header(name: String): String? = raw.lineSequence().drop(1)
            .map { it.split(':', limit = 2) }
            .firstOrNull { it.size == 2 && it[0].trim().equals(name, ignoreCase = true) }
            ?.get(1)?.trim()
    }

    private fun readHead(input: InputStream): Head? {
        val reader = input.bufferedReader(Charsets.ISO_8859_1)
        val lines = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
        return if (lines.isEmpty()) null else Head(lines.joinToString("\n"))
    }

    /** A TLS origin on loopback; one request per connection. */
    inner class TlsServer(private val respond: (Head) -> String) : AutoCloseable {
        private val socket = sslContext().serverSocketFactory.createServerSocket(0, 16, InetAddress.getLoopbackAddress())
        val requests: MutableList<Head> = Collections.synchronizedList(mutableListOf())
        private val serving = thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                runCatching {
                    client.use {
                        val head = readHead(it.getInputStream()) ?: return@use
                        requests += head
                        it.getOutputStream().write(respond(head).toByteArray())
                        it.getOutputStream().flush()
                    }
                }
            }
        }

        fun url(path: String) = "https://127.0.0.1:${socket.localPort}$path"
        val port: Int get() = socket.localPort

        override fun close() {
            socket.close()
            serving.join(1000)
        }
    }

    /** A plain HTTP origin on loopback; one request per connection. */
    inner class FakePlain(private val respond: (Head) -> String) : AutoCloseable {
        private val socket = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
        val requests: MutableList<Head> = Collections.synchronizedList(mutableListOf())
        private val serving = thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                runCatching {
                    client.use {
                        val head = readHead(it.getInputStream()) ?: return@use
                        requests += head
                        it.getOutputStream().write(respond(head).toByteArray())
                    }
                }
            }
        }.also { }

        init { closeables += this }

        fun url(path: String) = "http://127.0.0.1:${socket.localPort}$path"

        override fun close() {
            socket.close()
            serving.join(1000)
        }
    }

    /**
     * A minimal proxy. It demands `Proxy-Authorization` (407 otherwise), then either answers a plain
     * request with [onPlain] or tunnels a CONNECT to the host and port it names.
     */
    inner class ProxyServer(private val onPlain: (Head) -> String) : AutoCloseable {
        private val socket = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
        val connects: MutableList<Head> = Collections.synchronizedList(mutableListOf())
        val plain: MutableList<Head> = Collections.synchronizedList(mutableListOf())
        val port: Int get() = socket.localPort
        private val serving = thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { handle(client) } }
            }
        }

        private fun handle(client: Socket) {
            val head = readHead(client.getInputStream()) ?: return client.close()
            val isConnect = head.raw.startsWith("CONNECT ")
            (if (isConnect) connects else plain) += head
            val out = client.getOutputStream()
            if (head.header("Proxy-Authorization") != PROXY_AUTH) {
                out.write(
                    ("HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"fm\"\r\n" +
                        "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray()
                )
                client.close()
                return
            }
            if (!isConnect) {
                out.write(onPlain(head).toByteArray())
                client.close()
                return
            }
            val (host, port) = head.raw.lineSequence().first().split(' ')[1].split(':')
            val upstream = Socket(host, port.toInt())
            out.write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
            out.flush()
            thread(isDaemon = true) { pipe(upstream.getInputStream(), out, client, upstream) }
            pipe(client.getInputStream(), upstream.getOutputStream(), client, upstream)
        }

        private fun pipe(from: InputStream, to: OutputStream, a: Socket, b: Socket) {
            runCatching {
                val buffer = ByteArray(8192)
                while (true) {
                    val n = from.read(buffer)
                    if (n < 0) break
                    to.write(buffer, 0, n)
                    to.flush()
                }
            }
            runCatching { a.close() }
            runCatching { b.close() }
        }

        override fun close() {
            socket.close()
            serving.join(1000)
        }
    }

    companion object {
        private const val PROXY_USER = "proxy-user"
        private const val PROXY_PASSWORD = "proxy-fm-synthetic-7f3a"
        private val PROXY_AUTH = Credentials.basic(PROXY_USER, PROXY_PASSWORD)
        private const val STORE_PASSWORD = "changeit"
        private val trustProperties = listOf(
            "javax.net.ssl.trustStore", "javax.net.ssl.trustStorePassword", "javax.net.ssl.trustStoreType",
        )
        private val savedProperties = mutableMapOf<String, String?>()
        private lateinit var serverStore: File

        private fun resource(name: String, into: File): File =
            File(into, name).also { file ->
                checkNotNull(HttpUtilTlsProxyTest::class.java.getResourceAsStream("/tls/$name")) { "missing $name" }
                    .use { input -> file.outputStream().use { input.copyTo(it) } }
            }

        @BeforeAll
        @JvmStatic
        fun trustTheTestCertificate() {
            val dir = java.nio.file.Files.createTempDirectory("fm-tls").toFile().also { it.deleteOnExit() }
            serverStore = resource("fm-test-server.p12", dir)
            val trust = resource("fm-test-trust.p12", dir)
            trustProperties.forEach { savedProperties[it] = System.getProperty(it) }
            System.setProperty("javax.net.ssl.trustStore", trust.absolutePath)
            System.setProperty("javax.net.ssl.trustStorePassword", STORE_PASSWORD)
            System.setProperty("javax.net.ssl.trustStoreType", "PKCS12")
        }

        @AfterAll
        @JvmStatic
        fun restoreTrust() {
            savedProperties.forEach { (key, value) -> if (value == null) System.clearProperty(key) else System.setProperty(key, value) }
        }

        private fun sslContext(): SSLContext {
            val keys = KeyStore.getInstance("PKCS12").apply { serverStore.inputStream().use { load(it, STORE_PASSWORD.toCharArray()) } }
            val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
                .apply { init(keys, STORE_PASSWORD.toCharArray()) }
            return SSLContext.getInstance("TLS").apply { init(factory.keyManagers, null, null) }
        }
    }
}
