package pro.depworks.frostmost.ui.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.homeMotionSpringSpec

/** How much of the picture stays while a finger holds it. */
private const val HELD_ALPHA = 0.82f

/**
 * Makes the picture a large control of the current server: a tap does what a tap on the card does, a long press
 * opens the servers in every state, also when the line of the card is busy with something else.
 *
 * The picture reaches the edges of the window, so a press dims it: a smaller one would come off them. [ring] marks
 * the focus of a keyboard or a remote.
 */
@Composable
internal fun Modifier.homePictureControl(
    connection: HomeConnection,
    ring: Color,
    onToggle: () -> Unit,
    onServers: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val shown = animateFloatAsState(if (pressed) HELD_ALPHA else 1f, homeMotionSpringSpec(), label = "pictureHeld")
    val haptic = LocalHapticFeedback.current
    // Not the name of the card's line: that one is the server too, but opens the list.
    val name = stringResource(R.string.home_card_vpn, connection.serverName ?: stringResource(R.string.home_server_none))
    val state = stringResource(homeStatusLabelRes(connection.status))
    return graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) }
        .then(if (focused) Modifier.border(FrostSpacing.xxs * 1.5f, ring, FrostRadius.card) else Modifier)
        .semantics {
            contentDescription = name
            stateDescription = state
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClickLabel = stringResource(homeTapLabelRes(connection.status)),
            onLongClickLabel = stringResource(R.string.home_server_choose),
            onLongClick = onServers,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onToggle()
            },
        )
}
