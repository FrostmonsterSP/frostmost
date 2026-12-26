package pro.depworks.frostmost.ui.main

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostModalGroup
import pro.depworks.frostmost.ui.compose.FrostModalItem
import java.time.Instant

/** The first thing the window of a reason offers. */
internal enum class IssueRemedy { CHOOSE_SERVER, UPDATE_AND_RETRY, RETRY, TURN_ON }

/** Only a subscription can bring other settings of the same server, so a manual group is just tried again. */
internal fun issueRemedy(issue: ConnectionIssue, canUpdate: Boolean): IssueRemedy = when (issue) {
    is ConnectionIssue.Lost -> IssueRemedy.TURN_ON
    ConnectionIssue.PermissionDenied -> IssueRemedy.RETRY
    is ConnectionIssue.StartFailed -> when (issue.reason) {
        StartFailure.NO_SERVER -> IssueRemedy.CHOOSE_SERVER
        StartFailure.CONFIG_INVALID -> if (canUpdate) IssueRemedy.UPDATE_AND_RETRY else IssueRemedy.RETRY
        else -> IssueRemedy.RETRY
    }
}

@StringRes
private fun issueTextRes(issue: ConnectionIssue): Int = when (issue) {
    is ConnectionIssue.Lost -> when (issue.reason) {
        LostReason.RELOAD_FAILED -> R.string.notification_vpn_lost_reload
        LostReason.REVOKED -> R.string.notification_vpn_lost_revoked
    }
    ConnectionIssue.PermissionDenied -> R.string.home_permission_text
    is ConnectionIssue.StartFailed -> when (issue.reason) {
        StartFailure.NO_SERVER -> R.string.home_reason_no_server
        StartFailure.CONFIG_INVALID -> R.string.home_reason_config
        StartFailure.CORE_FAILED -> R.string.home_reason_core
        StartFailure.VPN_INTERFACE -> R.string.home_reason_interface
        StartFailure.TUNNEL_FAILED -> R.string.home_reason_tunnel
        StartFailure.TIMEOUT -> R.string.home_reason_timeout
        StartFailure.PERMISSION -> R.string.home_permission_text
        StartFailure.UNKNOWN -> R.string.home_reason_unknown
    }
}

/** Why there is no connection and what to do about it; the card has room only for the way here. */
@Composable
internal fun IssueWindow(
    issue: ConnectionIssue,
    canUpdate: Boolean,
    onUpdateAndRetry: () -> Unit,
    onRetry: () -> Unit,
    onOtherServer: () -> Unit,
    onCopyReport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lost = issue is ConnectionIssue.Lost
    FrostModal(
        title = stringResource(if (lost) R.string.notification_vpn_lost_title else R.string.home_reason_title_start),
        onDismiss = onDismiss,
    ) {
        Text(stringResource(issueTextRes(issue)), style = MaterialTheme.typography.bodyLarge)
        FrostModalGroup(title = null) {
            val item = @Composable { label: Int, icon: Int?, action: () -> Unit ->
                // Close first: the action may open the next window.
                FrostModalItem(stringResource(label), iconRes = icon, onClick = { onDismiss(); action() })
            }
            when (issueRemedy(issue, canUpdate)) {
                IssueRemedy.CHOOSE_SERVER -> Unit
                IssueRemedy.UPDATE_AND_RETRY ->
                    item(R.string.home_reason_update_retry, R.drawable.ic_refresh_24dp, onUpdateAndRetry)
                IssueRemedy.RETRY -> item(R.string.home_import_retry, R.drawable.ic_power_24dp, onRetry)
                IssueRemedy.TURN_ON -> item(R.string.home_reason_restart, R.drawable.ic_power_24dp, onRetry)
            }
            item(R.string.home_line_other_server, R.drawable.ic_subscriptions_24dp, onOtherServer)
            item(R.string.home_reason_copy, R.drawable.ic_copy, onCopyReport)
        }
    }
}

/**
 * What support needs to know about [issue]. The text can go to any chat, so it holds no server, address, link
 * or key; the reason is the stable code, not a translated sentence.
 */
internal fun issueReport(
    issue: ConnectionIssue,
    appVersion: String,
    androidVersion: String,
    sdk: Int,
    mode: String,
    time: Instant,
): String {
    val code = when (issue) {
        is ConnectionIssue.Lost -> "LOST/${issue.reason.name}"
        ConnectionIssue.PermissionDenied -> "START/${StartFailure.PERMISSION.name}"
        is ConnectionIssue.StartFailed -> "START/${issue.reason.name}"
    }
    return "FrostMost $appVersion\nAndroid $androidVersion (API $sdk)\nMode: $mode\nReason: $code\nTime: $time"
}
