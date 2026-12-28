package pro.depworks.frostmost.ui.main

import androidx.annotation.StringRes
import pro.depworks.frostmost.R

/**
 * What the home screen's modals contain, as data: the groups and their order come from the design
 * (docs/superpowers/specs/2026-12-22-frostmost-adaptive-ui-design.md §5.2), and every command is
 * visible in one list, never behind an unfolding row.
 */
internal data class HomeModalGroup<T>(@StringRes val titleRes: Int, val items: List<T>)

/** "Add": the three ways to bring a configuration in, then every protocol to set up by hand. */
internal fun addModalGroups(): List<HomeModalGroup<ImportMenuAction>> = listOf(
    HomeModalGroup(
        R.string.modal_group_import,
        listOf(ImportMenuAction.QRCode, ImportMenuAction.Clipboard, ImportMenuAction.LocalFile),
    ),
    HomeModalGroup(
        R.string.modal_group_manual,
        listOf(
            ImportMenuAction.Vless, ImportMenuAction.Vmess, ImportMenuAction.Trojan,
            ImportMenuAction.Shadowsocks, ImportMenuAction.Hysteria2, ImportMenuAction.WireGuard,
            ImportMenuAction.Socks, ImportMenuAction.Http, ImportMenuAction.PolicyGroup, ImportMenuAction.ProxyChain,
        ),
    ),
)

/**
 * The commands of "Menu". Importing lives in "Add" alone; [Add] closes this window and opens that one. What a button of
 * the page leads to is not repeated here: the subscriptions, the rules and the apps have their own.
 */
internal enum class HomeMenuItem(val destination: MainDestination?) {
    UpdateAll(null),
    Settings(MainDestination.Settings),
    Appearance(MainDestination.Appearance),
    BackupRestore(MainDestination.BackupRestore),
    CheckUpdate(MainDestination.CheckUpdate),
    Logcat(MainDestination.Logcat),
    About(MainDestination.About),
    Add(null),
}

internal fun menuModalGroups(): List<HomeModalGroup<HomeMenuItem>> = listOf(
    HomeModalGroup(R.string.modal_group_subscriptions, listOf(HomeMenuItem.UpdateAll, HomeMenuItem.Add)),
    HomeModalGroup(
        R.string.modal_group_service,
        listOf(
            HomeMenuItem.Settings, HomeMenuItem.Appearance, HomeMenuItem.BackupRestore, HomeMenuItem.CheckUpdate,
            HomeMenuItem.Logcat, HomeMenuItem.About,
        ),
    ),
)

/**
 * The commands under the list of the servers window; the clean-up group is the destructive one.
 * While a check runs, the check group offers only to stop it: the window is the one place it starts.
 */
internal fun serversModalGroups(isTesting: Boolean): List<HomeModalGroup<MainMoreMenuAction>> = listOf(
    HomeModalGroup(
        R.string.modal_group_check,
        if (isTesting) {
            listOf(MainMoreMenuAction.StopTesting)
        } else {
            listOf(MainMoreMenuAction.TestAll, MainMoreMenuAction.TestAllRealPing)
        },
    ),
    HomeModalGroup(R.string.modal_group_order, listOf(MainMoreMenuAction.SortByTestResults, MainMoreMenuAction.LocateSelected)),
    HomeModalGroup(R.string.modal_group_subscription, listOf(MainMoreMenuAction.UpdateSubscriptions, MainMoreMenuAction.ExportAll)),
    HomeModalGroup(
        R.string.modal_group_cleanup,
        listOf(MainMoreMenuAction.DeleteDuplicate, MainMoreMenuAction.DeleteInvalid, MainMoreMenuAction.DeleteAll),
    ),
    HomeModalGroup(R.string.modal_group_service_restart, listOf(MainMoreMenuAction.RestartService)),
)

/**
 * The same commands as one list for "⋯": the check has its own button, and a restart needs a running VPN. The list of a
 * subscription is its provider's, so only "Manual" ([isManual]) is sorted and cleaned up, and only the other is updated.
 */
internal fun serversCommands(isTesting: Boolean, isRunning: Boolean, isManual: Boolean): List<MainMoreMenuAction> =
    serversModalGroups(isTesting).flatMap { it.items }.filter {
        it != MainMoreMenuAction.TestAllRealPing && it != MainMoreMenuAction.StopTesting &&
            isServersActionEnabled(it, isRunning) &&
            (if (isManual) it != MainMoreMenuAction.UpdateSubscriptions else !it.changesList)
    }

/**
 * One server's window: sharing, then the profile itself, which only "Manual" ([isManual]) lets the user change. A
 * composite profile has no link to share.
 */
internal fun serverModalGroups(isComplexProfile: Boolean, isManual: Boolean): List<HomeModalGroup<ServerMenuAction>> {
    val actions = serverMenuActions(isComplexProfile = isComplexProfile, includeManagementActions = isManual)
    return listOf(
        HomeModalGroup(R.string.modal_group_share, actions.filter { it.isShareAction }),
        HomeModalGroup(R.string.modal_group_profile, actions.filterNot { it.isShareAction }),
    ).filter { it.items.isNotEmpty() }
}

private val MainMoreMenuAction.changesList: Boolean
    get() = isDanger || this == MainMoreMenuAction.SortByTestResults

internal val MainMoreMenuAction.isDanger: Boolean
    get() = this == MainMoreMenuAction.DeleteAll ||
        this == MainMoreMenuAction.DeleteDuplicate ||
        this == MainMoreMenuAction.DeleteInvalid

internal val ServerMenuAction.isDanger: Boolean
    get() = this == ServerMenuAction.Delete

/** Restarting needs a running service; a stopped one is started only by the power control. */
internal fun isServersActionEnabled(action: MainMoreMenuAction, isRunning: Boolean): Boolean =
    action != MainMoreMenuAction.RestartService || isRunning
