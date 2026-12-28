package pro.depworks.frostmost.ui.main

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FrostRailTest {
    @Test
    fun collapsedRailHoldsNothingThePageHasAButtonFor() {
        assertEquals(listOf(null, MainDestination.Settings), railPrimary)
    }

    @Test
    fun expandedRailAddsServiceDestinationsWithoutHeaderCommands() {
        assertEquals(
            listOf(
                MainDestination.BackupRestore,
                MainDestination.CheckUpdate,
            ),
            railService,
        )
    }

    @Test
    fun appearanceLogsAndAboutStandAtTheBottom() {
        assertEquals(listOf(MainDestination.Appearance, MainDestination.Logcat, MainDestination.About), railBottom)
    }
}
