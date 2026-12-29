package pro.depworks.frostmost.ui.main

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FrostRailTest {
    /** The rail once had its own order and left out the update and the backup until it was opened. */
    @Test
    fun theRailHasTheScreensOfTheMenuInTheirOrderUnderHome() {
        assertEquals(
            listOf(
                null,
                MainDestination.Settings,
                MainDestination.Appearance,
                MainDestination.BackupRestore,
                MainDestination.CheckUpdate,
                MainDestination.Logcat,
                MainDestination.About,
            ),
            railScreens,
        )
        assertEquals(menuModalGroups().flatMap { it.items }.mapNotNull { it.destination }, railScreens.drop(1))
    }
}
