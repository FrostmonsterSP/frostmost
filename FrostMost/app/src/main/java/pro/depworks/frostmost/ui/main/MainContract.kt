package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.dto.ConnectionTestResult
import pro.depworks.frostmost.dto.GroupMapItem
import pro.depworks.frostmost.dto.LocateTarget
import pro.depworks.frostmost.enums.RoutingType

/** Locale-neutral state formatted only when it reaches the main UI. */
sealed interface MainStatus {
    data object Disconnected : MainStatus
    data object Connected : MainStatus
    data object Testing : MainStatus
    data class TestProgress(val progress: String) : MainStatus
    data class ConnectionTest(val result: ConnectionTestResult) : MainStatus
}

/**
 * Main UI state
 */
data class MainUiState(
    val groups: List<GroupMapItem> = emptyList(),
    val selectedGroupId: String = "",
    val selectedGuid: String? = null,
    val isRunning: Boolean = false,
    val isTesting: Boolean = false,
    val status: MainStatus = MainStatus.Disconnected,
    val locateTarget: LocateTarget? = null,
    val confirmRemove: Boolean = true,
    /** Rules and apps per group id; a group is missing until its settings are read. */
    val groupSettings: Map<String, HomeGroupSettings> = emptyMap(),
    /** The update of a list asked for in the open window of rules or apps; null when there was none. */
    val listUpdate: HomeListUpdate? = null,
    val shareQRCodeBitmap: android.graphics.Bitmap? = null,
    /** Group id of a switch made while connected that can still be undone; null when none. */
    val undoTargetId: String? = null,
    /** Why there is no connection; null while there is one or nobody asked for it. */
    val connectionIssue: ConnectionIssue? = null,
    /** The last failed update, shown only on the card of its group. */
    val updateIssue: UpdateFailed? = null,
    val updateProgress: UpdateProgress? = null,
    /** How long a change of subscription can be undone, so that the card can count it down. */
    val undoMillis: Long = HomeSwitchModel.SWITCH_UNDO_MS,
    /** True from the user's start request until the service reports success or failure. */
    val isConnecting: Boolean = false,
    /** The core restarts after a network change; [isRunning] stays true meanwhile. */
    val isRecovering: Boolean = false,
    val serverCheck: ServerCheck = ServerCheck.UNKNOWN,
    /** The window that says why Android is about to ask for the VPN permission. */
    val vpnExplanation: Boolean = false,
    /** Subscription URL per group id, from the same load as [groups]; empty for a manual group. */
    val subscriptionUrls: Map<String, String> = emptyMap(),
    /** Rules replacement waiting for the user's confirmation; null when none. */
    val pendingRules: PendingRules? = null,
    /** Text fetched from the clipboard, a QR code or a file, waiting in the Add sheet for the user to confirm; null when none. */
    val importDraft: String? = null,
    /** Why the import of [importDraft] failed, shown in the Add sheet with a retry; null when none. Cleared with the draft. */
    val importDraftFailure: pro.depworks.frostmost.dto.SubscriptionFailure? = null,
    /** Number of stored servers across all groups; null until the first group load, so first run is not flashed at start. */
    val serverCount: Int? = null,
    /** Deep-link confirmation, download progress and first-run failure of a subscription import. */
    val importState: HomeImportState = HomeImportState.Idle,
    /** New release of the app to offer in a window; null when there is none or the user answered. */
    val appUpdate: AppUpdateOffer? = null,
)

/** A replacement of the routing rules of [groupId] that needs the "existing rules will be deleted" confirmation. */
sealed interface PendingRules {
    val groupId: String

    data class Preset(override val groupId: String, val type: RoutingType) : PendingRules
    data class Import(override val groupId: String, val json: String) : PendingRules
    /** Rules downloaded from a `routing` deep link: added (not replacing) and enabled on confirm. */
    data class AddRouting(override val groupId: String, val json: String) : PendingRules
    /** Apps from a `split` deep link: they replace the list of the group and go around the VPN on confirm. */
    data class BypassApps(override val groupId: String, val packages: List<String>, val skipped: Int) : PendingRules
}

/**
 * All possible user interaction intents
 */
sealed interface MainAction {
    data object Initialize : MainAction
    data object RefreshGroups : MainAction
    data object ToggleService : MainAction
    data object TestCurrentServer : MainAction
    data object TestAllServers : MainAction
    /**
     * Measures the real delay of the servers of [groupId]. The servers window uses this form: the
     * group it shows is not always the one the ViewModel has selected (a card can be shown
     * while the stored selection still names another group), so the group has to travel with the
     * action instead of being read from the selection afterwards.
     */
    data class TestGroupServers(val groupId: String) : MainAction
    data object CancelTesting : MainAction
    data object RemoveAllServers : MainAction
    data object RemoveDuplicateServers : MainAction
    data object RemoveInvalidServers : MainAction
    data object SortByTestResults : MainAction
    /** Updates the shown subscription from the servers window, which covers its card: a message tells the result. */
    data object UpdateSubscriptions : MainAction
    data object UpdateAllSubscriptions : MainAction
    /** The update button of a card: it shows the progress and the result itself. */
    data class UpdateCard(val groupId: String) : MainAction
    data object ExportAll : MainAction

    data object ImportQRcode : MainAction
    data object ImportClipboard : MainAction
    data object ImportConfigLocal : MainAction
    data class ImportManually(val type: Int) : MainAction
    data object RestartService : MainAction
    data object LocateSelectedServer : MainAction

    data class SelectGroup(val groupId: String) : MainAction
    data class SelectServer(val guid: String) : MainAction
    data class RemoveServer(val guid: String) : MainAction
    data class EditServer(val guid: String, val profile: pro.depworks.frostmost.dto.entities.ProfileItem) : MainAction
    data class ShareQRCode(val guid: String) : MainAction
    data class ShareClipboard(val guid: String) : MainAction
    data class ShareFullContent(val guid: String) : MainAction
    data object DismissQRCodeDialog : MainAction
    data class OpenSubscriptionLink(val url: String) : MainAction

    /** Imports pasted, scanned or file text: a subscription, configurations, or routing rules (after confirmation). */
    data class ApplyImport(val text: String) : MainAction
    /** Shows [text] in the Add sheet with its recognized type instead of importing it at once. */
    data class PrefillImport(val text: String) : MainAction
    data object ClearImportDraft : MainAction
    data class ApplyRoutingPreset(val groupId: String, val type: RoutingType) : MainAction
    data object ConfirmRules : MainAction
    data object DismissRules : MainAction

    /** A link from the URL scheme or "share": asks first unless it is the first subscription. [url] may be blank (invalid link). */
    data class OpenLink(val url: String) : MainAction
    /** An http(s) URL from the `routing` deep link; downloads and adds its ruleset (see [OpenLink]). */
    data class OpenRoutingLink(val url: String) : MainAction
    /** An http(s) URL from the `split` deep link; downloads an app-bypass list and applies it at once. */
    data class OpenSplitLink(val url: String) : MainAction
    data object ConfirmLink : MainAction
    data object DismissLink : MainAction
    data object RetryImport : MainAction

    data object LocateHandled : MainAction

    /** [fromId] is the group the caller was showing, so a switch works even when the stored selection moves underneath it. */
    data class SwitchSubscription(val groupId: String, val fromId: String) : MainAction
    data object UndoSwitch : MainAction
    data object VpnPermissionDenied : MainAction
    /** Opens the window that explains the VPN permission; [RequestVpnPermission] shows Android's own question. */
    data object ExplainVpnPermission : MainAction
    data object DismissVpnExplanation : MainAction
    data object RequestVpnPermission : MainAction
    /** Updates the shown subscription and starts again when that worked. */
    data object UpdateAndRetry : MainAction
    /** Copies what support needs to know about [issue]; it names no server and no address. */
    data class CopyIssueReport(val issue: ConnectionIssue) : MainAction
    /** The app came to the foreground: a server that did not respond is asked again. */
    data object RecheckServer : MainAction
    /** The provider's message of [groupId] was closed or opened, so the page does not show it again. */
    data class ReadMessage(val groupId: String) : MainAction
    /** Which apps the servers of [groupId] work for; a VPN connected to one of them restarts to apply it. */
    data class ApplyAppsMode(val groupId: String, val mode: HomeAppsMode) : MainAction
    /** The window of the rules or the apps opened: its values are read again and a former result is forgotten. */
    data object OpenListWindow : MainAction
    /** Stores [url] as the address of the list, an empty one to erase it. The list itself stays as it is. */
    data class SaveListAddress(val groupId: String, val list: HomeList, val url: String) : MainAction
    /** Loads the list from its stored address, whether or not it is protected from automatic updates. */
    data class UpdateList(val groupId: String, val list: HomeList) : MainAction
    /** Whether automatic updates may replace the list. */
    data class ProtectList(val groupId: String, val list: HomeList, val isProtected: Boolean) : MainAction

    /** The app came to the foreground: reads the offer again, as the notification may have been answered. */
    data object RefreshAppUpdate : MainAction
    /** The app came to the foreground or left it. */
    data class Visible(val visible: Boolean) : MainAction
    data class DismissAppUpdate(val version: String) : MainAction
    /** Opens the update screen, which starts the download at once. */
    data object StartAppUpdate : MainAction
}
