package pro.depworks.frostmost.ui.main

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.extension.isComplexType
import pro.depworks.frostmost.handler.isManualGroup
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostModalGroup
import pro.depworks.frostmost.ui.compose.FrostModalItem
import pro.depworks.frostmost.ui.compose.FrostQrModal

/** Confirmations of the server list and the window of one server (share, edit, delete). */
internal class HomeDialogs(private val onAction: (MainAction) -> Unit) {
    var showDelAll by mutableStateOf(false)
    var showDelDuplicate by mutableStateOf(false)
    var showDelInvalid by mutableStateOf(false)
    var removeTarget by mutableStateOf<ServerDeleteTarget?>(null)
    /**
     * The server whose window is open, by GUID only: the row is resolved again from the current list
     * ([resolveServerTarget]), so a restored window never shows a profile that was edited or removed.
     */
    var serverGuid by mutableStateOf<String?>(null)

    fun remove(confirm: Boolean, guid: String, name: String) {
        if (confirm) removeTarget = ServerDeleteTarget(guid, name) else onAction(MainAction.RemoveServer(guid))
    }

    /** A command of the servers window showing [groupId]; a real-delay check measures that list. */
    fun onMenu(action: MainMoreMenuAction, groupId: String) = when (action) {
        MainMoreMenuAction.RestartService -> onAction(MainAction.RestartService)
        MainMoreMenuAction.DeleteAll -> showDelAll = true
        MainMoreMenuAction.DeleteDuplicate -> showDelDuplicate = true
        MainMoreMenuAction.DeleteInvalid -> showDelInvalid = true
        MainMoreMenuAction.ExportAll -> onAction(MainAction.ExportAll)
        MainMoreMenuAction.LocateSelected -> onAction(MainAction.LocateSelectedServer)
        MainMoreMenuAction.SortByTestResults -> onAction(MainAction.SortByTestResults)
        MainMoreMenuAction.TestAll -> onAction(MainAction.TestAllServers)
        MainMoreMenuAction.TestAllRealPing -> onAction(MainAction.TestGroupServers(groupId))
        MainMoreMenuAction.StopTesting -> onAction(MainAction.CancelTesting)
        MainMoreMenuAction.UpdateSubscriptions -> onAction(MainAction.UpdateSubscriptions)
    }

    @Composable
    fun Show(qrBitmap: Bitmap?) {
        MainDialogs(
            showDelAllConfirm = showDelAll,
            onDismissDelAll = { showDelAll = false },
            onConfirmDelAll = { showDelAll = false; onAction(MainAction.RemoveAllServers) },
            showDelDuplicateConfirm = showDelDuplicate,
            onDismissDelDuplicate = { showDelDuplicate = false },
            onConfirmDelDuplicate = { showDelDuplicate = false; onAction(MainAction.RemoveDuplicateServers) },
            showDelInvalidConfirm = showDelInvalid,
            onDismissDelInvalid = { showDelInvalid = false },
            onConfirmDelInvalid = { showDelInvalid = false; onAction(MainAction.RemoveInvalidServers) },
            showRemoveConfirm = removeTarget,
            onDismissRemove = { removeTarget = null },
            onConfirmRemove = { guid -> removeTarget = null; onAction(MainAction.RemoveServer(guid)) },
        )
        if (qrBitmap != null) {
            FrostQrModal(bitmap = qrBitmap, onDismiss = { onAction(MainAction.DismissQRCodeDialog) })
        }
    }

    /** Whether a window of this holder is open, so an unasked one must wait. */
    val isOpen: Boolean
        get() = showDelAll || showDelDuplicate || showDelInvalid || removeTarget != null || serverGuid != null

    /** The window of the server [serverGuid] names; nothing when that server is no longer in [rows]. */
    @Composable
    fun ServerWindow(rows: List<ServerRowUiModel>, confirmRemove: Boolean) {
        val row = resolveServerTarget(serverGuid, rows) ?: return
        val guid = row.guid
        val profile = row.profile
        FrostModal(title = profile.remarks, onDismiss = { serverGuid = null }) {
            serverModalGroups(profile.configType.isComplexType(), isManualGroup(profile.subscriptionId)).forEach { group ->
                FrostModalGroup(stringResource(group.titleRes)) {
                    group.items.forEach { action ->
                        FrostModalItem(
                            stringResource(action.labelRes),
                            danger = action.isDanger,
                            onClick = {
                                // Close first, then act: an edit or a share leaves the screen.
                                serverGuid = null
                                when (action) {
                                    ServerMenuAction.ShareQRCode -> onAction(MainAction.ShareQRCode(guid))
                                    ServerMenuAction.ShareClipboard -> onAction(MainAction.ShareClipboard(guid))
                                    ServerMenuAction.ShareFullContent -> onAction(MainAction.ShareFullContent(guid))
                                    ServerMenuAction.Edit -> onAction(MainAction.EditServer(guid, profile))
                                    ServerMenuAction.Delete -> remove(confirmRemove, guid, profile.remarks)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    companion object {
        /**
         * Keeps the open confirmations and the open server window across activity recreation. Only
         * domain ids and the shown name are saved, never a profile.
         */
        fun saver(onAction: (MainAction) -> Unit): Saver<HomeDialogs, Any> = listSaver(
            save = {
                listOf(
                    it.showDelAll,
                    it.showDelDuplicate,
                    it.showDelInvalid,
                    it.removeTarget?.guid,
                    it.removeTarget?.profileName,
                    it.serverGuid,
                )
            },
            restore = { saved ->
                HomeDialogs(onAction).apply {
                    showDelAll = saved[0] as Boolean
                    showDelDuplicate = saved[1] as Boolean
                    showDelInvalid = saved[2] as Boolean
                    val removeGuid = saved[3] as String?
                    val removeName = saved[4] as String?
                    removeTarget = if (removeGuid != null && removeName != null) {
                        ServerDeleteTarget(removeGuid, removeName)
                    } else {
                        null
                    }
                    serverGuid = saved[5] as String?
                }
            },
        )
    }
}

/** The dialogs outlive recompositions; they always call the latest [onAction]. */
@Composable
internal fun rememberHomeDialogs(onAction: (MainAction) -> Unit): HomeDialogs {
    val latest by rememberUpdatedState(onAction)
    return rememberSaveable(saver = HomeDialogs.saver { action -> latest(action) }) {
        HomeDialogs { action -> latest(action) }
    }
}

/** The row of the server whose window is open, found again by its GUID in the current list. */
internal fun resolveServerTarget(guid: String?, rows: List<ServerRowUiModel>): ServerRowUiModel? =
    guid?.let { id -> rows.firstOrNull { it.guid == id } }
