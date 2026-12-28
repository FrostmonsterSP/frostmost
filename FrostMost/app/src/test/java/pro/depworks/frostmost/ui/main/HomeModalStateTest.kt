package pro.depworks.frostmost.ui.main

import androidx.compose.runtime.saveable.SaverScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType

/** The home modals' state that must survive a tap on the scrim or a recreated activity. */
class HomeModalStateTest {

    @Test
    fun onlyAddKeepsTypedInput() {
        assertTrue(HomeSheet.Add.keepsInput)
        assertEquals(listOf(HomeSheet.Add), HomeSheet.entries.filter { it.keepsInput })
    }

    private fun row(guid: String) = ServerRowUiModel(
        guid = guid,
        profile = ProfileItem.create(EConfigType.VLESS),
        remarks = guid,
        statistics = "",
        typeDescription = "",
        testDelayMillis = 0L,
        subscriptionBadge = "",
    )

    @Test
    fun serverWindowFindsItsServerByGuid() =
        assertEquals("b", resolveServerTarget("b", listOf(row("a"), row("b")))?.guid)

    @Test
    fun serverWindowHasNothingWhenTheServerIsGone() =
        assertNull(resolveServerTarget("gone", listOf(row("a"))))

    @Test
    fun serverWindowHasNothingWithoutAGuid() = assertNull(resolveServerTarget(null, listOf(row("a"))))

    @Test
    fun dialogStateSurvivesSaveAndRestore() {
        val saver = HomeDialogs.saver {}
        val dialogs = HomeDialogs {}.apply {
            showDelDuplicate = true
            removeTarget = ServerDeleteTarget("g1", "NL-1")
            serverGuid = "g2"
        }
        val saved = with(saver) { SaverScope { true }.save(dialogs) }!!
        val restored = saver.restore(saved)!!
        assertFalse(restored.showDelAll)
        assertTrue(restored.showDelDuplicate)
        assertFalse(restored.showDelInvalid)
        assertEquals(ServerDeleteTarget("g1", "NL-1"), restored.removeTarget)
        assertEquals("g2", restored.serverGuid)
    }

    @Test
    fun emptyDialogStateRestoresEmpty() {
        val saver = HomeDialogs.saver {}
        val restored = saver.restore(with(saver) { SaverScope { true }.save(HomeDialogs {}) }!!)!!
        assertNull(restored.removeTarget)
        assertNull(restored.serverGuid)
    }

    @Test fun serversMenuLeavesOutTheCheckWhichHasItsOwnButton() {
        listOf(true, false).forEach { testing ->
            val commands = serversCommands(isTesting = testing, isRunning = true, isManual = true)
            assertFalse(MainMoreMenuAction.TestAllRealPing in commands)
            assertFalse(MainMoreMenuAction.StopTesting in commands)
        }
    }

    @Test fun serversMenuOffersARestartOnlyToARunningVpn() {
        assertTrue(MainMoreMenuAction.RestartService in serversCommands(isTesting = false, isRunning = true, isManual = true))
        assertFalse(MainMoreMenuAction.RestartService in serversCommands(isTesting = false, isRunning = false, isManual = true))
    }

    /** Any change of a subscription's list would be undone by its next update. */
    @Test fun theListOfASubscriptionIsOnlyCheckedUpdatedAndShared() = assertEquals(
        listOf(
            MainMoreMenuAction.TestAll, MainMoreMenuAction.LocateSelected,
            MainMoreMenuAction.UpdateSubscriptions, MainMoreMenuAction.ExportAll, MainMoreMenuAction.RestartService,
        ),
        serversCommands(isTesting = false, isRunning = true, isManual = false),
    )

    @Test fun manualIsSortedAndCleanedUpButNeverUpdated() {
        val commands = serversCommands(isTesting = false, isRunning = true, isManual = true)
        assertFalse(MainMoreMenuAction.UpdateSubscriptions in commands)
        assertTrue(
            commands.containsAll(
                listOf(
                    MainMoreMenuAction.SortByTestResults, MainMoreMenuAction.DeleteAll,
                    MainMoreMenuAction.DeleteDuplicate, MainMoreMenuAction.DeleteInvalid,
                ),
            ),
        )
    }
}
