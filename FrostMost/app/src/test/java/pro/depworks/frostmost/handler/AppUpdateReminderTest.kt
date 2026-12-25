package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.CheckUpdateResult
import pro.depworks.frostmost.dto.ReleaseManifest

class AppUpdateReminderTest : MmkvStorageTestCase() {
    private val unstableBuild = ReleaseManifest("1.0.2rc5+aaaaaaaa", 767, 2_000)
    private val stableBuild = ReleaseManifest("1.0.1", 760, 1_000)
    private val offer =
        AppUpdateOffer("1.0.2rc5+bbbbbbbb", isPreRelease = true, versionCode = 767, commitTime = 2_500)

    private fun visible(
        offer: AppUpdateOffer?,
        source: UpdateSource = UpdateSource.GITHUB,
        installed: ReleaseManifest = unstableBuild,
        dismissed: String? = null,
        accepted: String? = null,
        unstable: Boolean = false,
    ) = AppUpdateReminder.visibleOffer(offer, source, installed, dismissed, accepted, unstable)

    @Test
    fun offersALaterBuildOnly() {
        assertEquals(offer, visible(offer))
        assertNull(visible(null))
        assertNull(visible(offer.copy(commitTime = 2_000)))
        assertNull(visible(offer.copy(versionCode = 766)))
    }

    @Test
    fun aRefusalHidesThatBuildButNotAnother() {
        assertNull(visible(offer, dismissed = offer.version))
        assertEquals(offer, visible(offer, dismissed = "1.0.2rc5+cccccccc"))
    }

    @Test
    fun anAcceptedBuildIsNotOfferedOverItsOwnDownload() {
        assertNull(visible(offer, accepted = offer.version))
        assertEquals(offer, visible(offer, accepted = "1.0.2rc5+cccccccc"))
    }

    @Test
    fun anUnstableReleaseNeedsTheSettingOrAnUnstableBuild() {
        assertNull(visible(offer, installed = stableBuild))
        assertEquals(offer, visible(offer, installed = stableBuild, unstable = true))
        val release = AppUpdateOffer("1.0.2", versionCode = 768, commitTime = 4_000)
        assertEquals(release, visible(release, installed = stableBuild))
    }

    @Test
    fun aStoreCopyIsOfferedNothing() {
        assertNull(visible(offer, source = UpdateSource.GOOGLE_PLAY))
        assertNull(visible(offer, source = UpdateSource.FDROID))
    }

    @Test
    fun notifiesOncePerBuild() {
        assertTrue(AppUpdateReminder.shouldNotify(offer, null))
        assertFalse(AppUpdateReminder.shouldNotify(offer, offer.version))
        assertTrue(AppUpdateReminder.shouldNotify(offer, "1.0.2rc5+cccccccc"))
        assertFalse(AppUpdateReminder.shouldNotify(null, null))
    }

    @Test
    fun theStoredOfferIsReadBack() {
        AppUpdateReminder.store(
            CheckUpdateResult(true, "1.0.2", releaseNotes = "notes", versionCode = 768, commitTime = 4_000)
        )
        assertEquals(
            AppUpdateOffer("1.0.2", "notes", versionCode = 768, commitTime = 4_000),
            AppUpdateReminder.storedOffer(),
        )
    }

    @Test
    fun aCheckWithoutAnUpdateClearsTheOffer() {
        AppUpdateReminder.store(CheckUpdateResult(true, "1.0.2", versionCode = 768, commitTime = 4_000))
        AppUpdateReminder.store(CheckUpdateResult(false))
        assertNull(AppUpdateReminder.storedOffer())
    }

    /** Builds up to 1.0.2rc4 stored no commit time; the next check replaces such an offer. */
    @Test
    fun anOfferStoredByAnOlderBuildIsReadButNotShown() {
        settingsValues[AppConfig.PREF_APP_UPDATE_OFFER] =
            """{"version":"99.0.0","notes":"notes","preRelease":false}"""
        val stored = AppUpdateReminder.storedOffer()
        assertEquals("99.0.0", stored?.version)
        assertNull(visible(stored))
    }

    @Test
    fun theCommitIsNotShownToTheUser() {
        assertEquals("1.0.2rc5", offer.displayVersion)
    }
}
