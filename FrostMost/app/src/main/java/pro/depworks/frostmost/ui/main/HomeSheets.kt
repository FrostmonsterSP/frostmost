package pro.depworks.frostmost.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.handler.ImportClassifier
import pro.depworks.frostmost.handler.ImportKind
import pro.depworks.frostmost.ui.compose.ConfirmDialog
import pro.depworks.frostmost.ui.compose.FrostPrimaryButton
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextField
import pro.depworks.frostmost.ui.compose.frostInnerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which bottom sheet the home screen shows; null means none. */
internal enum class HomeSheet { Add, More, Ways }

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

/** The three modal sheets and the rules-replacement confirmation of the home screen. */
// ModalBottomSheet and rememberModalBottomSheetState are @ExperimentalMaterial3Api; the spec wants every
// window to open from the bottom and there is no stable M3 modal bottom sheet. Nothing experimental
// leaves this function. Reevaluate (drop the opt-in) when the pinned compose BOM marks ModalBottomSheet stable.
@OptIn(ExperimentalMaterial3Api::class)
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
    if (sheet != null) {
        ModalBottomSheet(
            onDismissRequest = { onSheetChange(null) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            // A modal sheet is never on the accent: the accent belongs to the hero card, and their
            // fields and menus want the plain theme surface underneath.
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            // Close first, then act: the action may launch another activity.
            val act: (MainAction) -> Unit = { action ->
                onSheetChange(null)
                onAction(action)
            }
            when (sheet) {
                HomeSheet.Add -> AddSheetContent(draft = importDraft, failure = importDraftFailure, onAction = act)
                HomeSheet.Ways -> WaysSheetContent(
                    onAction = act,
                    onNavigate = { destination ->
                        onSheetChange(null)
                        onNavigate(destination)
                    },
                )
                HomeSheet.More -> MoreSheetContent(
                    onAction = act,
                    onNavigate = { destination ->
                        onSheetChange(null)
                        onNavigate(destination)
                    },
                )
            }
        }
    }
    if (pendingRules != null) {
        ConfirmDialog(
            message = stringResource(
                if (pendingRules is PendingRules.AddRouting) R.string.routing_settings_import_rulesets_add_tip
                else R.string.routing_settings_import_rulesets_tip
            ),
            onConfirm = { onAction(MainAction.ConfirmRules) },
            onDismiss = { onAction(MainAction.DismissRules) },
        )
    }
}

@Composable
private fun SheetTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        modifier = Modifier
            .padding(start = FrostSpacing.xl, end = FrostSpacing.xl, top = FrostSpacing.s)
            .semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

/**
 * One activation target: the whole row is a single semantic node named by its label. The block is a
 * [FrostSurface], so its background and its text colour always come in one pair. [expanded] marks a
 * row that unfolds more rows under itself: it gets a chevron and says whether it is open.
 */
@Composable
private fun SheetRow(
    label: String,
    iconRes: Int? = null,
    expanded: Boolean? = null,
    onClick: () -> Unit,
) {
    val expansion = expanded?.let {
        stringResource(if (it) R.string.home_section_expanded else R.string.home_section_collapsed)
    }
    FrostSurface(
        colors = frostInnerColors(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FrostSpacing.l, vertical = FrostSpacing.xxs)
            .semantics { if (expansion != null) stateDescription = expansion },
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = label,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.l, vertical = FrostSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.l),
        ) {
            if (iconRes != null) {
                Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(22.dp))
            }
            Text(
                label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (expanded != null) {
                Icon(
                    painterResource(R.drawable.ic_expand_more_24dp),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp).rotate(if (expanded) 180f else 0f),
                )
            }
        }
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
private fun AddSheetContent(draft: String?, failure: SubscriptionFailure?, onAction: (MainAction) -> Unit) {
    var text by rememberSaveable(draft) { mutableStateOf(draft.orEmpty()) }
    var showOther by rememberSaveable { mutableStateOf(false) }
    val kind = rememberImportKind(text)
    // The failure belongs to the address that failed; editing the field hides it.
    val shownFailure = failure?.takeIf { text.trim() == draft?.trim() }
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = FrostSpacing.l),
        verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
    ) {
        SheetTitle(R.string.home_add)
        Column(
            Modifier.padding(horizontal = FrostSpacing.l),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            FrostTextField(
                value = text,
                onValueChange = { text = it },
                label = stringResource(R.string.home_add_input_label),
                isError = kind == ImportKind.Invalid || shownFailure != null,
                maxLines = 4,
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
            } else kind?.let {
                val invalid = it == ImportKind.Invalid
                Text(
                    stringResource(importKindLabel(it)),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                FrostPrimaryButton(
                    label = stringResource(if (shownFailure != null) R.string.home_import_retry else R.string.home_add),
                    onClick = { onAction(MainAction.ApplyImport(text)) },
                    enabled = kind != null && kind != ImportKind.Invalid,
                )
            }
        }
        ImportMenuAction.entries.filter { !it.isManual }.forEach { item ->
            SheetRow(stringResource(item.labelRes)) { onAction(item.action) }
        }
        SheetRow(stringResource(R.string.home_add_other), expanded = showOther) { showOther = !showOther }
        if (showOther) {
            ImportMenuAction.entries.filter { it.isManual }.forEach { item ->
                SheetRow(stringResource(item.labelRes)) { onAction(item.action) }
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

@Composable
private fun MoreSheetContent(
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    var showOther by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = FrostSpacing.l),
        verticalArrangement = Arrangement.spacedBy(FrostSpacing.xxs),
    ) {
        SheetTitle(R.string.home_menu)
        SheetRow(stringResource(R.string.home_update_all), R.drawable.ic_refresh_24dp) {
            onAction(MainAction.UpdateGroupSubscription(ALL_SUBSCRIPTIONS_ID))
        }
        HOME_MORE_ITEMS.forEach { destination ->
            SheetRow(stringResource(destination.labelRes), destination.iconRes) { onNavigate(destination) }
        }
        // Other import paths remain available from the system menu.
        SheetRow(stringResource(R.string.home_add_other), R.drawable.ic_add_24dp, expanded = showOther) { showOther = !showOther }
        if (showOther) {
            ImportMenuAction.entries.forEach { item ->
                SheetRow(stringResource(item.labelRes)) { onAction(item.action) }
            }
        }
    }
}

/** First-run "Other ways": QR code, file, backup and manual setup, so nobody with a QR code or an old copy is stuck. */
@Composable
private fun WaysSheetContent(
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    var showManual by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = FrostSpacing.l),
        verticalArrangement = Arrangement.spacedBy(FrostSpacing.xxs),
    ) {
        SheetTitle(R.string.home_add_other)
        ImportMenuAction.entries.filter { !it.isManual && it != ImportMenuAction.Clipboard }.forEach { item ->
            SheetRow(stringResource(item.labelRes)) { onAction(item.action) }
        }
        SheetRow(stringResource(MainDestination.BackupRestore.labelRes), MainDestination.BackupRestore.iconRes) {
            onNavigate(MainDestination.BackupRestore)
        }
        SheetRow(stringResource(R.string.home_first_manual), expanded = showManual) { showManual = !showManual }
        if (showManual) {
            ImportMenuAction.entries.filter { it.isManual }.forEach { item ->
                SheetRow(stringResource(item.labelRes)) { onAction(item.action) }
            }
        }
    }
}
