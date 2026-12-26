package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.compose.StatusColorsPalette
import pro.depworks.frostmost.ui.compose.frostRaisedColors

/** The dot lies on a neutral plate or on the accent page, and no one colour reads on both. */
internal fun messageDotColor(onAccent: Boolean, status: StatusColorsPalette): Color =
    if (onAccent) status.warning.chip else status.danger.onNeutral

/** The bell of the top bar: the message of the shown subscription; a dot marks a text of it nobody has opened yet. */
@Composable
internal fun MessageBell(onAccent: Boolean, unread: Boolean, onClick: () -> Unit) {
    val fresh = stringResource(R.string.home_announce_new)
    FrostSurface(
        colors = homePlateColors(onAccent, frostRaisedColors()),
        modifier = Modifier
            .size(FrostSpacing.touchTarget)
            .semantics { if (unread) stateDescription = fresh },
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = stringResource(R.string.home_announce_open),
    ) {
        Box(Modifier.size(FrostSpacing.touchTarget), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_notifications_24dp),
                contentDescription = stringResource(R.string.home_announce_title),
                modifier = Modifier.size(24.dp),
            )
            if (unread) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(FrostSpacing.s)
                        .size(9.dp)
                        .background(messageDotColor(onAccent, LocalStatusColors.current), CircleShape),
                )
            }
        }
    }
}
