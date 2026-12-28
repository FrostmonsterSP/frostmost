package pro.depworks.frostmost.handler

import org.mockito.Mockito.mockStatic
import kotlinx.coroutines.test.runTest
import java.io.IOException
import android.util.Log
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
        dismissedAt: Long = NOW,
        now: Long = NOW,
    ) = AppUpdateReminder.visibleOffer(offer, source, installed, dismissed, dismissedAt, now, accepted, unstable)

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
    fun aRefusedBuildIsOfferedAgainAfterSevenDays() {
        assertNull(visible(offer, dismissed = offer.version, now = NOW + SEVEN_DAYS - 1))
        assertEquals(offer, visible(offer, dismissed = offer.version, now = NOW + SEVEN_DAYS))
    }

    /** A clock set back must not hide the offer for longer than the delay. */
    @Test
    fun aRefusalFromTheFutureHidesNothing() {
        assertEquals(offer, visible(offer, dismissed = offer.version, now = NOW - 1))
    }

    /** Builds up to 1.0.2rc7 stored no time of the refusal. */
    @Test
    fun aRefusalWithoutATimeHasExpired() {
        assertEquals(offer, visible(offer, dismissed = offer.version, dismissedAt = 0))
    }

    @Test
    fun aRefusalIsStoredWithItsTimeAndAllowsAnotherNotification() {
        settingsValues[AppConfig.PREF_APP_UPDATE_NOTIFIED] = offer.version
        AppUpdateReminder.storeRefusal(offer.version, NOW)
        assertEquals(offer.version, settingsValues[AppConfig.PREF_APP_UPDATE_DISMISSED])
        assertEquals(NOW, MmkvManager.decodeSettingsLong(AppConfig.PREF_APP_UPDATE_DISMISSED_AT, 0))
        assertTrue(
            AppUpdateReminder.shouldNotify(
                offer,
                MmkvManager.decodeSettingsString(AppConfig.PREF_APP_UPDATE_NOTIFIED),
            )
        )
    }

    /** "Update" is a question of the user, so "Not now" said before does not answer it. */
    @Test
    fun askingForAnUpdateVoidsTheRefusal() {
        AppUpdateReminder.storeRefusal(offer.version, NOW)
        AppUpdateReminder.forgetAnswer()
        assertEquals(offer, visible(offer, dismissed = MmkvManager.decodeSettingsString(AppConfig.PREF_APP_UPDATE_DISMISSED)))
    }

    @Test
    fun anAskedCheckTellsWhatCameOfIt() = runTest {
        assertEquals(AppUpdateCheck.FOUND, AppUpdateReminder.ask({}, { offer }))
        assertEquals(AppUpdateCheck.LATEST, AppUpdateReminder.ask({}, { null }))
    }

    /** GitHub may not answer now, but the release found before is still there, and its refusal is void. */
    @Test
    fun aFailedAskedCheckOffersWhatWasFoundBefore() = runTest {
        AppUpdateReminder.storeRefusal(offer.version, NOW)
        val stored = { visible(offer, dismissed = MmkvManager.decodeSettingsString(AppConfig.PREF_APP_UPDATE_DISMISSED)) }
        assertNull(stored())
        mockStatic(Log::class.java).use {
            assertEquals(AppUpdateCheck.FOUND, AppUpdateReminder.ask({ throw IOException("synthetic") }, stored))
            assertEquals(AppUpdateCheck.FAILED, AppUpdateReminder.ask({ throw IOException("synthetic") }, { null }))
        }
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

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val SEVEN_DAYS = 7 * 24 * 60 * 60 * 1000L
    }
}
