package pro.depworks.frostmost.handler

import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.dto.GitHubRelease
import pro.depworks.frostmost.dto.UrlContentRequest
import pro.depworks.frostmost.handler.UpdateCheckerManager.UpdateChannel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdateApkSelectionTest {
    private fun asset(name: String, url: String = "https://github.com/${BuildConfig.REPOSITORY}/releases/download/1.0/$name") =
        GitHubRelease.Asset(name, url)

    @Test
    fun selectsOnlyTheInstalledEditionAndAbi() {
        val signature = asset("frostmost_1.0_arm64-v8a.apk.sig")
        val playArm64 = asset("frostmost_1.0_arm64-v8a.apk")
        val playArm32 = asset("frostmost_1.0_armeabi-v7a.apk")
        val fdroidArm32 = asset("frostmost_1.0-fdroid_armeabi-v7a.apk")
        val fdroidArm64 = asset("frostmost_1.0-fdroid_arm64-v8a.apk")
        val assets = listOf(signature, fdroidArm64, fdroidArm32, playArm32, playArm64)

        assertEquals(playArm64, UpdateCheckerManager.selectApk(assets, listOf("arm64-v8a"), fdroid = false)?.asset)
        assertEquals(fdroidArm32, UpdateCheckerManager.selectApk(assets, listOf("armeabi-v7a"), fdroid = true)?.asset)
        assertEquals("armeabi-v7a", UpdateCheckerManager.selectApk(assets, listOf("armeabi-v7a"), fdroid = true)?.abi)
        assertNull(UpdateCheckerManager.selectApk(assets, listOf("x86"), fdroid = true))
    }

    @Test
    fun triesTheLocalProxyBeforeTheDirectConnection() {
        val direct = UrlContentRequest(url = "https://github.com/a.apk", timeout = 15_000)
        assertEquals(
            listOf(direct.copy(httpPort = 10808, proxyUsername = "u", proxyPassword = "p"), direct),
            UpdateCheckerManager.routes(direct, 10808, "u", "p"),
        )
    }

    @Test
    fun onlyABuildWithTheReleaseSignerCanBeUpdatedInPlace() {
        val release = BuildConfig.RELEASE_CERT_SHA256
        assertEquals(64, release.length)
        assertTrue(UpdateCheckerManager.canInstallOver(setOf(release), release))
        assertFalse(UpdateCheckerManager.canInstallOver(setOf("00".repeat(32)), release))
        assertFalse(UpdateCheckerManager.canInstallOver(setOf(release, "00".repeat(32)), release))
        // Unreadable signers leave the decision to Android.
        assertTrue(UpdateCheckerManager.canInstallOver(emptySet(), release))
    }

    @Test
    fun downloadPercentIsUnknownWithoutASize() {
        assertNull(UpdateCheckerManager.downloadPercent(10, -1))
        assertNull(UpdateCheckerManager.downloadPercent(0, 0))
        assertEquals(0, UpdateCheckerManager.downloadPercent(0, 200))
        assertEquals(50, UpdateCheckerManager.downloadPercent(100, 200))
        assertEquals(100, UpdateCheckerManager.downloadPercent(200, 200))
    }

    @Test
    fun splitInstallKeepsItsAbiEvenWhenTheDevicePrefersAnother() {
        assertEquals(
            listOf("armeabi-v7a"),
            UpdateCheckerManager.apkAbiOrder(setOf("armeabi-v7a"), listOf("arm64-v8a"), listOf("arm64-v8a", "armeabi-v7a")),
        )
    }

    @Test
    fun universalInstallUpdatesToTheAbiTheProcessRunsWith() {
        val universal = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        assertEquals(
            listOf("arm64-v8a", "universal"),
            UpdateCheckerManager.apkAbiOrder(universal, listOf("arm64-v8a"), listOf("arm64-v8a", "armeabi-v7a")),
        )
        // A 32-bit process on a 64-bit device was installed with the 32-bit libraries.
        assertEquals(
            listOf("armeabi-v7a", "universal"),
            UpdateCheckerManager.apkAbiOrder(universal, listOf("armeabi-v7a", "armeabi"), listOf("arm64-v8a", "armeabi-v7a")),
        )
        assertEquals(listOf("universal"), UpdateCheckerManager.apkAbiOrder(universal, listOf("riscv64"), listOf("riscv64")))
    }

    @Test
    fun unreadableInstallFallsBackToTheDeviceOrder() {
        assertEquals(
            listOf("x86_64", "x86", "universal"),
            UpdateCheckerManager.apkAbiOrder(emptySet(), listOf("x86_64"), listOf("x86_64", "x86")),
        )
    }

    @Test
    fun universalFallbackIsUsedOnlyWhenTheSplitIsMissing() {
        val playUniversal = asset("frostmost_1.0_universal.apk")
        val playArm64 = asset("frostmost_1.0_arm64-v8a.apk")
        val order = listOf("arm64-v8a", "universal")

        assertEquals(playArm64, UpdateCheckerManager.selectApk(listOf(playUniversal, playArm64), order, fdroid = false)?.asset)
        val fallback = UpdateCheckerManager.selectApk(listOf(playUniversal), order, fdroid = false)
        assertEquals(playUniversal, fallback?.asset)
        assertEquals("universal", fallback?.abi)
    }

    @Test
    fun readsAbisFromApkLibraries(@TempDir dir: File) {
        fun apk(name: String, vararg entries: String) = File(dir, name).also { file ->
            ZipOutputStream(file.outputStream()).use { zip ->
                entries.forEach { zip.putNextEntry(ZipEntry(it)); zip.closeEntry() }
            }
        }
        val split = apk("split.apk", "AndroidManifest.xml", "lib/arm64-v8a/libgojni.so", "lib/arm64-v8a/libhev.so")
        val universal = apk("universal.apk", "lib/arm64-v8a/a.so", "lib/x86/a.so", "lib/armeabi-v7a/a.so")

        assertEquals(setOf("arm64-v8a"), UpdateCheckerManager.apkAbis(split))
        assertEquals(setOf("arm64-v8a", "x86", "armeabi-v7a"), UpdateCheckerManager.apkAbis(universal))
        assertTrue(UpdateCheckerManager.matchesAbi(setOf("arm64-v8a"), "arm64-v8a"))
        assertFalse(UpdateCheckerManager.matchesAbi(setOf("arm64-v8a", "x86"), "arm64-v8a"))
        assertFalse(UpdateCheckerManager.matchesAbi(setOf("x86"), "arm64-v8a"))
        assertTrue(UpdateCheckerManager.matchesAbi(setOf("arm64-v8a", "x86"), "universal"))
        assertFalse(UpdateCheckerManager.matchesAbi(setOf("arm64-v8a"), "universal"))
    }

    @Test
    fun releaseBuildsReadStableAndOtherBuildsReadUnstable() {
        assertEquals(UpdateChannel.STABLE, UpdateCheckerManager.channelFor("1.0.0", includeUnstable = false))
        assertEquals(UpdateChannel.STABLE, UpdateCheckerManager.channelFor("1.0.0-2", includeUnstable = false))
        assertEquals(UpdateChannel.UNSTABLE, UpdateCheckerManager.channelFor("1.0.0-2", includeUnstable = true))
        assertEquals(UpdateChannel.UNSTABLE, UpdateCheckerManager.channelFor("1.0.1rc", includeUnstable = false))
        assertEquals(UpdateChannel.UNSTABLE, UpdateCheckerManager.channelFor("0.9.9rc+699fdf86", includeUnstable = false))
        assertEquals(UpdateChannel.UNSTABLE, UpdateCheckerManager.channelFor("1.0.0+699fdf86", includeUnstable = false))
    }

    @Test
    fun numericSuffixIsARevisionNotAPreRelease() {
        assertTrue(UpdateCheckerManager.compareVersions("1.0.0-2", "1.0.0") > 0)
        assertTrue(UpdateCheckerManager.compareVersions("1.0.0-3", "1.0.0-2") > 0)
        assertTrue(UpdateCheckerManager.compareVersions("1.0.1rc", "1.0.0-2") > 0)
        assertTrue(UpdateCheckerManager.compareVersions("1.0.0-rc1", "1.0.0") < 0)
        assertEquals(0, UpdateCheckerManager.compareVersions("v1.0.0-2", "1.0.0-2"))
    }

    @Test
    fun installerSelectsTheUpdateSource() {
        assertEquals(UpdateSource.GOOGLE_PLAY, InstallSourceResolver.fromInstaller("com.android.vending"))
        assertEquals(UpdateSource.FDROID, InstallSourceResolver.fromInstaller("org.fdroid.fdroid"))
        assertEquals(UpdateSource.FDROID, InstallSourceResolver.fromInstaller("com.looker.droidify"))
        assertEquals(UpdateSource.GITHUB, InstallSourceResolver.fromInstaller("com.google.android.packageinstaller"))
        assertEquals(UpdateSource.GITHUB, InstallSourceResolver.fromInstaller(null))
    }

    @Test
    fun rejectsDownloadsOutsideTheReleaseRepository() {
        val name = "frostmost_1.0_arm64-v8a.apk"
        val valid = asset(name)
        val outside = asset(name, "https://github.com/another/project/releases/download/1.0/$name")
        val signature = asset("$name.sig")

        assertTrue(UpdateCheckerManager.isReleaseAssetUrl(valid.browserDownloadUrl, name))
        assertFalse(UpdateCheckerManager.isReleaseAssetUrl(valid.browserDownloadUrl.replace("https:", "http:"), name))
        assertFalse(UpdateCheckerManager.isReleaseAssetUrl(valid.browserDownloadUrl.replace("github.com", "example.com"), name))
        assertFalse(UpdateCheckerManager.isReleaseAssetUrl(valid.browserDownloadUrl, "other.apk"))
        assertNull(UpdateCheckerManager.selectApk(listOf(outside, signature), listOf("arm64-v8a"), fdroid = false))
        assertNull(UpdateCheckerManager.selectApk(listOf(valid), listOf("arm64-v8a"), fdroid = true))
    }

    /** Unstable builds of one version share the code, and Android installs them over each other. */
    @Test
    fun acceptsExactlyThePublishedBuildWithoutADowngrade() {
        fun accepts(code: Long, name: String?, candidate: String = "app") =
            UpdateCheckerManager.isExpectedUpdate("app", 767, candidate, code, "1.0.2rc5+bbbbbbbb", name)
        assertTrue(accepts(767, "1.0.2rc5+bbbbbbbb"))
        assertTrue(accepts(768, "1.0.2rc5+bbbbbbbb"))
        assertFalse(accepts(766, "1.0.2rc5+bbbbbbbb"))
        assertFalse(accepts(768, "1.0.2rc5+aaaaaaaa"))
        assertFalse(accepts(768, "1.0.2rc5"))
        assertFalse(accepts(768, null))
        assertFalse(accepts(768, "1.0.2rc5+bbbbbbbb", candidate = "app.fdroid"))
    }
}
