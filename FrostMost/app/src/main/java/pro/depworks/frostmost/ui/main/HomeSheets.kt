package pro.depworks.frostmost.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.handler.ImportClassifier
import pro.depworks.frostmost.handler.ImportKind
import pro.depworks.frostmost.ui.compose.FrostConfirmModal
import pro.depworks.frostmost.ui.compose.FrostFieldAction
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostModalGroup
import pro.depworks.frostmost.ui.compose.FrostModalItem
import pro.depworks.frostmost.ui.compose.FrostModalScope
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Which modal the home screen shows; null means none. [AddWithoutInput] is "Other ways" of the first
 * run: its form already shows the input field, so the window offers only the other paths.
 */
internal enum class HomeSheet(val keepsInput: Boolean) {
    /** Holds the link or configuration being typed: a tap on the scrim must not throw it away. */
    Add(keepsInput = true),
    AddWithoutInput(keepsInput = false),
    More(keepsInput = false),
}

/** Group id the repository uses for "update all subscriptions". */
private const val ALL_SUBSCRIPTIONS_ID = ""

/** The five presets in the order the sheet lists them. */
internal val RULE_PRESETS = listOf(
    RoutingType.GLOBAL,
    RoutingType.WHITE_RUSSIA,
    RoutingType.WHITE_IRAN,
    RoutingType.WHITE,
    RoutingType.BLACK,
)

/** The modals of the home screen and the rules-replacement confirmation. */
@Composable
internal fun HomeSheetHost(
    sheet: HomeSheet?,
    onSheetChange: (HomeSheet?) -> Unit,
    pendingRules: PendingRules?,
    importDraft: String?,
    importDraftFailure: SubscriptionFailure?,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    // Close first, then act: the action may launch another activity.
    val act: (MainAction) -> Unit = { action ->
        onSheetChange(null)
        onAction(action)
    }
    val navigate: (MainDestination) -> Unit = { destination ->
        onSheetChange(null)
        onNavigate(destination)
    }
    val close = { onSheetChange(null) }
    when (sheet) {
        HomeSheet.Add -> {
            // The modal moves its content between pinned and scrolling layouts as the IME
            // and orientation change. Keep the edit in the host until this sheet closes.
            var text by rememberSaveable(importDraft) { mutableStateOf(importDraft.orEmpty()) }
            FrostModal(title = stringResource(R.string.home_add), onDismiss = close, keepsInput = sheet.keepsInput) {
                AddSheetContent(
                    text = text,
                    onTextChange = { text = it },
                    draft = importDraft,
                    failure = importDraftFailure,
                    onAction = act,
                )
            }
        }
        HomeSheet.AddWithoutInput -> FrostModal(title = stringResource(R.string.home_add_other), onDismiss = close) {
            AddWaysContent(onAction = act, onNavigate = navigate)
        }
        HomeSheet.More -> FrostModal(title = stringResource(R.string.home_menu), onDismiss = close, branded = true) {
            MoreSheetContent(onAction = act, onNavigate = navigate, onAdd = { onSheetChange(HomeSheet.Add) })
        }
        null -> Unit
    }
    if (pendingRules != null) {
        FrostConfirmModal(
            message = stringResource(
                if (pendingRules is PendingRules.AddRouting) R.string.routing_settings_import_rulesets_add_tip
                else R.string.routing_settings_import_rulesets_tip
            ),
            onConfirm = { onAction(MainAction.ConfirmRules) },
            onDismiss = { onAction(MainAction.DismissRules) },
        )
    }
}

/** Recognized type of [text], classified off the main thread; null while classifying or when blank. */
@Composable
internal fun rememberImportKind(text: String): ImportKind? {
    val kind by produceState<ImportKind?>(initialValue = null, text) {
        value = if (text.isBlank()) null else withContext(Dispatchers.Default) { ImportClassifier.classify(text) }
    }
    return kind
}

@Composable
private fun FrostModalScope.AddSheetContent(
    text: String,
    onTextChange: (String) -> Unit,
    draft: String?,
    failure: SubscriptionFailure?,
    onAction: (MainAction) -> Unit,
) {
    val kind = rememberImportKind(text)
    // The failure belongs to the address that failed; editing the field hides it.
    val shownFailure = failure?.takeIf { text.trim() == draft?.trim() }
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
        FrostTextField(
            value = text,
            onValueChange = onTextChange,
            label = stringResource(R.string.home_add_input_label),
            isError = kind == ImportKind.Invalid || shownFailure != null,
            maxLines = 2,
            action = FrostFieldAction(
                label = stringResource(if (shownFailure != null) R.string.home_import_retry else R.string.home_add),
                iconRes = if (shownFailure != null) R.drawable.ic_refresh_24dp else R.drawable.ic_add_24dp,
                enabled = kind != null && kind != ImportKind.Invalid,
                isPrimary = true,
                iconOnly = !LocalHomeAddLabelled.current,
                onClick = { onAction(MainAction.ApplyImport(text)) },
            ),
        )
        if (shownFailure != null) {
            Text(
                stringResource(
                    if (shownFailure == SubscriptionFailure.DOWNLOAD) R.string.home_import_download_failed
                    else R.string.home_import_no_servers
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            val invalid = kind == ImportKind.Invalid
            Text(
                stringResource(kind?.let(::importKindLabel) ?: R.string.home_add_input_hint),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    ImportGroups(onAction)
}

/** Every import path and every protocol to set up by hand, in the groups of the design. */
@Composable
private fun FrostModalScope.ImportGroups(onAction: (MainAction) -> Unit) {
    addModalGroups().forEach { group ->
        FrostModalGroup(stringResource(group.titleRes)) {
            group.items.forEach { item ->
                FrostModalItem(stringResource(item.labelRes), onClick = { onAction(item.action) })
            }
        }
    }
}

@StringRes
private fun importKindLabel(kind: ImportKind): Int = when (kind) {
    is ImportKind.Subscription -> R.string.home_add_kind_subscription
    ImportKind.Config -> R.string.home_add_kind_config
    ImportKind.Routing -> R.string.home_add_kind_routing
    ImportKind.Invalid -> R.string.home_add_kind_invalid
}

/**
 * First-run "Other ways": the import paths and manual setup without the input field, which the
 * first-run form already shows, plus restoring a backup, so nobody with an old copy is stuck.
 */
@Composable
private fun FrostModalScope.AddWaysContent(
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    ImportGroups(onAction)
    FrostModalGroup(stringResource(R.string.modal_group_service)) {
        FrostModalItem(
            stringResource(MainDestination.BackupRestore.labelRes),
            onClick = { onNavigate(MainDestination.BackupRestore) },
            iconRes = MainDestination.BackupRestore.iconRes,
        )
    }
}

/** "Menu": subscriptions, connection and service screens; importing lives in "Add". */
@Composable
private fun FrostModalScope.MoreSheetContent(
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
    onAdd: () -> Unit,
) {
    menuModalGroups().forEach { group ->
        FrostModalGroup(stringResource(group.titleRes)) {
            group.items.forEach { item ->
                val destination = item.destination
                when {
                    destination != null -> FrostModalItem(
                        stringResource(destination.labelRes),
                        onClick = { onNavigate(destination) },
                        iconRes = destination.iconRes,
                    )
                    item == HomeMenuItem.UpdateAll -> FrostModalItem(
                        stringResource(R.string.home_update_all),
                        onClick = { onAction(MainAction.UpdateGroupSubscription(ALL_SUBSCRIPTIONS_ID)) },
                        iconRes = R.drawable.ic_refresh_24dp,
                    )
                    else -> FrostModalItem(stringResource(R.string.home_menu_add), onClick = onAdd, iconRes = R.drawable.ic_add_24dp)
                }
            }
        }
    }
}
