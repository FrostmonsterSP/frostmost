package pro.depworks.frostmost.handler

import android.util.Log
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.handler.UpdateCheckerManager.UpdateChannel
import pro.depworks.frostmost.util.UrlContent
import java.io.IOException

/** Which release a channel offers, told from the answers of GitHub. */
class ReleaseLookupTest : MmkvStorageTestCase() {
    private lateinit var log: MockedStatic<Log>
    private val answers = mutableMapOf<String, UrlContent>()
    private val requested = mutableListOf<String>()

    @BeforeEach
    fun muteLog() {
        log = mockStatic(Log::class.java)
    }

    @AfterEach
    fun restoreLog() = log.close()

    private fun manifestUrl(tag: String) =
        "https://github.com/${BuildConfig.REPOSITORY}/releases/download/$tag/update.json"

    /** Publishes a release with a manifest at [endpoint]. */
    private fun publish(endpoint: String, tag: String, version: String, code: Int, time: Long, body: String = "\"notes\"") {
        answers[endpoint] = releaseJson(tag, manifestUrl(tag), body)
        answers[manifestUrl(tag)] =
            UrlContent.Body("""{"versionName":"$version","versionCode":$code,"commitTime":$time}""")
    }

    private fun releaseJson(tag: String, assetUrl: String?, body: String = "\"notes\""): UrlContent {
        val asset = assetUrl?.let { """{"name":"update.json","browser_download_url":"$it"}""" }.orEmpty()
        return UrlContent.Body("""{"tag_name":"$tag","body":$body,"prerelease":${tag == "unstable"},"assets":[$asset]}""")
    }

    private fun find(channel: UpdateChannel, source: UpdateSource = UpdateSource.GITHUB) =
        UpdateCheckerManager.findCandidate(source, channel) { url ->
            requested += url
            answers[url] ?: error("Unexpected request: $url")
        }

    @Test
    fun stableReadsOnlyLatest() {
        publish(LATEST, "1.0.2", "1.0.2", 768, 4_000)
        assertEquals("1.0.2", find(UpdateChannel.STABLE)?.manifest?.versionName)
        assertEquals(listOf(LATEST, manifestUrl("1.0.2")), requested)
    }

    @Test
    fun unstableIsNotReplacedByAHotfixOfThePreviousVersion() {
        publish(UNSTABLE, "unstable", "1.0.2rc5+aaaaaaaa", 767, 2_000)
        publish(LATEST, "1.0.1-2", "1.0.1-2", 761, 3_000)
        assertEquals("unstable", find(UpdateChannel.UNSTABLE)?.release?.tagName)
    }

    @Test
    fun unstableMovesToTheStableReleaseThatSupersedesIt() {
        publish(UNSTABLE, "unstable", "1.0.2rc5+aaaaaaaa", 767, 2_000)
        publish(LATEST, "1.0.2", "1.0.2", 768, 4_000)
        assertEquals("1.0.2", find(UpdateChannel.UNSTABLE)?.release?.tagName)
    }

    /** CI removes the unstable release for a few seconds while it replaces it. */
    @Test
    fun aMissingUnstableReleaseLeavesLatest() {
        answers[UNSTABLE] = UrlContent.HttpError(404)
        publish(LATEST, "1.0.2", "1.0.2", 768, 4_000)
        assertEquals("1.0.2", find(UpdateChannel.UNSTABLE)?.release?.tagName)
    }

    @Test
    fun aReleaseWithoutAManifestIsSkipped() {
        answers[UNSTABLE] = releaseJson("unstable", assetUrl = null)
        answers[LATEST] = releaseJson("1.0.1", assetUrl = null)
        assertNull(find(UpdateChannel.UNSTABLE))
    }

    @Test
    fun aRefusedRequestIsAnErrorAndNotTheLatestVersion() {
        listOf(UrlContent.HttpError(403), UrlContent.HttpError(500), UrlContent.Unreachable).forEach { failure ->
            publish(LATEST, "1.0.2", "1.0.2", 768, 4_000)
            answers[UNSTABLE] = failure
            assertThrows<IOException>("$failure") { find(UpdateChannel.UNSTABLE) }

            answers[LATEST] = failure
            assertThrows<IOException>("$failure") { find(UpdateChannel.STABLE) }

            publish(LATEST, "1.0.2", "1.0.2", 768, 4_000)
            answers[manifestUrl("1.0.2")] = failure
            assertThrows<IOException>("manifest: $failure") { find(UpdateChannel.STABLE) }
        }
    }

    @Test
    fun anUnreadableReleaseIsAnError() {
        answers[LATEST] = UrlContent.Body("<html>sign in to the network</html>")
        assertThrows<IOException> { find(UpdateChannel.STABLE) }
    }

    @Test
    fun aReleaseWithoutNotesIsRead() {
        publish(LATEST, "1.0.2", "1.0.2", 768, 4_000, body = "null")
        val candidate = find(UpdateChannel.STABLE)
        assertEquals("1.0.2", candidate?.manifest?.versionName)
        assertNull(candidate?.release?.body)
    }

    @Test
    fun aManifestOutsideTheRepositoryIsIgnored() {
        listOf(
            "https://example.com/${BuildConfig.REPOSITORY}/releases/download/1.0.2/update.json",
            "https://github.com/another/project/releases/download/1.0.2/update.json",
        ).forEach { url ->
            requested.clear()
            answers[LATEST] = releaseJson("1.0.2", url)
            assertNull(find(UpdateChannel.STABLE), url)
            assertEquals(listOf(LATEST), requested)
        }
    }

    /** A 404 is GitHub's answer whatever the route; a refusal may belong to the address of the proxy. */
    @Test
    fun theDirectRouteIsTriedUnlessTheProxyBroughtAnAnswer() {
        fun answer(vararg byRoute: UrlContent): Pair<UrlContent, Int> {
            var used = 0
            return UpdateCheckerManager.firstAnswer(byRoute.toList()) { it.also { used++ } } to used
        }
        val body = UrlContent.Body("{}")
        val missing = UrlContent.HttpError(404)
        assertEquals(body to 1, answer(body, UrlContent.Unreachable))
        assertEquals(missing to 1, answer(missing, body))
        assertEquals(body to 2, answer(UrlContent.HttpError(403), body))
        assertEquals(body to 2, answer(UrlContent.Unreachable, body))
        assertEquals(body to 2, answer(UrlContent.Body(""), body))
        assertEquals(UrlContent.HttpError(403) to 2, answer(UrlContent.Unreachable, UrlContent.HttpError(403)))
    }

    @Test
    fun aStoreCopyNeverAsksGitHub() {
        assertNull(find(UpdateChannel.UNSTABLE, UpdateSource.GOOGLE_PLAY))
        assertNull(find(UpdateChannel.STABLE, UpdateSource.FDROID))
        assertEquals(emptyList<String>(), requested)
    }

    private companion object {
        const val LATEST = "${AppConfig.APP_API_URL}/latest"
        const val UNSTABLE = "${AppConfig.APP_API_URL}/tags/unstable"
    }
}
