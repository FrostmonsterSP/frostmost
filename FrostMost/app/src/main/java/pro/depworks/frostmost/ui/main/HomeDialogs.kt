package pro.depworks.frostmost.ui.main

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.extension.isComplexType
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
    /** The server whose window is open, by GUID; its profile names the window and decides what can be shared. */
    var serverTarget by mutableStateOf<Pair<String, ProfileItem>?>(null)

    fun remove(confirm: Boolean, guid: String, name: String) {
        if (confirm) removeTarget = ServerDeleteTarget(guid, name) else onAction(MainAction.RemoveServer(guid))
    }

    fun onMenu(action: MainMoreMenuAction) = when (action) {
        MainMoreMenuAction.RestartService -> onAction(MainAction.RestartService)
        MainMoreMenuAction.DeleteAll -> showDelAll = true
        MainMoreMenuAction.DeleteDuplicate -> showDelDuplicate = true
        MainMoreMenuAction.DeleteInvalid -> showDelInvalid = true
        MainMoreMenuAction.ExportAll -> onAction(MainAction.ExportAll)
        MainMoreMenuAction.LocateSelected -> onAction(MainAction.LocateSelectedServer)
        MainMoreMenuAction.SortByTestResults -> onAction(MainAction.SortByTestResults)
        MainMoreMenuAction.TestAll -> onAction(MainAction.TestAllServers)
        MainMoreMenuAction.TestAllRealPing -> onAction(MainAction.TestRealAllServers)
        MainMoreMenuAction.UpdateSubscriptions -> onAction(MainAction.UpdateSubscriptions)
    }

    @Composable
    fun Show(confirmRemove: Boolean, qrBitmap: Bitmap?) {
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
        serverTarget?.let { (guid, profile) ->
            FrostModal(title = profile.remarks, onDismiss = { serverTarget = null }) {
                serverModalGroups(profile.configType.isComplexType()).forEach { group ->
                    FrostModalGroup(stringResource(group.titleRes)) {
                        group.items.forEach { action ->
                            FrostModalItem(
                                stringResource(action.labelRes),
                                danger = action.isDanger,
                                onClick = {
                                    // Close first, then act: an edit or a share leaves the screen.
                                    serverTarget = null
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
        if (qrBitmap != null) {
            FrostQrModal(bitmap = qrBitmap, onDismiss = { onAction(MainAction.DismissQRCodeDialog) })
        }
    }
}

/** The dialogs outlive recompositions; they always call the latest [onAction]. */
@Composable
internal fun rememberHomeDialogs(onAction: (MainAction) -> Unit): HomeDialogs {
    val latest by rememberUpdatedState(onAction)
    return remember { HomeDialogs { action -> latest(action) } }
}
