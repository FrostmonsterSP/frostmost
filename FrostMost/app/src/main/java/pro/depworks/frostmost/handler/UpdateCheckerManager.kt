package pro.depworks.frostmost.handler

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Process
import androidx.core.content.pm.PackageInfoCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.dto.CheckUpdateResult
import pro.depworks.frostmost.dto.GitHubRelease
import pro.depworks.frostmost.dto.ReleaseManifest
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.util.HttpUtil
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.UrlContent
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object UpdateCheckerManager {
    /** Asset suffix of the APK that carries every ABI. */
    internal const val UNIVERSAL_ABI = "universal"

    /** Tag of the one release that carries the newest unstable build; the workflow replaces it. */
    private const val UNSTABLE_TAG = "unstable"
    private const val MANIFEST_NAME = "update.json"

    /**
     * Checks the release channel of this build for a newer APK of the same edition and ABI. A copy
     * installed by a store never has an update here: its store delivers them.
     *
     * @param includeUnstable the user's opt-in to unstable releases; a non-release build
     * always reads the unstable channel.
     */
    suspend fun checkForUpdate(
        context: Context,
        includeUnstable: Boolean = false,
    ): CheckUpdateResult = withContext(Dispatchers.IO) {
        val channel = channelFor(BuildConfig.VERSION_NAME, includeUnstable)
        val (release, manifest) = findCandidate(InstallSourceResolver.resolve(context), channel, ::load)
            ?: return@withContext CheckUpdateResult(hasUpdate = false)
        LogUtil.i(
            AppConfig.TAG,
            "Latest ${channel.name.lowercase()} release: ${manifest.versionName} (current: ${BuildConfig.VERSION_NAME})"
        )
        if (!ReleaseChannel.isUpdate(
                manifest.versionCode, manifest.commitTime, BuildConfig.BASE_VERSION_CODE, BuildConfig.COMMIT_TIME,
            )
        ) return@withContext CheckUpdateResult(hasUpdate = false)

        val abiOrder = apkAbiOrder(
            installedAbis = apkAbis(File(context.applicationInfo.sourceDir)),
            runtimeAbis = runtimeAbis(),
            deviceAbis = Build.SUPPORTED_ABIS.toList(),
        )
        val selected = selectApk(release.assets, abiOrder, BuildConfig.FLAVOR == FDROID_FLAVOR)
            ?: error("No APK for ${BuildConfig.FLAVOR} $abiOrder in ${manifest.versionName}")
        CheckUpdateResult(
            hasUpdate = true,
            latestVersion = manifest.versionName,
            releaseNotes = release.body,
            downloadUrl = selected.asset.browserDownloadUrl,
            isPreRelease = release.prerelease,
            apkAbi = selected.abi,
            canInstallOver = canInstallOver(installedSigners(context), BuildConfig.RELEASE_CERT_SHA256),
            versionCode = manifest.versionCode,
            commitTime = manifest.commitTime,
        )
    }

    internal data class UpdateCandidate(val release: GitHubRelease, val manifest: ReleaseManifest)

    /**
     * The newest release visible to [channel], or null when there is none. Stable reads the release
     * GitHub marks as latest. Unstable reads the [UNSTABLE_TAG] release too, so an unstable build moves
     * on to the stable release that supersedes it.
     *
     * @throws IOException when a request fails, which must not pass for "no update".
     */
    internal fun findCandidate(
        source: UpdateSource,
        channel: UpdateChannel,
        load: (String) -> UrlContent,
    ): UpdateCandidate? {
        if (source.isStore) return null
        val endpoints = when (channel) {
            UpdateChannel.STABLE -> listOf("latest")
            UpdateChannel.UNSTABLE -> listOf("tags/$UNSTABLE_TAG", "latest")
        }
        val candidates = endpoints.mapNotNull { readCandidate("${AppConfig.APP_API_URL}/$it", load) }
        val newest = ReleaseChannel.newest(candidates.map { it.manifest })
        return candidates.firstOrNull { it.manifest == newest }
    }

    /** Null when GitHub has no such release or the release has no usable manifest. */
    private fun readCandidate(url: String, load: (String) -> UrlContent): UpdateCandidate? {
        val answer = load(url)
        if (answer == UrlContent.HttpError(HttpURLConnection.HTTP_NOT_FOUND)) return null
        val release = JsonUtil.fromJsonSafe(bodyOf(answer, url), GitHubRelease::class.java)
            ?: throw IOException("Invalid release response from $url")
        // Releases up to 1.0.2rc5 have no manifest.
        val asset = release.assets.firstOrNull {
            it.name == MANIFEST_NAME && isReleaseAssetUrl(it.browserDownloadUrl, MANIFEST_NAME)
        } ?: return null
        return ReleaseManifest.parse(bodyOf(load(asset.browserDownloadUrl), asset.browserDownloadUrl))
            ?.let { UpdateCandidate(release, it) }
    }

    private fun bodyOf(answer: UrlContent, url: String): String =
        (answer as? UrlContent.Body)?.text ?: throw IOException("No answer from $url: $answer")

    private fun load(url: String): UrlContent =
        firstAnswer(currentRoutes(UrlContentRequest(url = url, timeout = 5000))) {
            HttpUtil.fetchUrl(it, httpsOnly = true)
        }

    /** Tries [routes] in order until one brings a page or the news that there is none. */
    internal fun <T> firstAnswer(routes: List<T>, fetch: (T) -> UrlContent): UrlContent {
        var answer: UrlContent = UrlContent.Unreachable
        for (route in routes) {
            answer = fetch(route)
            val conclusive = when (val current = answer) {
                is UrlContent.Body -> current.text.isNotEmpty()
                is UrlContent.HttpError -> current.code == HttpURLConnection.HTTP_NOT_FOUND
                UrlContent.Unreachable -> false
            }
            if (conclusive) break
        }
        return answer
    }

    private const val FDROID_FLAVOR = "fdroid"

    private fun currentRoutes(request: UrlContentRequest): List<UrlContentRequest> = routes(
        request,
        httpPort = SettingsManager.getHttpPort(),
        proxyUsername = SettingsManager.getSocksUsername(),
        proxyPassword = SettingsManager.getSocksPassword(),
    )

    /**
     * Ways to reach GitHub, in order: the local proxy, then a direct connection.
     *
     * The app is excluded from its own VPN, so a direct request bypasses the tunnel. Where GitHub is
     * throttled such a download trickles without ever hitting the read timeout, and a proxy placed
     * second would never be tried. With the core stopped the loopback port refuses at once.
     */
    internal fun routes(
        direct: UrlContentRequest,
        httpPort: Int,
        proxyUsername: String?,
        proxyPassword: String?,
    ): List<UrlContentRequest> = listOf(
        direct.copy(httpPort = httpPort, proxyUsername = proxyUsername, proxyPassword = proxyPassword),
        direct,
    )

    /** Whether Android accepts a release APK over this build. Unreadable signers do not block it. */
    internal fun canInstallOver(installedSigners: Set<String>, releaseCertSha256: String): Boolean =
        installedSigners.isEmpty() || installedSigners == setOf(releaseCertSha256.lowercase())

    /** SHA-256 digests of the certificates the installed APK is signed with. */
    private fun installedSigners(context: Context): Set<String> = runCatching {
        readSignatures(context).map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }.onFailure { LogUtil.w(AppConfig.TAG, "Cannot read signers of the installed app", it) }.getOrDefault(emptySet())

    // Android 7-8.1 have no GET_SIGNING_CERTIFICATES. Remove the fallback when minSdk reaches 28.
    // The result only selects a message; Android itself verifies the signature on install.
    @Suppress("DEPRECATION")
    @SuppressLint("PackageManagerGetSignatures")
    private fun readSignatures(context: Context): List<Signature> {
        val manager = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners
        } else {
            manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        return signatures?.filterNotNull().orEmpty()
    }

    enum class UpdateChannel { STABLE, UNSTABLE }

    /** A release build (`1.0.0`, `1.0.0-2`) reads stable; `rc` or `+sha` builds read unstable. */
    internal fun channelFor(versionName: String, includeUnstable: Boolean): UpdateChannel =
        if (includeUnstable || !isReleaseVersion(versionName)) UpdateChannel.UNSTABLE else UpdateChannel.STABLE

    internal fun isReleaseVersion(versionName: String): Boolean =
        '+' !in versionName && parseVersion(versionName).preRelease.isEmpty()

    /**
     * Whether a build with [installed] is offered [version], the newest release of its channel: a later
     * version, or another build of the same one (`1.0.2rc3+71a6de36` and `1.0.2rc3+b2dfe858`).
     */
    internal fun isUpdate(version: String, installed: String): Boolean {
        val order = compareVersions(version, installed)
        return order > 0 || order == 0 && buildOf(version).isNotEmpty() && buildOf(version) != buildOf(installed)
    }

    private fun buildOf(version: String): String = version.substringAfter('+', "")

    /** ABIs whose native libraries the APK carries, read from its `lib/<abi>/` entries. */
    internal fun apkAbis(apk: File): Set<String> = runCatching {
        ZipFile(apk).use { zip ->
            zip.entries().asSequence()
                .map { it.name.split('/') }
                .filter { it.size > 2 && it[0] == "lib" && it[1].isNotEmpty() }
                .map { it[1] }
                .toSet()
        }
    }.onFailure { LogUtil.w(AppConfig.TAG, "Cannot read ABIs of ${apk.name}", it) }.getOrDefault(emptySet())

    /** ABIs the running process can load, in the order the package manager prefers them. */
    private fun runtimeAbis(): List<String> =
        (if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS).toList()

    /**
     * Asset ABIs to look for, in order.
     *
     * A split APK updates to the same split only. A universal APK updates to the split of the ABI
     * the system installed it with (the first ABI of the running process it carries), and to
     * another universal APK only when that split is missing. When the installed ABIs cannot be
     * read, the device's preference order is used.
     */
    internal fun apkAbiOrder(
        installedAbis: Set<String>,
        runtimeAbis: List<String>,
        deviceAbis: List<String>,
    ): List<String> = when {
        installedAbis.size == 1 -> listOf(installedAbis.single())
        installedAbis.size > 1 ->
            listOfNotNull(runtimeAbis.firstOrNull { it in installedAbis }, UNIVERSAL_ABI)
        else -> deviceAbis + UNIVERSAL_ABI
    }

    /** Whether a downloaded APK carries exactly the native libraries its asset name promises. */
    internal fun matchesAbi(apkAbis: Set<String>, expectedAbi: String): Boolean =
        if (expectedAbi == UNIVERSAL_ABI) apkAbis.size > 1 else apkAbis == setOf(expectedAbi)

    internal fun compareVersions(version1: String, version2: String): Int {
        val v1 = parseVersion(version1)
        val v2 = parseVersion(version2)

        for (i in 0 until maxOf(v1.numbers.size, v2.numbers.size)) {
            val num1 = v1.numbers.getOrElse(i) { 0 }
            val num2 = v2.numbers.getOrElse(i) { 0 }
            if (num1 != num2) return if (num1 > num2) 1 else -1
        }

        // Same numbers: a plain release outranks its own pre-release, and among
        // pre-releases the larger suffix wins (rc2 > rc1). Shorter suffixes sort
        // first, so 0.9.0rc < 0.9.0rc1 < 0.9.0.
        if (v1.preRelease == v2.preRelease) return 0
        if (v1.preRelease.isEmpty()) return 1
        if (v2.preRelease.isEmpty()) return -1
        return comparePreRelease(v1.preRelease, v2.preRelease)
    }

    /** Runs of digits compare as numbers, everything else as text: rc2 < rc10. */
    private fun comparePreRelease(a: String, b: String): Int {
        val left = PRE_RELEASE_PART.findAll(a).map { it.value }.toList()
        val right = PRE_RELEASE_PART.findAll(b).map { it.value }.toList()
        for ((x, y) in left.zip(right)) {
            val result = if (x[0].isDigit() && y[0].isDigit()) {
                x.toBigInteger().compareTo(y.toBigInteger())
            } else {
                x.compareTo(y)
            }
            if (result != 0) return result.coerceIn(-1, 1)
        }
        return left.size.compareTo(right.size)
    }

    /**
     * Parses a release tag or version name such as `0.9.0rc`, `v0.9.0-rc1`, `1.0.0-2` or `2.3.15`.
     *
     * Only the leading digits of each dot-separated segment are compared numerically; anything
     * after them (`rc`, `-rc1`, `beta`) is kept as a pre-release marker. The previous
     * implementation called `toInt()` on the whole segment, which threw
     * `NumberFormatException` on any version carrying a suffix and made update checks fail.
     */
    internal fun parseVersion(version: String): ParsedVersion {
        val normalized = version.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val numbers = mutableListOf<Int>()
        val preRelease = StringBuilder()

        // The pre-release marker starts at the first segment that is not purely numeric,
        // and everything from there on belongs to it, so `1.0.0-rc.1` keeps "rc.1".
        var inPreRelease = false
        normalized.split(".").forEach { segment ->
            if (inPreRelease) {
                preRelease.append(segment)
                return@forEach
            }
            val digits = segment.takeWhile { it.isDigit() }
            if (digits.isEmpty() || digits.length != segment.length) {
                inPreRelease = true
                preRelease.append(segment.removePrefix(digits))
            }
            numbers += digits.toIntOrNull() ?: 0
        }

        // A purely numeric `-N` suffix is a release revision, not a pre-release:
        // 1.0.0 < 1.0.0-2 < 1.0.0-3 < 1.0.1rc < 1.0.1.
        if (REVISION.matches(preRelease)) {
            numbers += preRelease.substring(1).toInt()
            preRelease.clear()
        }

        return ParsedVersion(numbers, preRelease.toString().trimStart('-', '+', '_', ' '))
    }

    private val PRE_RELEASE_PART = Regex("[0-9]+|[^0-9]+")
    private val REVISION = Regex("-\\d{1,9}")

    internal data class ParsedVersion(val numbers: List<Int>, val preRelease: String)

    internal data class SelectedApk(val asset: GitHubRelease.Asset, val abi: String)

    internal fun selectApk(
        assets: List<GitHubRelease.Asset>,
        abiOrder: List<String>,
        fdroid: Boolean,
    ): SelectedApk? {
        for (abi in abiOrder) {
            val suffix = if (fdroid) "-fdroid_$abi.apk" else "_$abi.apk"
            val asset = assets.firstOrNull {
                it.name.endsWith(suffix, ignoreCase = true) &&
                    (fdroid || !it.name.endsWith("-fdroid_$abi.apk", ignoreCase = true)) &&
                    isReleaseAssetUrl(it.browserDownloadUrl, it.name)
            }
            if (asset != null) return SelectedApk(asset, abi)
        }
        return null
    }

    /** Whether [url] is the asset [fileName] of a release in this repository. */
    internal fun isReleaseAssetUrl(url: String, fileName: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val path = uri.path ?: return false
        val prefix = "/${BuildConfig.REPOSITORY}/releases/download/"
        if (!path.startsWith(prefix, ignoreCase = true)) return false
        val assetPath = path.substring(prefix.length).split('/')
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("github.com", ignoreCase = true) &&
            (uri.port == -1 || uri.port == 443) && uri.userInfo == null &&
            assetPath.size == 2 && assetPath[0].isNotBlank() &&
            assetPath[0] != "." && assetPath[0] != ".." &&
            assetPath[1] == fileName
    }

    /** Percentage of a download, or null when the server did not announce its size. */
    internal fun downloadPercent(downloaded: Long, total: Long): Int? =
        if (total > 0) (downloaded * 100 / total).toInt().coerceIn(0, 100) else null

    /** @param onProgress receives the percentage, or null while it is unknown. */
    suspend fun downloadUpdate(
        context: Context,
        update: CheckUpdateResult,
        onProgress: (Int?) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val url = requireNotNull(update.downloadUrl)
        val version = requireNotNull(update.latestVersion)
        val abi = requireNotNull(update.apkAbi)
        val fileName = URI(url).path.orEmpty().substringAfterLast('/')
        require(fileName.endsWith(".apk", ignoreCase = true) && isReleaseAssetUrl(url, fileName))

        val dir = File(context.cacheDir, "updates")
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("Cannot create update cache")
        }
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        val apk = File.createTempFile("update-", ".apk", dir)
        var verified = false
        try {
            val request = UrlContentRequest(url = url, timeout = 15_000)
            val checkActive = { coroutineContext.ensureActive() }
            val downloaded = currentRoutes(request).any { route ->
                onProgress(null)
                HttpUtil.downloadToFile(route, apk, httpsOnly = true, checkActive = checkActive) { done, total ->
                    onProgress(downloadPercent(done, total))
                }
            }
            if (!downloaded) throw IOException("APK download failed")
            coroutineContext.ensureActive()
            val installed = readPackageInfo(context)
            val candidate = readPackageInfo(context, apk)
            check(installed != null && candidate != null && isExpectedUpdate(
                installed.packageName,
                PackageInfoCompat.getLongVersionCode(installed),
                candidate.packageName,
                PackageInfoCompat.getLongVersionCode(candidate),
                version,
                candidate.versionName,
            )) { "Downloaded APK does not match the expected app and version" }
            check(matchesAbi(apkAbis(apk), abi)) { "Downloaded APK does not carry the expected ABI $abi" }
            verified = true
            apk
        } finally {
            if (!verified) apk.delete()
        }
    }

    /** The exact build of the release, under a version code that Android installs over this one. */
    internal fun isExpectedUpdate(
        installedPackage: String,
        installedVersionCode: Long,
        candidatePackage: String,
        candidateVersionCode: Long,
        expectedVersionName: String,
        candidateVersionName: String?,
    ): Boolean = candidatePackage == installedPackage &&
        candidateVersionCode >= installedVersionCode &&
        candidateVersionName == expectedVersionName

    // Android 7–12L expose only the integer flags overload. Remove it when minSdk reaches 33.
    @Suppress("DEPRECATION")
    private fun readPackageInfo(context: Context, apk: File? = null): PackageInfo? {
        val manager = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val flags = PackageManager.PackageInfoFlags.of(0)
            return if (apk == null) manager.getPackageInfo(context.packageName, flags)
            else manager.getPackageArchiveInfo(apk.path, flags)
        }
        return if (apk == null) manager.getPackageInfo(context.packageName, 0)
        else manager.getPackageArchiveInfo(apk.path, 0)
    }
}
