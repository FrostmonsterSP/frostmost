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
                MainDestination.Logcat,
                MainDestination.About,
            ),
            railService,
        )
    }
}
