package pro.depworks.frostmost.ui.main

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FrostRailTest {
    @Test
    fun collapsedRailStartsWithHomeAndContainsOnlyPermanentSections() {
        assertEquals(
            listOf(
                null,
                MainDestination.Subscriptions,
                MainDestination.PerAppProxy,
                MainDestination.Routing,
                MainDestination.UserAssets,
                MainDestination.Settings,
            ),
            railPrimary,
        )
    }

    @Test
    fun expandedRailAddsServiceDestinationsWithoutHeaderCommandsOrPromotion() {
        assertEquals(
            listOf(
                MainDestination.BackupRestore,
                MainDestination.CheckUpdate,
                MainDestination.Logcat,
                MainDestination.About,
            ),
            railService,
        )
        assertEquals(
            MainDestination.entries.filterNot { it == MainDestination.Promotion }.toSet(),
            (railPrimary + railService).filterNotNull().toSet(),
        )
    }
}
