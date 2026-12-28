package pro.depworks.frostmost.ui.main

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.handler.ImportKind
import pro.depworks.frostmost.ui.compose.FrostConfirmModal
import pro.depworks.frostmost.ui.compose.FrostFieldAction
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.FrostTextField
import pro.depworks.frostmost.util.Utils

/**
 * First run: no subscription and no server. Only a title, the import field with its button, the hint and a
 * quiet "Other ways" link. The button pastes while there is nothing to add, then adds or retries. The keyboard never
 * opens by itself (the field is not focused).
 * [failed] is the last failed import; its address is put back into the field with the error and a retry.
 */
@Composable
internal fun HomeFirstRun(
    failed: HomeImportState.Failed?,
    onAction: (MainAction) -> Unit,
    onOtherWays: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(failed?.url) { if (failed != null) text = failed.url }
    val kind = rememberImportKind(text)
    val failure = failed?.takeIf { it.url == text.trim() }?.reason
    val canAdd = kind != null && kind != ImportKind.Invalid
    val context = LocalContext.current
    val iconOnly = !LocalHomeAddLabelled.current
    val add = { if (canAdd) onAction(MainAction.ApplyImport(text)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minHeight = maxHeight
        // Scrollable form with the IME inset applied once, after the system bars are consumed.
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .padding(horizontal = FrostSpacing.screenH, vertical = FrostSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(FrostSpacing.s, Alignment.CenterVertically),
            ) {
                Text(
                    stringResource(R.string.home_first_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Spacer(Modifier.height(FrostSpacing.s))
                FrostTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = stringResource(R.string.home_first_field),
                    trailingIcon = if (text.isEmpty()) null else {
                        {
                            IconButton(onClick = { text = "" }) {
                                Icon(painterResource(R.drawable.ic_close_24dp), stringResource(R.string.acc_clear_field))
                            }
                        }
                    },
                    // One node in every state, so the remote stays on it and adds what it has just pasted.
                    action = when {
                        text.isBlank() || kind == ImportKind.Invalid -> FrostFieldAction(
                            stringResource(R.string.home_first_paste), R.drawable.ic_paste_24dp, isPrimary = true, iconOnly = iconOnly,
                        ) { text = clipboardText(context) }
                        failure != null -> FrostFieldAction(
                            stringResource(R.string.home_import_retry), R.drawable.ic_refresh_24dp, isPrimary = true, iconOnly = iconOnly,
                        ) { onAction(MainAction.RetryImport) }
                        else -> FrostFieldAction(
                            stringResource(R.string.home_add), R.drawable.ic_add_24dp, isPrimary = true, iconOnly = iconOnly, onClick = add,
                        )
                    },
                    isError = kind == ImportKind.Invalid || failure != null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                )
                val error = when {
                    kind == ImportKind.Invalid -> R.string.home_import_invalid
                    failure == SubscriptionFailure.DOWNLOAD -> R.string.home_import_download_failed
                    failure == SubscriptionFailure.NO_SERVERS -> R.string.home_import_no_servers
                    else -> null
                }
                if (error != null) {
                    Text(
                        stringResource(error),
                        modifier = Modifier
                            .padding(top = FrostSpacing.xs)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        stringResource(R.string.home_first_hint),
                        modifier = Modifier.padding(top = FrostSpacing.xs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.home_add_rules_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FrostTextButton(
                    label = stringResource(R.string.home_add_other),
                    onClick = onOtherWays,
                    modifier = Modifier.padding(top = FrostSpacing.s),
                )
            }
        }
    }
}

/** Clipboard text for the Paste button; blank when empty or unreadable (Utils.getClipboard logs failures). */
private fun clipboardText(context: Context): String =
    Utils.getClipboard(context).takeIf { it != "null" }.orEmpty().trim()

/** Progress while a subscription downloads, instead of an empty home screen. */
@Composable
internal fun HomeDownloading() {
    val label = stringResource(R.string.home_import_downloading)
    Column(
        Modifier
            .fillMaxSize()
            .padding(FrostSpacing.xl)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FrostSpacing.l, Alignment.CenterVertically),
    ) {
        CircularProgressIndicator()
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** "Add the subscription «title»?" for a link that arrived while subscriptions exist. */
@Composable
internal fun HomeLinkConfirm(state: HomeImportState.Confirm, onAction: (MainAction) -> Unit) {
    FrostConfirmModal(
        message = "${stringResource(R.string.home_link_confirm, state.title)}\n\n${stringResource(R.string.home_add_rules_note)}",
        confirmLabel = stringResource(R.string.home_add),
        onConfirm = { onAction(MainAction.ConfirmLink) },
        onDismiss = { onAction(MainAction.DismissLink) },
    )
}
