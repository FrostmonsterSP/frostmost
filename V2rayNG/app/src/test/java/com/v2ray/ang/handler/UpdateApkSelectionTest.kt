package com.v2ray.ang.handler

import com.v2ray.ang.BuildConfig
import com.v2ray.ang.dto.GitHubRelease
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UpdateApkSelectionTest {
    private fun asset(name: String, url: String = "https://github.com/${BuildConfig.REPOSITORY}/releases/download/1.0/$name") =
        GitHubRelease.Asset(name, url)

    @Test
    fun selectsAnApkForTheInstalledEditionAndPreferredSupportedAbi() {
        val signature = asset("frostmost_1.0_arm64-v8a.apk.sig")
        val playArm64 = asset("frostmost_1.0_arm64-v8a.apk")
        val playArm32 = asset("frostmost_1.0_armeabi-v7a.apk")
        val fdroidArm64 = asset("frostmost_1.0-fdroid_arm64-v8a.apk")
        val assets = listOf(signature, fdroidArm64, playArm32, playArm64)
        val abis = listOf("arm64-v8a", "armeabi-v7a")

        assertEquals(playArm64, UpdateCheckerManager.selectApk(assets, abis, fdroid = false))
        assertEquals(fdroidArm64, UpdateCheckerManager.selectApk(assets, abis, fdroid = true))
    }

    @Test
    fun fallsBackToAnotherSupportedAbiThenToTheMatchingUniversalApk() {
        val playArm32 = asset("frostmost_1.0_armeabi-v7a.apk")
        val playUniversal = asset("frostmost_1.0_universal.apk")
        val fdroidUniversal = asset("frostmost_1.0-fdroid_universal.apk")
        val assets = listOf(playUniversal, playArm32, fdroidUniversal)

        assertEquals(
            playArm32,
            UpdateCheckerManager.selectApk(assets, listOf("arm64-v8a", "armeabi-v7a"), fdroid = false),
        )
        assertEquals(playUniversal, UpdateCheckerManager.selectApk(assets, listOf("x86"), fdroid = false))
        assertEquals(fdroidUniversal, UpdateCheckerManager.selectApk(assets, emptyList(), fdroid = true))
    }

    @Test
    fun rejectsMissingApksAndDownloadsOutsideTheReleaseRepository() {
        val name = "frostmost_1.0_arm64-v8a.apk"
        val valid = asset(name)
        val outside = asset(name, "https://github.com/another/project/releases/download/1.0/$name")
        val signature = asset("$name.sig")
        val wrongAbi = asset("frostmost_1.0_x86_64.apk")

        assertTrue(UpdateCheckerManager.isReleaseApkUrl(valid.browserDownloadUrl, name))
        assertFalse(UpdateCheckerManager.isReleaseApkUrl(valid.browserDownloadUrl.replace("https:", "http:")))
        assertFalse(UpdateCheckerManager.isReleaseApkUrl(valid.browserDownloadUrl.replace("github.com", "example.com")))
        assertFalse(UpdateCheckerManager.isReleaseApkUrl(valid.browserDownloadUrl, "other.apk"))
        assertNull(UpdateCheckerManager.selectApk(listOf(outside, signature, wrongAbi), listOf("x86"), fdroid = false))
        assertNull(UpdateCheckerManager.selectApk(listOf(valid), listOf("arm64-v8a"), fdroid = true))
    }

    @Test
    fun acceptsOnlyTheExpectedNewerPackage() {
        val installed = "pro.depworks.frostmost"
        assertTrue(UpdateCheckerManager.isExpectedUpdate(installed, 757, installed, 758, "0.9.3", "0.9.3"))
        assertFalse(UpdateCheckerManager.isExpectedUpdate(installed, 757, "$installed.fdroid", 758, "0.9.3", "0.9.3"))
        assertFalse(UpdateCheckerManager.isExpectedUpdate(installed, 757, installed, 757, "0.9.3", "0.9.3"))
        assertFalse(UpdateCheckerManager.isExpectedUpdate(installed, 757, installed, 756, "0.9.3", "0.9.3"))
        assertFalse(UpdateCheckerManager.isExpectedUpdate(installed, 757, installed, 758, "0.9.3", null))
        assertFalse(UpdateCheckerManager.isExpectedUpdate(installed, 757, installed, 758, "0.9.3", "0.9.2"))
    }
}
