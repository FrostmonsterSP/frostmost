package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InstallSourceTest {
    @Test
    fun installerSelectsTheUpdateSource() {
        assertEquals(UpdateSource.GOOGLE_PLAY, InstallSourceResolver.fromInstaller("com.android.vending"))
        assertEquals(UpdateSource.FDROID, InstallSourceResolver.fromInstaller("org.fdroid.fdroid"))
        assertEquals(UpdateSource.FDROID, InstallSourceResolver.fromInstaller("com.looker.droidify"))
        assertEquals(UpdateSource.GITHUB, InstallSourceResolver.fromInstaller("com.google.android.packageinstaller"))
        assertEquals(UpdateSource.GITHUB, InstallSourceResolver.fromInstaller(null))
    }

    @Test
    fun onlyStoresDeliverUpdatesThemselves() {
        assertTrue(UpdateSource.GOOGLE_PLAY.isStore)
        assertTrue(UpdateSource.FDROID.isStore)
        assertFalse(UpdateSource.GITHUB.isStore)
    }

    @Test
    fun theStorePageBelongsToTheInstalledPackage() {
        assertEquals("market://details?id=pro.depworks.frostmost", storePageUri("pro.depworks.frostmost"))
        assertEquals("market://details?id=pro.depworks.frostmost.fdroid", storePageUri("pro.depworks.frostmost.fdroid"))
    }
}
