package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostChip
import pro.depworks.frostmost.ui.compose.FrostListItem
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.compose.StatusColors
import pro.depworks.frostmost.ui.compose.frostCardColors
import pro.depworks.frostmost.ui.compose.frostRaisedColors

/**
 * One server: the name, one calm line of technical detail, and an overflow menu for the rare
 * actions, so a row carries a single focusable node and one activation ("select this server").
 * Deletion stays behind an explicit menu entry and a confirmation, never a row tap.
 */
@Composable
internal fun ServerRow(
    row: ServerRowUiModel,
    isSelected: Boolean,
    dialogs: HomeDialogs,
    onAction: (MainAction) -> Unit,
    onOpenMenu: () -> Unit = {},
) {
    val selectedLabel = stringResource(R.string.acc_selected_server)
    val selectLabel = stringResource(R.string.home_server_select)
    val tone = serverLatencyTone(row.testDelayMillis)
    // The menu stands beside the row and not inside it: a remote cannot move from a control to its own child.
    Row(
        Modifier
            .fillMaxWidth()
            .clip(FrostRadius.segment)
            .background((if (isSelected) frostRaisedColors() else frostCardColors()).container),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FrostListItem(
            title = row.remarks,
            // Protocol and transport only: the address and port are rarely what a name is chosen by, and
            // one calm line reads better than a technical dump.
            note = row.typeDescription,
            selected = isSelected,
            singleLine = true,
            onClick = { onAction(MainAction.SelectServer(row.guid)) },
            modifier = Modifier.weight(1f).semantics {
                onClick(label = selectLabel, action = null)
                if (isSelected) stateDescription = selectedLabel
            },
            // The delay is a chip that brings its own background: a saturated status tone as
            // bare text is unreadable on some surfaces, while a chip carries its own pair.
            trailing = if (tone == ServerLatencyTone.Unknown) null else {
                {
                    val chip = latencyChip(tone)
                    FrostChip(
                        label = latencyLabel(row.testDelayMillis),
                        container = chip.chip,
                        content = chip.onChip,
                    )
                }
            },
        )
        ServerRowMenu(
            row = row,
            dialogs = dialogs,
            onOpenMenu = onOpenMenu,
        )
    }
}

/** The rare, destructive-ish actions of a server: share, edit and delete, never a row tap. */
@Composable
private fun ServerRowMenu(
    row: ServerRowUiModel,
    dialogs: HomeDialogs,
    onOpenMenu: () -> Unit = {},
) {
    // The window lives in [HomeDialogs], not here: a lazy row can leave the composition while it is open.
    IconButton(onClick = {
        onOpenMenu()
        dialogs.serverGuid = row.guid
    }) {
        Icon(
            painterResource(R.drawable.ic_more_vert_24dp),
            contentDescription = stringResource(R.string.home_server_actions_named, row.remarks),
        )
    }
}

/** The measured delay as a short, localized label. */
@Composable
private fun latencyLabel(delayMillis: Long): String =
    stringResource(R.string.server_test_delay_value, delayMillis)

/**
 * The delay's own traffic light. Every tone is an opaque chip with its own foreground, contrast
 * checked against the surface the row sits on, so a value never fades into the page.
 */
@Composable
private fun latencyChip(tone: ServerLatencyTone): StatusColors {
    val status = LocalStatusColors.current
    return when (tone) {
        ServerLatencyTone.Fast -> status.success
        ServerLatencyTone.Medium -> status.warning
        ServerLatencyTone.Slow -> status.danger
        ServerLatencyTone.Unknown -> status.info
    }
}
