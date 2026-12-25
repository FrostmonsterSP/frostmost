package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.CheckUpdateResult

class AppUpdateReminderTest : MmkvStorageTestCase() {
    private val release = AppUpdateOffer("1.0.2")

    private fun visible(
        offer: AppUpdateOffer?,
        installed: String = "1.0.1",
        dismissed: String? = null,
        accepted: String? = null,
        unstable: Boolean = false,
    ) = AppUpdateReminder.visibleOffer(offer, installed, dismissed, accepted, unstable)

    @Test
    fun offersANewerRelease() {
        assertEquals(release, visible(release))
        assertNull(visible(null))
    }

    @Test
    fun anInstalledVersionIsNotOffered() {
        assertNull(visible(release, installed = "1.0.2"))
        assertNull(visible(release, installed = "1.0.3"))
    }

    @Test
    fun aRefusalHidesThatVersionButNotTheNextOne() {
        assertNull(visible(release, dismissed = "1.0.2"))
        assertEquals(release, visible(release, dismissed = "1.0.1-2"))
    }

    @Test
    fun anAcceptedVersionIsNotOfferedOverItsOwnDownload() {
        assertNull(visible(release, accepted = "1.0.2"))
    }

    @Test
    fun anUnstableReleaseNeedsTheSettingOrAnUnstableBuild() {
        val unstable = AppUpdateOffer("1.0.2rc4+1a2b3c4d", isPreRelease = true)
        assertNull(visible(unstable))
        assertEquals(unstable, visible(unstable, unstable = true))
        assertEquals(unstable, visible(unstable, installed = "1.0.2rc3+71a6de36"))
    }

    @Test
    fun aLaterBuildOfTheSameVersionIsOfferedAndRefusedOnItsOwn() {
        val later = AppUpdateOffer("1.0.2rc3+b2dfe858", isPreRelease = true)
        val installed = "1.0.2rc3+71a6de36"
        assertEquals(later, visible(later, installed))
        assertNull(visible(later, installed = later.version))
        assertNull(visible(later, installed, dismissed = later.version))
        assertEquals(later, visible(later, installed, dismissed = "1.0.2rc3+00000000"))
        assertTrue(AppUpdateReminder.shouldNotify(later, "1.0.2rc3+00000000"))
        assertFalse(AppUpdateReminder.shouldNotify(later, later.version))
    }

    @Test
    fun notifiesOncePerVersion() {
        assertTrue(AppUpdateReminder.shouldNotify(release, null))
        assertFalse(AppUpdateReminder.shouldNotify(release, "1.0.2"))
        assertTrue(AppUpdateReminder.shouldNotify(release, "1.0.1"))
        assertFalse(AppUpdateReminder.shouldNotify(null, null))
    }

    @Test
    fun theStoredOfferIsReadBackUntilItIsRefused() {
        AppUpdateReminder.store(CheckUpdateResult(true, "99.0.0", releaseNotes = "notes"))
        assertEquals(AppUpdateOffer("99.0.0", "notes"), AppUpdateReminder.pendingOffer())

        settingsValues[AppConfig.PREF_APP_UPDATE_DISMISSED] = "99.0.0"
        assertNull(AppUpdateReminder.pendingOffer())
    }

    @Test
    fun aCheckWithoutAnUpdateClearsTheOffer() {
        AppUpdateReminder.store(CheckUpdateResult(true, "99.0.0"))
        AppUpdateReminder.store(CheckUpdateResult(false))
        assertNull(AppUpdateReminder.pendingOffer())
    }

    @Test
    fun theCommitIsNotShownToTheUser() {
        assertEquals("1.0.2rc4", AppUpdateOffer("1.0.2rc4+1a2b3c4d").displayVersion)
    }
}
