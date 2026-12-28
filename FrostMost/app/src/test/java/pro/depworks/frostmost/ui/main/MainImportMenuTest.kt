package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MainImportMenuTest {

    @Test
    fun regularShareMenuContainsOnlyShareActions() {
        val expected = listOf(
            ServerMenuAction.ShareQRCode,
            ServerMenuAction.ShareClipboard,
            ServerMenuAction.ShareFullContent,
        )
        assertEquals(expected, serverMenuActions(isComplexProfile = false, includeManagementActions = false))
    }

    @Test
    fun regularMoreMenuContainsEveryActionInDisplayOrder() {
        assertEquals(
            ServerMenuAction.entries,
            serverMenuActions(isComplexProfile = false, includeManagementActions = true),
        )
    }

    @Test
    fun complexShareMenuContainsOnlyFullContent() {
        assertEquals(
            listOf(ServerMenuAction.ShareFullContent),
            serverMenuActions(isComplexProfile = true, includeManagementActions = false),
        )
    }

    @Test
    fun complexMoreMenuRetainsManagementActions() {
        val expected = listOf(
            ServerMenuAction.ShareFullContent,
            ServerMenuAction.Edit,
            ServerMenuAction.Delete,
        )
        assertEquals(expected, serverMenuActions(isComplexProfile = true, includeManagementActions = true))
    }

    @Test
    fun addModalHasImportThenManualInSpecOrder() {
        val groups = addModalGroups()
        assertEquals(listOf(R.string.modal_group_import, R.string.modal_group_manual), groups.map { it.titleRes })
        assertEquals(listOf(ImportMenuAction.QRCode, ImportMenuAction.Clipboard, ImportMenuAction.LocalFile), groups[0].items)
        assertEquals(
            listOf(
                ImportMenuAction.Vless, ImportMenuAction.Vmess, ImportMenuAction.Trojan,
                ImportMenuAction.Shadowsocks, ImportMenuAction.Hysteria2, ImportMenuAction.WireGuard,
                ImportMenuAction.Socks, ImportMenuAction.Http, ImportMenuAction.PolicyGroup, ImportMenuAction.ProxyChain,
            ),
            groups[1].items,
        )
    }

    @Test
    fun menuModalOffersEveryCommandOnce() {
        val items = menuModalGroups().flatMap { it.items }
        assertEquals(HomeMenuItem.entries.toSet(), items.toSet())
        assertEquals(items.size, items.toSet().size)
    }

    @Test
    fun menuModalGroupsInSpecOrder() = assertEquals(
        listOf(R.string.modal_group_subscriptions, R.string.modal_group_service),
        menuModalGroups().map { it.titleRes },
    )

    @Test
    fun serversModalCoversEveryListActionOnceWhenIdle() = assertEquals(
        (MainMoreMenuAction.entries - MainMoreMenuAction.StopTesting).sorted(),
        serversModalGroups(isTesting = false).flatMap { it.items }.sorted(),
    )

    @Test
    fun serversModalOffersOnlyStopInCheckGroupWhileTesting() {
        val groups = serversModalGroups(isTesting = true)
        assertEquals(
            listOf(MainMoreMenuAction.StopTesting),
            groups.single { it.titleRes == R.string.modal_group_check }.items,
        )
        assertEquals(
            serversModalGroups(isTesting = false).filter { it.titleRes != R.string.modal_group_check },
            groups.filter { it.titleRes != R.string.modal_group_check },
        )
    }

    @Test
    fun onlyRestartNeedsARunningService() {
        assertTrue(MainMoreMenuAction.entries.all { isServersActionEnabled(it, isRunning = true) })
        assertEquals(
            listOf(MainMoreMenuAction.RestartService),
            MainMoreMenuAction.entries.filterNot { isServersActionEnabled(it, isRunning = false) },
        )
    }

    @Test
    fun serversModalCleanupIsTheOnlyDangerGroup() {
        for (testing in listOf(false, true)) {
            assertEquals(
                listOf(R.string.modal_group_cleanup),
                serversModalGroups(testing).filter { group -> group.items.any { it.isDanger } }.map { it.titleRes },
            )
        }
    }

    @Test
    fun serversWindowChecksAndStopsTheGroupItShows() {
        val sent = mutableListOf<MainAction>()
        val dialogs = HomeDialogs { sent += it }
        dialogs.onMenu(MainMoreMenuAction.TestAllRealPing, "shown-group")
        dialogs.onMenu(MainMoreMenuAction.TestAll, "shown-group")
        dialogs.onMenu(MainMoreMenuAction.StopTesting, "shown-group")
        assertEquals(
            listOf(MainAction.TestGroupServers("shown-group"), MainAction.TestAllServers, MainAction.CancelTesting),
            sent,
        )
    }

    @Test
    fun serverModalHidesLinkSharesForComplexProfiles() = assertEquals(
        listOf(ServerMenuAction.ShareFullContent, ServerMenuAction.Edit, ServerMenuAction.Delete),
        serverModalGroups(isComplexProfile = true, isManual = true).flatMap { it.items },
    )

    @Test
    fun serverModalGroupsShareThenProfile() = assertEquals(
        listOf(R.string.modal_group_share, R.string.modal_group_profile),
        serverModalGroups(isComplexProfile = false, isManual = true).map { it.titleRes },
    )

    @Test
    fun aServerOfASubscriptionIsOnlyShared() {
        assertEquals(
            listOf(ServerMenuAction.ShareQRCode, ServerMenuAction.ShareClipboard, ServerMenuAction.ShareFullContent),
            serverModalGroups(isComplexProfile = false, isManual = false).flatMap { it.items },
        )
        assertEquals(
            listOf(R.string.modal_group_share),
            serverModalGroups(isComplexProfile = true, isManual = false).map { it.titleRes },
        )
    }

    @Test
    fun serverModalDeleteIsDangerous() {
        assertTrue(ServerMenuAction.Delete.isDanger)
        assertEquals(listOf(ServerMenuAction.Delete), ServerMenuAction.entries.filter { it.isDanger })
    }
}
