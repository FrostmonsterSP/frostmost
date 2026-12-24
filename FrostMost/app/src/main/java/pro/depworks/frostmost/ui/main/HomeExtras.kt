package pro.depworks.frostmost.ui.main

import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.ConnectionSpeed
import pro.depworks.frostmost.extension.toSpeedString
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.frostInnerColors

/*
 * The optional blocks of the home screen: they fill space the mandatory blocks leave free, and the
 * page shows each of them whole or not at all ([shownExtras]).
 */

// ---------- spacing ----------

/** The page height, at the normal text size, from which the home screen has its full gaps. */
private val HOME_ROOMY_HEIGHT = 760.dp

/** The page height at which the gaps are at their smallest. */
private val HOME_TIGHT_HEIGHT = 600.dp

/** 0 in a page with room for the full gaps, 1 in one that needs the smallest; see [homeGap]. */
internal val LocalHomeTightness = staticCompositionLocalOf { 0f }

/** Enlarged text takes the room of a smaller window, so it counts as one. */
internal fun homeTightness(pageHeight: Dp, fontScale: Float): Float =
    ((HOME_ROOMY_HEIGHT - pageHeight / fontScale) / (HOME_ROOMY_HEIGHT - HOME_TIGHT_HEIGHT)).coerceIn(0f, 1f)

/** A gap of the home screen: [roomy] in a tall window, down to [tight] in a low one. */
@Composable
internal fun homeGap(roomy: Dp, tight: Dp): Dp = lerp(roomy, tight, LocalHomeTightness.current)

/** The gap between two neighbouring blocks of the page. */
@Composable
internal fun homeBlockGap(): Dp = homeGap(FrostSpacing.cardGap, FrostSpacing.s)

// ---------- which blocks fit ----------

/**
 * Which optional blocks are shown in [free] pixels: in order of priority, each one that still fits
 * whole together with the [gap] below it. A null height is a block with nothing to show.
 */
internal fun shownExtras(heights: List<Int?>, gap: Int, free: Int): List<Boolean> {
    var left = free
    return heights.map { height ->
        val fits = height != null && height + gap <= left
        if (fits) left -= height + gap
        fits
    }
}

// ---------- speed ----------

/** Samples kept for the graph: two minutes at one sample every three seconds. */
private const val HOME_SPEED_HISTORY = 40

/** The speed of the running connection; [history] holds the latest downlink samples, oldest first. */
internal data class HomeSpeed(
    val uplink: Long,
    val downlink: Long,
    val startedAtElapsedMillis: Long,
    val history: List<Long>,
)

/** Adds [sample]; a sample of a newer connection starts the history over. */
internal fun HomeSpeed?.withSample(sample: ConnectionSpeed): HomeSpeed {
    val earlier = this?.takeIf { it.startedAtElapsedMillis == sample.startedAtElapsedMillis }?.history.orEmpty()
    return HomeSpeed(
        uplink = sample.uplinkBytesPerSecond,
        downlink = sample.downlinkBytesPerSecond,
        startedAtElapsedMillis = sample.startedAtElapsedMillis,
        history = (earlier + sample.downlinkBytesPerSecond).takeLast(HOME_SPEED_HISTORY),
    )
}

/** Seconds since the core started; null until the service has told when that was. */
internal fun uptimeSeconds(startedAtElapsedMillis: Long?, nowElapsedMillis: Long): Long? =
    startedAtElapsedMillis?.takeIf { it > 0L }?.let { ((nowElapsedMillis - it) / 1000).coerceAtLeast(0L) }

/** The time since the connection started, ticking every second while the screen is visible. */
@Composable
private fun uptimeText(startedAtElapsedMillis: Long?): String {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(SystemClock.elapsedRealtime(), startedAtElapsedMillis, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = SystemClock.elapsedRealtime()
                delay(1000L)
            }
        }
    }
    return uptimeSeconds(startedAtElapsedMillis, now)?.let(DateUtils::formatElapsedTime).orEmpty()
}

/**
 * Download, upload and the time since the connection started, on lines that never wrap: the height
 * of the plate must not follow the numbers. With [graph] the recent download speed is drawn below.
 */
@Composable
private fun SpeedBlock(mainViewModel: MainViewModel, onAccent: Boolean, graph: Boolean, modifier: Modifier = Modifier) {
    val speed by mainViewModel.speed.collectAsStateWithLifecycle()
    val down = (speed?.downlink ?: 0L).toSpeedString()
    val up = (speed?.uplink ?: 0L).toSpeedString()
    val uptime = uptimeText(speed?.startedAtElapsedMillis)
    val description = stringResource(R.string.home_speed_description, down, up, uptime)
    FrostSurface(colors = sectionPlateColors(onAccent), modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(FrostSpacing.l)
                .clearAndSetSemantics { contentDescription = description },
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            val figure = @Composable { text: String, width: Modifier ->
                Text(
                    text, width,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val time = @Composable {
                Text(
                    uptime,
                    style = MaterialTheme.typography.bodySmall,
                    color = sectionMuted(onAccent),
                    maxLines = 1,
                )
            }
            if (LocalDensity.current.fontScale < LARGE_FONT_SCALE) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
                ) {
                    figure("↓ $down", Modifier.weight(1f))
                    figure("↑ $up", Modifier.weight(1f))
                    time()
                }
            } else {
                figure("↓ $down", Modifier)
                figure("↑ $up", Modifier)
                time()
            }
            if (graph) SpeedGraph(speed?.history.orEmpty(), if (onAccent) Color.White else MaterialTheme.colorScheme.primary)
        }
    }
}

/** The recent download speed, newest at the right edge, against its own highest value. */
@Composable
private fun SpeedGraph(history: List<Long>, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(FrostSpacing.xxxl)) {
        val stroke = FrostSpacing.xxs.toPx()
        val room = size.height - stroke
        val peak = (history.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val step = size.width / (HOME_SPEED_HISTORY - 1)
        val values = history.ifEmpty { listOf(0L) }
        val first = size.width - step * (values.size - 1)
        val path = Path()
        values.forEachIndexed { index, value ->
            val y = stroke / 2 + room * (1f - value.toFloat() / peak)
            // The part not measured yet is a flat line, so the plate never looks broken.
            if (index == 0) {
                path.moveTo(0f, stroke / 2 + room)
                path.lineTo(first, stroke / 2 + room)
            }
            path.lineTo(first + step * index, y)
        }
        drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ---------- servers ----------

private const val HOME_SERVER_TILES = 2

/**
 * The servers offered beside the selected one: the fastest measured, then the untested, then those
 * that did not answer. A running test resets and refills the pings one by one, so while it runs the
 * tiles on screen, [held], stay where they are.
 */
internal fun otherServers(
    rows: List<ServerRowUiModel>,
    selectedGuid: String?,
    held: List<String> = emptyList(),
): List<ServerRowUiModel> {
    val others = rows.filter { it.guid != selectedGuid }
    val kept = held.mapNotNull { guid -> others.firstOrNull { it.guid == guid } }
    if (kept.isNotEmpty() && kept.size == minOf(HOME_SERVER_TILES, others.size)) return kept
    return others.sortedBy {
        when {
            it.testDelayMillis > 0L -> it.testDelayMillis
            it.testDelayMillis == 0L -> Long.MAX_VALUE - 1
            else -> Long.MAX_VALUE
        }
    }.take(HOME_SERVER_TILES)
}

/** "Change server": one tap moves to another server of the group without opening the list. */
@Composable
private fun ServersBlock(
    groupId: String,
    servers: List<ServerRowUiModel>,
    isTesting: Boolean,
    onAccent: Boolean,
    onAction: (MainAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val input = LocalInputModeManager.current
    val firstTile = remember { FocusRequester() }
    // The tapped tile leaves the block; a keyboard or a remote continues from the first one left.
    var refocus by remember { mutableStateOf(false) }
    LaunchedEffect(servers.map { it.guid }) {
        if (refocus && input.inputMode == InputMode.Keyboard) firstTile.requestFocus()
        refocus = false
    }
    // Darker than the plate on the accent: white text on a second light layer would lose contrast.
    val inner = if (onAccent) FrostSurfaceColors(Color.Black.copy(alpha = 0.16f), ACCENT_ON_PAGE) else frostInnerColors()
    FrostSurface(colors = sectionPlateColors(onAccent), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(start = FrostSpacing.m, end = FrostSpacing.m, bottom = FrostSpacing.m)) {
            Row(
                Modifier.fillMaxWidth().padding(start = FrostSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
            ) {
                Text(
                    stringResource(R.string.home_change_server),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                )
                PingButton(isTesting, inner) {
                    onAction(if (isTesting) MainAction.CancelTesting else MainAction.TestGroupServers(groupId))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
                servers.forEachIndexed { index, server ->
                    key(server.guid) {
                        FrostSurface(
                            colors = inner,
                            shape = FrostRadius.tile,
                            onClick = {
                                refocus = true
                                onAction(MainAction.SelectServer(server.guid))
                            },
                            onClickLabel = stringResource(R.string.home_server_select),
                            modifier = Modifier
                                .weight(1f)
                                .then(if (index == 0) Modifier.focusRequester(firstTile) else Modifier),
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = FrostSpacing.touchTarget)
                                    .padding(horizontal = FrostSpacing.m, vertical = FrostSpacing.s),
                            ) {
                                Text(
                                    server.remarks,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (server.testDelayMillis > 0L) {
                                        stringResource(R.string.server_test_delay_value, server.testDelayMillis)
                                    } else {
                                        stringResource(R.string.home_server_ping_unknown)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sectionMuted(onAccent),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A visible button plate inside a full touch target. */
@Composable
private fun PingButton(isTesting: Boolean, colors: FrostSurfaceColors, onClick: () -> Unit) {
    val label = stringResource(if (isTesting) R.string.home_check_stop else R.string.home_check)
    FrostSurface(
        colors = FrostSurfaceColors(Color.Transparent, colors.content),
        shape = FrostRadius.chip,
        onClick = onClick,
        onClickLabel = label,
    ) {
        Row(
            Modifier.heightIn(min = FrostSpacing.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FrostSurface(colors = colors, shape = FrostRadius.chip) {
                Text(
                    label,
                    Modifier.padding(horizontal = FrostSpacing.m, vertical = FrostSpacing.s),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

// ---------- the blocks in order of priority ----------

/**
 * The optional blocks below the provider's message, the most important first. While the VPN is on the
 * speed comes before the servers. A wide page shows both in one row, with the graph.
 */
@Composable
internal fun homeExtras(
    groupId: String,
    rows: List<ServerRowUiModel>,
    uiState: MainUiState,
    mainViewModel: MainViewModel,
    onAccent: Boolean,
    wide: Boolean,
    onAction: (MainAction) -> Unit,
): List<@Composable () -> Unit> {
    val shown = remember(groupId) { arrayOf(emptyList<String>()) }
    val servers = otherServers(rows, uiState.selectedGuid, if (uiState.isTesting) shown[0] else emptyList())
    SideEffect { shown[0] = servers.map { it.guid } }
    val change = @Composable { modifier: Modifier ->
        ServersBlock(groupId, servers, uiState.isTesting, onAccent, onAction, modifier)
    }
    val running = uiState.isRunning
    return buildList {
        if (running && wide && servers.isNotEmpty()) {
            add {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
                ) {
                    SpeedBlock(mainViewModel, onAccent, graph = true, Modifier.weight(1f).fillMaxHeight())
                    change(Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else {
            if (running) add { SpeedBlock(mainViewModel, onAccent, graph = wide, Modifier.fillMaxWidth()) }
            if (servers.isNotEmpty()) add { change(Modifier.fillMaxWidth()) }
        }
    }
}
