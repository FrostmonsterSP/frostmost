package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.first
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.ui.compose.FrostModalFrame
import pro.depworks.frostmost.ui.compose.FrostModalKind
import pro.depworks.frostmost.ui.compose.FrostPrimaryButton
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.LocalFrostOpenWindows

/**
 * Offers a new release over whatever screen of the app is open. Nobody asked for this window, so it comes when no other
 * one is open, the keyboard is hidden and [quiet] is true, and then stays until it is answered.
 */
@Composable
internal fun AppUpdateHost(offer: AppUpdateOffer?, quiet: Boolean, anchor: () -> Rect?, onAction: (MainAction) -> Unit) {
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    val windows = LocalFrostOpenWindows.current
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(offer?.version, quiet, windows, keyboard, density) {
        if (offer == null) shown = null
        else if (shown != offer.version && quiet) {
            snapshotFlow { windows.intValue == 0 && keyboard.getBottom(density) == 0 }.first { it }
            shown = offer.version
        }
    }
    if (offer != null && shown == offer.version) AppUpdateWindow(offer, anchor(), onAction)
}

/** Hangs under the top bar like the message of a provider. Closing the window in any way refuses this version. */
@Composable
private fun AppUpdateWindow(offer: AppUpdateOffer, anchor: Rect?, onAction: (MainAction) -> Unit) {
    val dismiss = { onAction(MainAction.DismissAppUpdate(offer.version)) }
    FrostModalFrame(
        title = stringResource(R.string.update_available, offer.displayVersion),
        onDismiss = dismiss,
        kind = if (anchor != null) FrostModalKind.Message else FrostModalKind.Menu,
        anchor = anchor,
        // Long notes scroll under the buttons.
        footer = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FrostTextButton(label = stringResource(R.string.update_not_now), onClick = dismiss)
                FrostPrimaryButton(
                    label = stringResource(R.string.update_now),
                    onClick = { onAction(MainAction.StartAppUpdate) },
                )
            }
        },
    ) {
        Text(
            offer.notes?.takeIf { it.isNotBlank() } ?: stringResource(R.string.update_available_hint),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
