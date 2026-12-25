package pro.depworks.frostmost.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.HOME_MOTION_MAX_MS
import pro.depworks.frostmost.ui.compose.HomeMotionEmphasisColorSpec
import pro.depworks.frostmost.ui.compose.homeMotionSpringSpec
import kotlinx.coroutines.currentCoroutineContext

/** Diameter of the round power control. */
internal val POWER_DIAMETER = 56.dp

/** The glyph inside it. Well inside the circle, so it can never touch or clip the edge. */
private val POWER_GLYPH = 24.dp

private val RING_IDLE = 1.6.dp
private val RING_ACTIVE = 3.dp

/** The ring of a state that needs the user; light tones, as the ring lies on a saturated accent. */
private val RING_WARNING = Color(0xFFF7DFA8)
private val RING_DANGER = Color(0xFFF9C9C4)

private const val RING_TURN_MS = 1_100
private const val WAVE_MS = 700

/** How much of the ring a state draws, 0..1. [HomeStatus.SWITCHING] counts down instead. */
internal fun powerRingShare(status: HomeStatus): Float = when (status) {
    HomeStatus.DISCONNECTED, HomeStatus.CONNECTED, HomeStatus.SWITCHING -> 1f
    HomeStatus.CONNECTING, HomeStatus.RECOVERING -> 0.26f
    HomeStatus.CHECKING -> 0.72f
    HomeStatus.UNREACHABLE -> 0.78f
    HomeStatus.FAILED, HomeStatus.LOST, HomeStatus.NEEDS_PERMISSION -> 0.34f
}

/** The states in which something is being waited for; only these draw frames without end. */
internal fun powerRingTurns(status: HomeStatus): Boolean =
    status == HomeStatus.CONNECTING || status == HomeStatus.CHECKING || status == HomeStatus.RECOVERING

/**
 * The round power control: an *indicator*, never a target. The whole card, or the button of the rail, is the
 * one toggle; this circle shows the state the way a switch does and is hidden from TalkBack.
 *
 * On a working connection it is a white disc with the glyph in the [accent]. Otherwise only the ring is drawn,
 * in the accent's own foreground: a full thin one at rest, a turning part while something is waited for, a
 * standing part when the link is broken, and the time left to undo a change of subscription ([undoMillis]).
 */
@Composable
internal fun FrostPowerControl(
    status: HomeStatus,
    accent: Color,
    undoMillis: Long,
    modifier: Modifier = Modifier,
    pressed: Boolean = false,
    compact: Boolean = false,
) {
    val diameter = if (compact) FrostSpacing.touchTarget else POWER_DIAMETER
    val lit = status.isLit
    val plate by animateColorAsState(
        if (lit) ACCENT_ON_PAGE else ACCENT_ON_PAGE.copy(alpha = 0f), HomeMotionEmphasisColorSpec, label = "powerPlate",
    )
    val glyph by animateColorAsState(if (lit) accent else ACCENT_ON_PAGE, HomeMotionEmphasisColorSpec, label = "powerGlyph")
    val ring by animateColorAsState(
        when (status) {
            HomeStatus.UNREACHABLE -> RING_WARNING
            HomeStatus.FAILED, HomeStatus.LOST, HomeStatus.NEEDS_PERMISSION -> RING_DANGER
            else -> ACCENT_ON_PAGE
        },
        HomeMotionEmphasisColorSpec, label = "powerRing",
    )
    val share by animateFloatAsState(powerRingShare(status), tween(HOME_MOTION_MAX_MS), label = "powerShare")
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, homeMotionSpringSpec(), label = "powerPress")

    val left = remember { Animatable(1f) }
    LaunchedEffect(status) {
        left.snapTo(1f)
        if (status != HomeStatus.SWITCHING) return@LaunchedEffect
        // It counts real time, so the animation speed of the system must not change it.
        val speed = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        if (speed > 0f) left.animateTo(0f, tween((undoMillis / speed).toInt(), easing = LinearEasing))
    }
    val wave = remember { Animatable(1f) }
    val seen = remember { arrayOf(status) }
    LaunchedEffect(status) {
        val came = seen[0] != status
        seen[0] = status
        if (came && lit) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(WAVE_MS))
        }
    }
    val turn = if (powerRingTurns(status)) {
        rememberInfiniteTransition(label = "powerTurn").animateFloat(
            0f, 360f, infiniteRepeatable(tween(RING_TURN_MS, easing = LinearEasing), RepeatMode.Restart), label = "powerTurn",
        )
    } else {
        null
    }

    Box(
        modifier
            .size(diameter)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                val spread = wave.value
                if (spread < 1f) {
                    drawCircle(
                        ACCENT_ON_PAGE.copy(alpha = 0.8f * (1f - spread)), size.minDimension / 2 * (1f + 1.1f * spread),
                        style = Stroke(FrostSpacing.xxs.toPx()),
                    )
                }
                drawCircle(plate)
                val width = (if (status == HomeStatus.DISCONNECTED) RING_IDLE else RING_ACTIVE).toPx()
                val sweep = 360f * if (status == HomeStatus.SWITCHING) left.value else share
                drawArc(
                    color = ring,
                    startAngle = -90f + (turn?.value ?: 0f),
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    style = Stroke(width, cap = StrokeCap.Round),
                )
            }
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_power_24dp), null, Modifier.size(POWER_GLYPH), tint = glyph)
    }
}

/** The glyph beside the "Configure" label. */
private val CONFIGURE_GLYPH = 14.dp

/** The width [ConfigureChip] takes with its label. */
@Composable
internal fun configureChipWidth(fit: HomeTextFit): Dp = CONFIGURE_GLYPH + FrostSpacing.xs + FrostSpacing.m * 2 +
    fit.width(stringResource(R.string.home_configure), MaterialTheme.typography.labelSmall)

/**
 * "Configure" inside the hero card, beside the subscription name: quiet, always reachable. Its own click
 * consumes the press before the card's toggle sees it, and its own semantics keep it a second TalkBack node.
 *
 * It is laid out on every card, the previews included, because its width is what the name gives up: without it
 * the name of a preview would wrap elsewhere and the card would change height while the pager moves. Not
 * [enabled] it is neither a click nor a focus stop, and the caller makes it invisible.
 */
@Composable
internal fun ConfigureChip(
    name: String,
    onConfigure: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Without it the glyph stands alone; the accessible name stays. */
    labelled: Boolean = true,
) {
    val label = stringResource(R.string.home_configure_named, name)
    val text = stringResource(R.string.home_configure)
    Box(
        modifier
            // One line of small text is about 20 dp tall; the rest of the box is the touch target.
            .heightIn(min = FrostSpacing.touchTarget)
            .then(
                if (enabled) {
                    Modifier
                        .clip(FrostRadius.chip)
                        .clickable(onClickLabel = label, role = Role.Button, onClick = onConfigure)
                        .clearAndSetSemantics {
                            contentDescription = label
                            role = Role.Button
                            onClick(label = label) {
                                onConfigure()
                                true
                            }
                        }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = FrostSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
        ) {
            Icon(
                painterResource(R.drawable.ic_settings_24dp),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(if (labelled) CONFIGURE_GLYPH else 24.dp),
            )
            if (labelled) Text(text, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}
