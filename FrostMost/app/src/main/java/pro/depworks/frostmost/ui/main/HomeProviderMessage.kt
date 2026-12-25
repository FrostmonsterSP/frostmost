package pro.depworks.frostmost.ui.main

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.frostCardColors
import kotlin.math.abs
import kotlin.math.sign

/** How much of its own tone the plate of the message keeps; the rest is the page behind it. */
private const val HOME_MESSAGE_ALPHA = 0.6f

/** The plate of the message on the neutral page; on the accent it is translucent like every other plate. */
internal fun messageContainer(surface: Color): Color = surface.copy(alpha = HOME_MESSAGE_ALPHA)

/** The speed per second from which a swipe counts whatever its distance. */
private val MESSAGE_FLING = 400.dp

/**
 * Where a released message goes: 0 back to its place, [width] or its negative off the page. It leaves after a third
 * of its width or a [fling] outwards; a fling back to the middle keeps it.
 */
internal fun messageSwipeTarget(offset: Float, velocity: Float, width: Float, fling: Float): Float = when {
    width <= 0f -> 0f
    abs(velocity) >= fling -> if (sign(velocity) == sign(offset)) sign(offset) * width else 0f
    abs(offset) > width / 3 -> sign(offset) * width
    else -> 0f
}

/**
 * The plate of the provider's message; the page decides whether there is room for it. A swipe to either side or the
 * button closes it: a remote, a keyboard and TalkBack have no swipe. The focus of a closed button goes to [nextFocus].
 */
@Composable
internal fun ProviderMessage(message: String, onAccent: Boolean, nextFocus: FocusRequester, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val fling = with(LocalDensity.current) { MESSAGE_FLING.toPx() }
    val dismiss by rememberUpdatedState(onDismiss)
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val settle = { velocity: Float, target: Float ->
        settling?.cancel()
        settling = scope.launch {
            animate(offset, target, initialVelocity = velocity) { value, _ -> offset = value }
            if (target != 0f) dismiss()
        }
    }
    val neutral = frostCardColors()
    FrostSurface(
        colors = homePlateColors(onAccent, neutral.copy(container = messageContainer(neutral.container))),
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width }
            .graphicsLayer {
                translationX = offset
                alpha = if (size.width > 0f) (1f - abs(offset) / size.width).coerceIn(0f, 1f) else 1f
            }
            .draggable(
                state = rememberDraggableState { offset += it },
                orientation = Orientation.Horizontal,
                onDragStarted = { settling?.cancel() },
                onDragStopped = { velocity -> settle(velocity, messageSwipeTarget(offset, velocity, width.toFloat(), fling)) },
            ),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = FrostSpacing.l, bottom = FrostSpacing.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_announce_title),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                )
                var focused by remember { mutableStateOf(false) }
                IconButton(
                    onClick = {
                        // The button is about to go: the focus moves on instead of leaving the page.
                        if (focused) nextFocus.requestFocus()
                        dismiss()
                    },
                    modifier = Modifier.onFocusChanged { focused = it.isFocused },
                ) {
                    Icon(
                        painterResource(R.drawable.ic_close_24dp),
                        contentDescription = stringResource(R.string.home_announce_close),
                    )
                }
            }
            SelectionContainer(Modifier.padding(end = FrostSpacing.l)) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
