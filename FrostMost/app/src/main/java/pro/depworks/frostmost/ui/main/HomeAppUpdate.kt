package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppUpdateOffer
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostPrimaryButton
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextButton

/** Offers a new release on entering the app. Closing the window in any way refuses this version. */
@Composable
internal fun AppUpdateWindow(offer: AppUpdateOffer, onAction: (MainAction) -> Unit) {
    val dismiss = { onAction(MainAction.DismissAppUpdate(offer.version)) }
    FrostModal(title = stringResource(R.string.update_available, offer.displayVersion), onDismiss = dismiss) {
        val notes = offer.notes
        if (!notes.isNullOrBlank()) {
            Text(
                notes,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
    }
}
