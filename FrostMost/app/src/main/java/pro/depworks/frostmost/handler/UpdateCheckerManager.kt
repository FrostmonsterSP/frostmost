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
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.util.HttpUtil
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object UpdateCheckerManager {
    /** Asset suffix of the APK that carries every ABI. */
    internal const val UNIVERSAL_ABI = "universal"

    /**
     * Checks the release channel of this build for a newer APK of the same edition and ABI.
     *
     * @param includeUnstable the user's opt-in to unstable releases; a non-release build
     * always reads the unstable channel.
     */
    suspend fun checkForUpdate(
        context: Context,
        includeUnstable: Boolean = false,
    ): CheckUpdateResult = withContext(Dispatchers.IO) {
        // Store-delivered installs must be updated by their store; until that path exists
        // the store checker reports NotImplemented and GitHub stays the source.
        val source = InstallSourceResolver.resolve(context)
        when (val store = StoreUpdateChecker.check(context, source)) {
            is StoreUpdateChecker.Result.Checked -> return@withContext store.result
            StoreUpdateChecker.Result.NotImplemented -> Unit
        }

        val channel = channelFor(BuildConfig.VERSION_NAME, includeUnstable)
        val response = fetch("${AppConfig.APP_API_URL}?per_page=$RELEASE_PAGE_SIZE")
        val releases = JsonUtil.fromJsonSafe(response, Array<GitHubRelease>::class.java)?.toList()
        checkNotNull(releases) { "Invalid release response" }
        val latestRelease = pickRelease(releases, channel)
            ?: return@withContext CheckUpdateResult(hasUpdate = false)

        val latestVersion = latestRelease.tagName.removePrefix("v")
        LogUtil.i(
            AppConfig.TAG,
            "Latest ${channel.name.lowercase()} release: $latestVersion (current: ${BuildConfig.VERSION_NAME})"
        )

        return@withContext if (isUpdate(latestVersion, BuildConfig.VERSION_NAME)) {
            val abiOrder = apkAbiOrder(
                installedAbis = apkAbis(File(context.applicationInfo.sourceDir)),
                runtimeAbis = runtimeAbis(),
                deviceAbis = Build.SUPPORTED_ABIS.toList(),
            )
            val selected = selectApk(latestRelease.assets, abiOrder, BuildConfig.FLAVOR == FDROID_FLAVOR)
                ?: error("No APK for ${BuildConfig.FLAVOR} $abiOrder in $latestVersion")
            CheckUpdateResult(
                hasUpdate = true,
                latestVersion = latestVersion,
                releaseNotes = latestRelease.body,
                downloadUrl = selected.asset.browserDownloadUrl,
                isPreRelease = latestRelease.isUnstable,
                apkAbi = selected.abi,
                canInstallOver = canInstallOver(installedSigners(context), BuildConfig.RELEASE_CERT_SHA256),
            )
        } else {
            CheckUpdateResult(hasUpdate = false)
        }
    }

    private const val RELEASE_PAGE_SIZE = 30
    private const val FDROID_FLAVOR = "fdroid"

    private fun fetch(url: String): String =
        currentRoutes(UrlContentRequest(url = url, timeout = 5000))
            .firstNotNullOfOrNull { route -> HttpUtil.getUrlContent(route)?.takeIf { it.isNotEmpty() } }
            ?: throw IllegalStateException("Failed to get response")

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

    /** The channel a release belongs to is told by [GitHubRelease.isUnstable]. */
    enum class UpdateChannel { STABLE, UNSTABLE }

    /** A release build (`1.0.0`, `1.0.0-2`) reads stable; `rc` or `+sha` builds read unstable. */
    internal fun channelFor(versionName: String, includeUnstable: Boolean): UpdateChannel =
        if (includeUnstable || !isReleaseVersion(versionName)) UpdateChannel.UNSTABLE else UpdateChannel.STABLE

    internal fun isReleaseVersion(versionName: String): Boolean =
        '+' !in versionName && parseVersion(versionName).preRelease.isEmpty()

    /**
     * The newest release visible to [channel]. The unstable channel also sees stable releases,
     * so an unstable build moves on to the stable release that supersedes it. Of several builds of
     * one version the one published last is the newest.
     */
    internal fun pickRelease(releases: List<GitHubRelease>, channel: UpdateChannel): GitHubRelease? =
        releases
            .filter { channel == UpdateChannel.UNSTABLE || !it.isUnstable }
            .maxWithOrNull { a, b ->
                // Publication times share one format and time zone, so they order as text.
                compareVersions(a.tagName, b.tagName).takeIf { it != 0 } ?: a.publishedAt.compareTo(b.publishedAt)
            }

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
                    isReleaseApkUrl(it.browserDownloadUrl, it.name)
            }
            if (asset != null) return SelectedApk(asset, abi)
        }
        return null
    }

    internal fun isReleaseApkUrl(url: String, fileName: String? = null): Boolean {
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
            assetPath[1].endsWith(".apk", ignoreCase = true) &&
            (fileName == null || assetPath[1] == fileName)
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
        require(isReleaseApkUrl(url))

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
                installed.versionName,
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

    internal fun isExpectedUpdate(
        installedPackage: String,
        installedVersionCode: Long,
        installedVersionName: String?,
        candidatePackage: String,
        candidateVersionCode: Long,
        expectedVersionName: String,
        candidateVersionName: String?,
    ): Boolean = candidatePackage == installedPackage && candidateVersionName != null && when {
        candidateVersionCode > installedVersionCode -> compareVersions(candidateVersionName, expectedVersionName) == 0
        // Unstable builds of one version share the code, so only the exact build of the release will do.
        candidateVersionCode == installedVersionCode ->
            candidateVersionName == expectedVersionName && buildOf(candidateVersionName).isNotEmpty() &&
                candidateVersionName != installedVersionName
        else -> false
    }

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
