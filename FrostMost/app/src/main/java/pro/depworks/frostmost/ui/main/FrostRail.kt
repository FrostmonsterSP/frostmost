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
private val BrandGlyph = 32.dp
private val MenuGlyph = 20.dp

/** The width of [BrandMark]. */
internal val BRAND_MARK_WIDTH = BrandGlyph + MenuGlyph + FrostSpacing.s * 3

// Share the menu's order and grouping. Commands without a destination belong to screen headers.
internal val railPrimary: List<MainDestination?> = listOf(null) + menuModalGroups()
    .filterNot { it.titleRes == R.string.modal_group_service }
    .flatMap { group -> group.items.mapNotNull { it.destination } }
internal val railService = menuModalGroups().single { it.titleRes == R.string.modal_group_service }
    .items.mapNotNull { it.destination }

@Composable
internal fun FrostRailHost(
    wide: Boolean,
    selected: MainDestination?,
    connection: HomeConnection,
    page: FrostSurfaceColors,
    accent: Color,
    onAccent: Boolean,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination?) -> Unit,
    content: @Composable () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wide) { if (!wide) open = false }
    val expanded = wide && open
    val brand = remember { FocusRequester() }
    val current = remember { FocusRequester() }
    val dismiss: () -> Unit = {
        open = false
        brand.requestFocus()
    }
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
                    .windowInsetsPadding(startInset)
                    .width(if (expanded) PanelWidth else RailWidth)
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
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                        .padding(vertical = FrostSpacing.s),
                ) {
                    // With a short window or open IME, keep all actions of the open menu in the same scroll range.
                    // The closed rail never scrolls: its items share the height there is.
                    val short = expanded && maxHeight < FrostSpacing.touchTarget * 4
                    val scroll = rememberScrollState()
                    Column(
                        Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(scroll) else Modifier),
                        verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
                    ) {
                        Row(
                            Modifier.padding(start = FrostSpacing.xxs),
                            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BrandMark(onAccent, Modifier.focusRequester(brand), expanded) {
                                if (expanded) dismiss() else open = true
                            }
                            if (expanded) {
                                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                .then(if (short) Modifier else Modifier.weight(1f))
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
                                    val active = destination == selected
                                    RailItem(
                                        destination, active, expanded, page,
                                        (if (expanded) Modifier else Modifier.weight(1f, fill = false))
                                            .then(if (active) Modifier.focusRequester(current) else Modifier),
                                    ) {
                                        open = false
                                        onNavigate(destination)
                                    }
                                }
                            }
                        }
                        if (selected != null) {
                            RailPower(connection, accent, expanded, Modifier.align(Alignment.CenterHorizontally)) {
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
    page: FrostSurfaceColors,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val label = stringResource(when (destination) {
        null -> R.string.rail_home
        MainDestination.PerAppProxy -> R.string.rail_apps
        MainDestination.UserAssets -> R.string.rail_assets
        MainDestination.BackupRestore -> R.string.rail_backup
        else -> destination.labelRes
    })
    val scheme = MaterialTheme.colorScheme
    val colors = if (active) FrostSurfaceColors(scheme.primaryContainer, scheme.onPrimaryContainer) else page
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
    expanded: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val status = stringResource(homeStatusLabelRes(connection.status))
    val server = connection.serverName
    val description = if (server.isNullOrBlank()) status else stringResource(R.string.rail_server_status, server, status)
    val action = stringResource(
        R.string.rail_vpn_action,
        stringResource(if (connection.isRunning) R.string.home_power_off else R.string.home_power_on),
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
        enabled = connection.powerEnabled,
    ) {
        Row(
            Modifier.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            FrostPowerControl(
                isRunning = connection.isRunning,
                enabled = connection.powerEnabled,
                busy = connection.isConnecting,
                pressed = false,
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

@Composable
internal fun BrandMark(
    onAccent: Boolean,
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
    val scheme = MaterialTheme.colorScheme
    val colors = homePlateColors(onAccent, FrostSurfaceColors(scheme.primaryContainer, scheme.onPrimaryContainer))
    RailButton(
        colors = colors,
        modifier = modifier.height(FrostSpacing.touchTarget).semantics {
            contentDescription = name
            if (state != null) stateDescription = state
        },
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = action,
    ) {
        Row(
            Modifier.align(Alignment.Center).padding(horizontal = FrostSpacing.s),
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(if (onAccent) R.drawable.ic_brand_mark_on_accent else R.drawable.ic_brand_mark),
                contentDescription = null,
                modifier = Modifier.size(BrandGlyph),
            )
            Icon(painterResource(R.drawable.ic_menu_24dp), null, Modifier.size(MenuGlyph))
        }
    }
}

/** A button of the rail or the brand button: a ring marks the focus, and Space activates it like Enter. */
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
