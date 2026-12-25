package pro.depworks.frostmost.handler

import android.util.Log
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.dto.ReleaseManifest

class ReleaseChannelTest : MmkvStorageTestCase() {
    private val rc = ReleaseManifest("1.0.2rc5+aaaaaaaa", 767, 2_000)
    private val hotfix = ReleaseManifest("1.0.1-2", 761, 3_000)
    private val stable = ReleaseManifest("1.0.2", 768, 4_000)

    private fun offered(manifest: ReleaseManifest, installedCode: Int, installedTime: Long) =
        ReleaseChannel.isUpdate(manifest.versionCode, manifest.commitTime, installedCode, installedTime)

    @Test
    fun aHotfixOfThePreviousVersionDoesNotReplaceTheUnstableBuild() {
        assertEquals(rc, ReleaseChannel.newest(listOf(hotfix, rc)))
    }

    @Test
    fun aStableReleaseSupersedesItsCandidates() {
        assertEquals(stable, ReleaseChannel.newest(listOf(rc, stable)))
    }

    @Test
    fun ofEqualCodesTheLaterCommitWins() {
        val next = rc.copy(versionName = "1.0.2rc5+bbbbbbbb", commitTime = 2_500)
        assertEquals(next, ReleaseChannel.newest(listOf(next, rc)))
        assertNull(ReleaseChannel.newest(emptyList()))
    }

    @Test
    fun onlyALaterCommitWithoutADowngradeIsAnUpdate() {
        assertTrue(offered(rc, 767, 1_999))
        assertTrue(offered(rc, 766, 1_999))
        // The installed build itself, and a newer local build.
        assertFalse(offered(rc, 767, 2_000))
        assertFalse(offered(rc, 767, 2_001))
        // Android would refuse the lower code.
        assertFalse(offered(hotfix, 767, 2_000))
    }

    @Test
    fun aManifestWithoutUsableFieldsIsNoManifest() {
        assertEquals(
            rc,
            ReleaseManifest.parse("""{"versionName":"1.0.2rc5+aaaaaaaa","versionCode":767,"commitTime":2000}"""),
        )
        listOf(
            null, "", "not json", "[]", "{}",
            """{"versionCode":767,"commitTime":2000}""",
            """{"versionName":"1.0.2","commitTime":2000}""",
            """{"versionName":"1.0.2","versionCode":768}""",
        ).forEach { json -> mockStatic(Log::class.java).use { assertNull(ReleaseManifest.parse(json), "$json") } }
    }

    @Test
    fun theBuildKnowsItsCommitAndBaseCode() {
        assertTrue(BuildConfig.COMMIT_TIME > 1_700_000_000L)
        // The code in the APK adds an offset for the ABI: 4000767 instead of 767.
        assertTrue(BuildConfig.BASE_VERSION_CODE in 1..999_999)
    }
}
