package pro.depworks.frostmost.util

import android.util.Log
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.handler.MmkvStorageTestCase
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread

/**
 * Synthetic secrets must reach only the origin the user configured, and never the log.
 *
 * The marker travels in a custom header, in the URL's user info (sent as Authorization), and in the
 * path and query. Each test runs with the debug log level on and records everything [LogUtil] hands
 * to Android's [Log].
 */
class HttpUtilSecretsTest : MmkvStorageTestCase() {

    private val logged = Collections.synchronizedList(mutableListOf<String>())
    private lateinit var log: MockedStatic<Log>
    private val servers = mutableListOf<FakeServer>()

    @BeforeEach
    fun captureDebugLog() {
        log = mockStatic(Log::class.java) { call ->
            logged += call.arguments.joinToString(" ") { arg ->
                if (arg is Throwable) arg.stackTraceToString() else arg.toString()
            }
            when (call.method.returnType) {
                Int::class.javaPrimitiveType -> 0
                Boolean::class.javaPrimitiveType -> false
                else -> null
            }
        }
        whenever(settings.decodeString(eq(AppConfig.PREF_LOGLEVEL), anyOrNull())).thenReturn("debug")
        LogUtil.refreshLogLevel()
    }

    @AfterEach
    fun restoreLog() {
        whenever(settings.decodeString(eq(AppConfig.PREF_LOGLEVEL), anyOrNull())).thenReturn(null)
        LogUtil.refreshLogLevel()
        log.close()
        servers.forEach(FakeServer::close)
    }

    @Test
    fun customHeaderValueIsNotLogged() {
        val origin = server { ok("body") }

        val content = HttpUtil.getUrlContentWithUserAgent(subscription(origin.url("/sub")))

        assertEquals("body", content)
        assertEquals(MARKER, origin.requests.single().header(SECRET_HEADER))
        assertNoMarkerLogged()
    }

    @Test
    fun secretsAreNotForwardedToAnotherOrigin() {
        val other = server { ok("body") }
        val origin = server { redirect(other.url("/landing")) }

        val content = HttpUtil.getUrlContentWithUserAgent(subscription(origin.url("/sub"), withUserInfo = true))

        assertEquals("body", content)
        val first = origin.requests.single()
        assertEquals(MARKER, first.header(SECRET_HEADER))
        assertTrue(first.header("Authorization").orEmpty().startsWith("Basic "))
        val forwarded = other.requests.single()
        assertNull(forwarded.header(SECRET_HEADER))
        assertNull(forwarded.header("Authorization"))
        assertFalse(forwarded.raw.contains(MARKER))
        assertNoMarkerLogged()
    }

    @Test
    fun secretsStayDroppedWhenTheChainReturnsToTheOrigin() {
        lateinit var origin: FakeServer
        val other = server { redirect(origin.url("/back")) }
        origin = server { request -> if (request.path == "/sub") redirect(other.url("/hop")) else ok("body") }

        val content = HttpUtil.getUrlContentWithUserAgent(subscription(origin.url("/sub")))

        assertEquals("body", content)
        assertEquals(listOf("/sub", "/back"), origin.requests.map { it.path })
        assertEquals(MARKER, origin.requests[0].header(SECRET_HEADER))
        assertNull(other.requests.single().header(SECRET_HEADER))
        assertNull(origin.requests[1].header(SECRET_HEADER))
    }

    @Test
    fun sameOriginChainKeepsTheHeaders() {
        val origin = server { request ->
            when (request.path) {
                "/sub" -> redirect("/step")
                "/step" -> redirect("/final")
                else -> ok("body")
            }
        }

        val content = HttpUtil.getUrlContentWithUserAgent(subscription(origin.url("/sub")))

        assertEquals("body", content)
        assertEquals(listOf("/sub", "/step", "/final"), origin.requests.map { it.path })
        assertEquals(List(3) { MARKER }, origin.requests.map { it.header(SECRET_HEADER) })
    }

    @Test
    fun redirectWrittenInAnotherCaseStaysInTheOrigin() {
        lateinit var origin: FakeServer
        origin = server { request ->
            if (request.path == "/sub") redirect("HTTP://127.0.0.1:${origin.port}/final") else ok("body")
        }

        assertEquals("body", HttpUtil.getUrlContentWithUserAgent(subscription(origin.url("/sub"))))

        assertEquals(List(2) { MARKER }, origin.requests.map { it.header(SECRET_HEADER) })
    }

    @Test
    fun failureCarriesNoMarker() {
        val origin = server { status(500) }

        val error = assertThrows<IOException> {
            HttpUtil.getUrlContentWithUserAgent(subscription(origin.url("/$MARKER?token=$MARKER")))
        }

        assertFalse(error.stackTraceToString().contains(MARKER))
        assertNoMarkerLogged()
    }

    @Test
    fun httpsOnlyContentDoesNotFollowADowngrade() {
        val plain = server { ok("com.example") }
        assertEquals("com.example", HttpUtil.getUrlContent(UrlContentRequest(url = plain.url("/list"))))

        assertNull(HttpUtil.getUrlContent(UrlContentRequest(url = plain.url("/list")), httpsOnly = true))
        assertEquals(1, plain.requests.size, "a plain HTTP URL must not be requested when HTTPS is required")
    }

    @Test
    fun failedDownloadDoesNotLogTheUrl(@TempDir dir: File) {
        val origin = server { status(404) }

        val done = HttpUtil.downloadToFile(
            UrlContentRequest(url = origin.url("/$MARKER?token=$MARKER")),
            File(dir, "file"),
        )

        assertFalse(done)
        assertTrue(logged.isNotEmpty(), "the failure must be logged")
        assertNoMarkerLogged()
    }

    @Test
    fun proxyCredentialsAnswerOnlyTheProxyChallenge() {
        val proxy = proxyDemandingAuth()

        val content = HttpUtil.getUrlContentWithUserAgent(proxied(proxy))

        assertEquals("body", content)
        assertEquals(listOf(null, expectedProxyAuth()), proxy.requests.map { it.header("Proxy-Authorization") })
    }

    @Test
    fun proxyCredentialsAreNotSentUnpromptedByContentFetch() {
        val proxy = proxyDemandingAuth()

        assertEquals("body", HttpUtil.getUrlContent(proxied(proxy)))

        assertEquals(listOf(null, expectedProxyAuth()), proxy.requests.map { it.header("Proxy-Authorization") })
    }

    @Test
    fun proxyCredentialsAreNotSentUnpromptedByDownload(@TempDir dir: File) {
        val proxy = proxyDemandingAuth()

        assertTrue(HttpUtil.downloadToFile(proxied(proxy), File(dir, "file")))

        assertEquals(listOf(null, expectedProxyAuth()), proxy.requests.map { it.header("Proxy-Authorization") })
    }

    @Test
    fun headersOfTheWrongShapeAreNotLogged() {
        val origin = server { ok("body") }
        val request = subscription(origin.url("/sub")).copy(requestHeaders = """["Authorization: Bearer $MARKER"]""")

        assertEquals("body", HttpUtil.getUrlContentWithUserAgent(request))

        assertTrue(logged.isNotEmpty(), "the debug log must be captured")
        assertNoMarkerLogged()
    }

    @Test
    fun customHeaderNameIsNotLogged() {
        val origin = server { ok("body") }
        val request = subscription(origin.url("/sub")).copy(requestHeaders = """{"$MARKER":"value"}""")

        assertEquals("body", HttpUtil.getUrlContentWithUserAgent(request))

        assertEquals("value", origin.requests.single().header(MARKER))
        assertNoMarkerLogged()
    }

    private fun proxyDemandingAuth(): FakeServer = server { request ->
        if (request.header("Proxy-Authorization") == null) {
            "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"fm\"\r\n" +
                "Content-Length: 0\r\nConnection: close\r\n\r\n"
        } else {
            ok("body")
        }
    }

    @Test
    fun fetchTellsAMissingPageFromAnUnreachableServer() {
        val origin = server { if (it.path == "/ok") ok("body") else status(404) }
        fun fetch(url: String) = HttpUtil.fetchUrl(UrlContentRequest(url = url, timeout = 5000))
        assertEquals(UrlContent.Body("body"), fetch(origin.url("/ok")))
        assertEquals(UrlContent.HttpError(404), fetch(origin.url("/missing")))
        origin.close()
        assertEquals(UrlContent.Unreachable, fetch(origin.url("/ok")))
        assertEquals(
            UrlContent.Unreachable,
            HttpUtil.fetchUrl(UrlContentRequest(url = "http://127.0.0.1/", timeout = 5000), httpsOnly = true),
        )
    }

    private fun proxied(proxy: FakeServer) = UrlContentRequest(
        url = "http://fm-origin.invalid/sub",
        timeout = 5000,
        httpPort = proxy.port,
        proxyUsername = "proxy-user",
        proxyPassword = "proxy-$MARKER",
    )

    private fun expectedProxyAuth() = okhttp3.Credentials.basic("proxy-user", "proxy-$MARKER")

    private fun assertNoMarkerLogged() {
        val leaked = logged.filter { it.contains(MARKER) }
        assertTrue(leaked.isEmpty(), "marker logged: $leaked")
    }

    private fun subscription(url: String, withUserInfo: Boolean = false) = UrlContentRequest(
        url = if (withUserInfo) url.replace("http://", "http://user:$MARKER@") else url,
        timeout = 5000,
        requestHeaders = """{"$SECRET_HEADER":"$MARKER"}""",
    )

    private fun server(respond: (Recorded) -> String): FakeServer = FakeServer(respond).also { servers += it }

    private fun ok(body: String) =
        "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"

    private fun redirect(location: String) =
        "HTTP/1.1 302 Found\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"

    private fun status(code: Int) = "HTTP/1.1 $code Error\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"

    class Recorded(val raw: String) {
        val path: String = raw.lineSequence().first().split(' ')[1]

        fun header(name: String): String? = raw.lineSequence().drop(1)
            .map { it.split(':', limit = 2) }
            .firstOrNull { it.size == 2 && it[0].trim().equals(name, ignoreCase = true) }
            ?.get(1)?.trim()
    }

    /** One plain HTTP/1.1 origin on loopback; every connection carries exactly one request. */
    class FakeServer(private val respond: (Recorded) -> String) : AutoCloseable {
        private val socket = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
        val requests: MutableList<Recorded> = Collections.synchronizedList(mutableListOf())

        private val serving = thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                client.use {
                    val reader = it.getInputStream().bufferedReader()
                    val lines = generateSequence { reader.readLine() }.takeWhile { line -> line.isNotEmpty() }.toList()
                    val recorded = Recorded(lines.joinToString("\n"))
                    requests += recorded
                    it.getOutputStream().write(respond(recorded).toByteArray())
                    it.getOutputStream().flush()
                }
            }
        }

        val port: Int get() = socket.localPort

        fun url(path: String) = "http://127.0.0.1:${socket.localPort}$path"

        override fun close() {
            socket.close()
            serving.join(1000)
        }
    }

    private companion object {
        const val MARKER = "fm-synthetic-7f3a"
        const val SECRET_HEADER = "X-Fm-Token"
    }
}
