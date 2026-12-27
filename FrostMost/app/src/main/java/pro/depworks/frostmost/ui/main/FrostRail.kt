package pro.depworks.frostmost.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.HomeMotionEnterSpec

private val RailWidth = 80.dp
private val PanelWidth = 280.dp

// The closed rail has only what the page has no button for: the first items on top, the last ones at the bottom edge.
// The open one adds the rest of the menu between them, in its order.
internal val railPrimary: List<MainDestination?> = listOf(null, MainDestination.Settings)
internal val railBottom = listOf(MainDestination.Appearance, MainDestination.Logcat, MainDestination.About)
internal val railService =
    menuModalGroups().flatMap { group -> group.items.mapNotNull { it.destination } } - railPrimary.toSet() - railBottom.toSet()

/** Below it the open menu scrolls as one: the menu button, the seven items, the title of their group and the VPN. */
private val RailScrollsBelow = FrostSpacing.touchTarget * 10

@Composable
internal fun FrostRailHost(
    wide: Boolean,
    selected: MainDestination?,
    connection: HomeConnection,
    page: FrostSurfaceColors,
    /** The page is filled with the accent of the subscription, and [page] with it. */
    onAccent: Boolean,
    accent: Color,
    undoMillis: Long,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination?) -> Unit,
    content: @Composable () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wide) { if (!wide) open = false }
    val expanded = wide && open
    val menu = remember { FocusRequester() }
    val current = remember { FocusRequester() }
    val dismiss: () -> Unit = {
        open = false
        menu.requestFocus()
    }
    // A screen opened from a button of the page has no item here: it belongs to the page.
    val item = selected.takeIf { it in railPrimary || it in railService || it in railBottom }
    val startInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Start)
    Box(Modifier.fillMaxSize()) {
        // Keep the content slot and its width stable through expansion.
        Box(
            Modifier.fillMaxSize()
                .then(if (wide) Modifier.windowInsetsPadding(startInset).padding(start = RailWidth) else Modifier)
                .then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier),
        ) { content() }
        if (wide) {
            BackHandler(enabled = expanded, onBack = dismiss)
            if (expanded) {
                FrostSurface(
                    colors = FrostSurfaceColors(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f), Color.White),
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { dismiss() } },
                    shape = RectangleShape,
                ) {}
            }
            FrostSurface(
                colors = page,
                shape = RectangleShape,
                modifier = Modifier.fillMaxHeight()
                    .animateContentSize(HomeMotionEnterSpec)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .onPreviewKeyEvent {
                        if (expanded && it.key == Key.DirectionRight) {
                            if (it.type == KeyEventType.KeyUp) dismiss()
                            true
                        } else false
                    }
                    .focusProperties { onExit = { if (expanded) cancelFocusChange() } }
                    .focusGroup(),
            ) {
                BoxWithConstraints(
                    // Inside the surface: the strip beside the cutout belongs to the rail and takes its colour.
                    Modifier.fillMaxHeight()
                        .windowInsetsPadding(startInset)
                        .width(if (expanded) PanelWidth else RailWidth)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                        .padding(vertical = FrostSpacing.s),
                ) {
                    // With a short window or open IME, keep all actions of the open menu in the same scroll range.
                    // The closed rail never scrolls: its items share the height there is.
                    val short = expanded && maxHeight < RailScrollsBelow
                    val scroll = rememberScrollState()
                    val entry: @Composable (MainDestination?, Modifier) -> Unit = { destination, place ->
                        val active = destination == item
                        RailItem(
                            destination, active, expanded, onAccent, page,
                            place.then(if (active) Modifier.focusRequester(current) else Modifier),
                        ) {
                            open = false
                            onNavigate(destination)
                        }
                    }
                    Column(
                        Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(scroll) else Modifier),
                        verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
                    ) {
                        Row(
                            Modifier.padding(start = (RailWidth - FrostSpacing.touchTarget) / 2),
                            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MenuButton(page, Modifier.focusRequester(menu), expanded) {
                                if (expanded) dismiss() else open = true
                            }
                            if (expanded) {
                                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                // The closed rail divides its height by the number of items, so all of them are equally high.
                                .then(if (short) Modifier else Modifier.weight(if (expanded) 1f else railPrimary.size.toFloat()))
                                .then(if (expanded && !short) Modifier.verticalScroll(scroll) else Modifier)
                                .padding(horizontal = FrostSpacing.s),
                            verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
                        ) {
                            val destinations = if (expanded) railPrimary + railService else railPrimary
                            destinations.forEach { destination ->
                                key(destination) {
                                    if (destination == railService.first()) {
                                        Text(
                                            stringResource(R.string.modal_group_service),
                                            modifier = Modifier.padding(FrostSpacing.m),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                    entry(destination, if (expanded) Modifier else Modifier.weight(1f, fill = false))
                                }
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                .then(if (expanded) Modifier else Modifier.weight(railBottom.size.toFloat()))
                                .padding(horizontal = FrostSpacing.s),
                            verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs, Alignment.Bottom),
                        ) {
                            railBottom.forEach { destination ->
                                key(destination) { entry(destination, if (expanded) Modifier else Modifier.weight(1f, fill = false)) }
                            }
                        }
                        if (selected != null) {
                            RailPower(connection, accent, undoMillis, expanded, Modifier.align(Alignment.CenterHorizontally)) {
                                onAction(MainAction.ToggleService)
                            }
                        }
                    }
                }
            }
            LaunchedEffect(expanded, selected) {
                if (expanded) current.requestFocus()
            }
        }
    }
}

@Composable
private fun RailItem(
    destination: MainDestination?,
    active: Boolean,
    expanded: Boolean,
    onAccent: Boolean,
    page: FrostSurfaceColors,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val label = stringResource(when (destination) {
        null -> R.string.rail_home
        MainDestination.BackupRestore -> R.string.rail_backup
        else -> destination.labelRes
    })
    val scheme = MaterialTheme.colorScheme
    val colors = when {
        !active -> page
        // The tone of the panel inside the card: a colour of the scheme reads as a hole in the accent.
        onAccent -> FrostSurfaceColors(Color.Black.copy(alpha = 0.22f), page.content)
        else -> FrostSurfaceColors(scheme.primaryContainer, scheme.onPrimaryContainer)
    }
    RailButton(
        colors = colors,
        modifier = modifier.fillMaxWidth().semantics {
            selected = active
            contentDescription = label
        },
        shape = FrostRadius.tile,
        onClick = onClick,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.screenH).clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.l),
        ) {
            Icon(painterResource(destination?.iconRes ?: R.drawable.ic_rail_home), null, Modifier.size(24.dp))
            if (expanded) Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RailPower(
    connection: HomeConnection,
    accent: Color,
    undoMillis: Long,
    expanded: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val status = stringResource(homeStatusLabelRes(connection.status))
    val server = connection.serverName
    val description = if (server.isNullOrBlank()) status else stringResource(R.string.rail_server_status, server, status)
    val action = stringResource(
        R.string.rail_vpn_action,
        stringResource(
            when (homeTap(connection.status)) {
                HomeTap.TURN_ON -> R.string.home_power_on
                HomeTap.TURN_OFF -> R.string.home_power_off
                HomeTap.CANCEL -> R.string.home_power_cancel
            },
        ),
    )
    val colors = FrostSurfaceColors(accent, readableHomeText(ACCENT_ON_PAGE, accent))
    RailButton(
        colors = colors,
        modifier = modifier.padding(horizontal = FrostSpacing.l).semantics {
            contentDescription = action
            stateDescription = description
        },
        shape = FrostRadius.pill,
        onClick = onClick,
    ) {
        Row(
            Modifier.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            FrostPowerControl(
                status = connection.status,
                accent = accent,
                undoMillis = undoMillis,
                compact = true,
            )
            if (expanded) {
                Text(
                    description,
                    Modifier.weight(1f).padding(end = FrostSpacing.l),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The menu glyph alone; the brand has its place in the picture. [expanded] is null where it opens a window. */
@Composable
internal fun MenuButton(
    colors: FrostSurfaceColors,
    modifier: Modifier = Modifier,
    expanded: Boolean? = null,
    onClick: () -> Unit,
) {
    val name = stringResource(R.string.home_menu)
    val state = when (expanded) {
        null -> null
        true -> stringResource(R.string.rail_expanded)
        false -> stringResource(R.string.rail_collapsed)
    }
    val action = stringResource(when (expanded) {
        null -> R.string.home_open_menu
        true -> R.string.rail_collapse
        false -> R.string.rail_expand
    })
    RailButton(
        colors = colors,
        modifier = modifier.size(FrostSpacing.touchTarget).semantics {
            contentDescription = name
            if (state != null) stateDescription = state
        },
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = action,
    ) {
        Icon(painterResource(R.drawable.ic_menu_24dp), null, Modifier.align(Alignment.Center).size(24.dp))
    }
}

/** A button of the rail or the menu button: a ring marks the focus, and Space activates it like Enter. */
@Composable
private fun RailButton(
    colors: FrostSurfaceColors,
    onClick: () -> Unit,
    modifier: Modifier,
    shape: Shape,
    onClickLabel: String? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    FrostSurface(
        colors = colors,
        border = if (focused) BorderStroke(FrostSpacing.xxs, colors.content) else null,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .then(if (enabled) Modifier.railActivation(onClick) else Modifier),
        shape = shape,
        onClick = onClick,
        onClickLabel = onClickLabel,
        enabled = enabled,
        content = content,
    )
}

private fun Modifier.railActivation(onClick: () -> Unit): Modifier = onPreviewKeyEvent {
    if (it.key == Key.Spacebar) {
        if (it.type == KeyEventType.KeyUp) onClick()
        true
    } else false
}
