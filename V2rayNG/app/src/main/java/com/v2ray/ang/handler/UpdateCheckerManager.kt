package com.v2ray.ang.handler

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.BuildConfig
import com.v2ray.ang.dto.CheckUpdateResult
import com.v2ray.ang.dto.GitHubRelease
import com.v2ray.ang.dto.UrlContentRequest
import com.v2ray.ang.extension.concatUrl
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import java.io.File
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object UpdateCheckerManager {
    suspend fun checkForUpdate(includePreRelease: Boolean = false): CheckUpdateResult = withContext(Dispatchers.IO) {
        val url = if (includePreRelease) {
            AppConfig.APP_API_URL
        } else {
            AppConfig.APP_API_URL.concatUrl("latest")
        }

        val proxyUsername = SettingsManager.getSocksUsername()
        val proxyPassword = SettingsManager.getSocksPassword()

        var response = HttpUtil.getUrlContent(
            UrlContentRequest(
                url = url,
                timeout = 5000
            )
        )
        if (response.isNullOrEmpty()) {
            val httpPort = SettingsManager.getHttpPort()
            response = HttpUtil.getUrlContent(
                UrlContentRequest(
                    url = url,
                    timeout = 5000,
                    httpPort = httpPort,
                    proxyUsername = proxyUsername,
                    proxyPassword = proxyPassword
                )
            )
                ?: throw IllegalStateException("Failed to get response")
        }

        val latestRelease = if (includePreRelease) {
            JsonUtil.fromJsonSafe(response, Array<GitHubRelease>::class.java)
                ?.firstOrNull()
                ?: throw IllegalStateException("No pre-release found")
        } else {
            JsonUtil.fromJsonSafe(response, GitHubRelease::class.java)
        }
        checkNotNull(latestRelease) { "Invalid release response" }

        val latestVersion = latestRelease.tagName.removePrefix("v")
        LogUtil.i(
            AppConfig.TAG,
            "Found new version: $latestVersion (current: ${BuildConfig.VERSION_NAME})"
        )

        return@withContext if (compareVersions(latestVersion, BuildConfig.VERSION_NAME) > 0) {
            val asset = selectApk(
                latestRelease.assets,
                Build.SUPPORTED_ABIS.toList(),
                BuildConfig.APPLICATION_ID.endsWith(".fdroid"),
            ) ?: error("No compatible APK found")
            CheckUpdateResult(
                hasUpdate = true,
                latestVersion = latestVersion,
                releaseNotes = latestRelease.body,
                downloadUrl = asset.browserDownloadUrl,
                isPreRelease = latestRelease.prerelease
            )
        } else {
            CheckUpdateResult(hasUpdate = false)
        }
    }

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
        return v1.preRelease.compareTo(v2.preRelease).coerceIn(-1, 1)
    }

    /**
     * Parses a release tag or version name such as `0.9.0rc`, `v0.9.0-rc1` or `2.3.15`.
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

        return ParsedVersion(numbers, preRelease.toString().trimStart('-', '+', '_', ' '))
    }

    internal data class ParsedVersion(val numbers: List<Int>, val preRelease: String)

    internal fun selectApk(
        assets: List<GitHubRelease.Asset>,
        supportedAbis: List<String>,
        fdroid: Boolean,
    ): GitHubRelease.Asset? {
        for (abi in supportedAbis + "universal") {
            val suffix = if (fdroid) "-fdroid_$abi.apk" else "_$abi.apk"
            val asset = assets.firstOrNull {
                it.name.endsWith(suffix, ignoreCase = true) &&
                    (fdroid || !it.name.endsWith("-fdroid_$abi.apk", ignoreCase = true)) &&
                    isReleaseApkUrl(it.browserDownloadUrl, it.name)
            }
            if (asset != null) return asset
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

    suspend fun downloadUpdate(context: Context, update: CheckUpdateResult): File = withContext(Dispatchers.IO) {
        val url = requireNotNull(update.downloadUrl)
        val version = requireNotNull(update.latestVersion)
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
            val downloaded = HttpUtil.downloadToFile(request, apk, httpsOnly = true, checkActive = checkActive) ||
                HttpUtil.downloadToFile(
                    request.copy(
                        httpPort = SettingsManager.getHttpPort(),
                        proxyUsername = SettingsManager.getSocksUsername(),
                        proxyPassword = SettingsManager.getSocksPassword(),
                    ),
                    apk,
                    httpsOnly = true,
                    checkActive = checkActive,
                )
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
            verified = true
            apk
        } finally {
            if (!verified) apk.delete()
        }
    }

    internal fun isExpectedUpdate(
        installedPackage: String,
        installedVersionCode: Long,
        candidatePackage: String,
        candidateVersionCode: Long,
        expectedVersionName: String,
        candidateVersionName: String?,
    ): Boolean = candidatePackage == installedPackage &&
        candidateVersionCode > installedVersionCode &&
        candidateVersionName != null && compareVersions(candidateVersionName, expectedVersionName) == 0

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
