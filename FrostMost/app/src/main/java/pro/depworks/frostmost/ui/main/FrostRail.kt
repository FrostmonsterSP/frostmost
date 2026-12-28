package pro.depworks.frostmost.ui.main

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostBackdropPlace
import pro.depworks.frostmost.ui.compose.FrostMedallion
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.HomeMotionEnterSpec
import pro.depworks.frostmost.ui.compose.LocalFrostWindowColors
import pro.depworks.frostmost.ui.compose.frostBackdrop

private val RailWidth = 80.dp
private val PanelWidth = 280.dp

// The closed rail has only what the page has no button for: the first items on top, the last ones at the bottom edge.
// The open one adds the rest of the menu between them, in its order.
internal val railPrimary: List<MainDestination?> = listOf(null, MainDestination.Settings)
internal val railBottom = listOf(MainDestination.Appearance, MainDestination.Logcat, MainDestination.About)
internal val railService =
    menuModalGroups().flatMap { group -> group.items.mapNotNull { it.destination } } - railPrimary.toSet() - railBottom.toSet()

/** The rows at the bottom of the open menu and two above them; in a lower window all of them scroll as one. */
private val RailScrollsBelow = (FrostSpacing.touchTarget + FrostSpacing.xs) * (railBottom.size + 2)

@Composable
internal fun FrostRailHost(
    wide: Boolean,
    selected: MainDestination?,
    page: FrostSurfaceColors,
    /** The page is filled with the accent of the subscription, and [page] with it. */
    onAccent: Boolean,
    onNavigate: (MainDestination?) -> Unit,
    /** The container of [page] while it changes; read only when the rail is drawn. */
    ground: () -> Color = { page.container },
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
            val window = LocalFrostWindowColors.current
            val scheme = window?.scheme ?: MaterialTheme.colorScheme
            // The open menu is a window: its head is the accent, and its rows lie on the page of a window.
            val ownHead = window?.head?.takeIf { expanded && !onAccent }
            val head = ownHead ?: page
            val ownBody = expanded && !onAccent
            val body = if (ownBody) FrostSurfaceColors(scheme.background, scheme.onBackground) else page
            FrostSurface(
                colors = head,
                containerAt = ground.takeIf { ownHead == null },
                shape = if (expanded) FrostRadius.card.copy(topStart = ZeroCornerSize, bottomStart = ZeroCornerSize) else RectangleShape,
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
                // Inside the surface: the strip beside the cutout belongs to the rail and takes its colour.
                val width = Modifier.windowInsetsPadding(startInset).width(if (expanded) PanelWidth else RailWidth)
                Column(Modifier.fillMaxHeight()) {
                    Row(
                        (if (expanded) Modifier.frostBackdrop(FrostBackdropPlace.Head) else Modifier).then(width)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                            .padding(start = (RailWidth - FrostSpacing.touchTarget) / 2, end = FrostSpacing.l)
                            .padding(vertical = FrostSpacing.s),
                        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MenuButton(head.copy(container = Color.Transparent), Modifier.focusRequester(menu), expanded) {
                            if (expanded) dismiss() else open = true
                        }
                        if (expanded) {
                            Text(
                                stringResource(R.string.app_name), Modifier.weight(1f),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            FrostMedallion()
                        }
                    }
                    FrostSurface(
                        colors = body,
                        containerAt = ground.takeIf { !ownBody },
                        modifier = Modifier.weight(1f),
                        shape = if (expanded) FrostRadius.card.copy(bottomEnd = ZeroCornerSize, bottomStart = ZeroCornerSize) else RectangleShape,
                    ) {
                        RailItems(
                            expanded = expanded,
                            ground = if (ownBody) ({ body.container }) else ground,
                            modifier = width
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                                .padding(FrostSpacing.s),
                        ) { destination, place ->
                            val active = destination == item
                            RailItem(
                                destination, active, expanded,
                                colors = when {
                                    // The body shows through: it may be changing its colour.
                                    !active -> body.copy(container = Color.Transparent)
                                    // The tone of the panel inside the card: a colour of the scheme reads as a hole in the accent.
                                    onAccent -> FrostSurfaceColors(Color.Black.copy(alpha = 0.22f), page.content)
                                    else -> FrostSurfaceColors(scheme.primaryContainer, scheme.onPrimaryContainer)
                                },
                                place.then(if (active) Modifier.focusRequester(current) else Modifier),
                            ) {
                                open = false
                                onNavigate(destination)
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

/**
 * The items at the top and at the bottom of the rail. An item stands at the same place in the closed and in the open
 * rail: the open one only adds [railService] between the two groups, and scrolls the upper one when there is no room.
 */
@Composable
private fun RailItems(
    expanded: Boolean,
    ground: () -> Color,
    modifier: Modifier,
    entry: @Composable (MainDestination?, Modifier) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val short = expanded && maxHeight < RailScrollsBelow
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxSize().then(if (short) Modifier.verticalScroll(scroll) else Modifier),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
        ) {
            // The closed rail divides its height by the number of items, so all of them are equally high.
            Column(
                Modifier.fillMaxWidth()
                    .then(if (short) Modifier else Modifier.weight(if (expanded) 1f else railPrimary.size.toFloat()))
                    .then(if (expanded && !short) Modifier.moreBelow(scroll, ground).verticalScroll(scroll) else Modifier),
                verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
            ) {
                (if (expanded) railPrimary + railService else railPrimary).forEach { destination ->
                    key(destination) { entry(destination, if (expanded) Modifier else Modifier.weight(1f, fill = false)) }
                }
            }
            Column(
                Modifier.fillMaxWidth().then(if (expanded) Modifier else Modifier.weight(railBottom.size.toFloat())),
                verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs, Alignment.Bottom),
            ) {
                railBottom.forEach { destination ->
                    key(destination) { entry(destination, if (expanded) Modifier else Modifier.weight(1f, fill = false)) }
                }
            }
        }
    }
}

/** The rows fade at the lower edge while there are more of them: a whole number of rows would look like all of them. */
private fun Modifier.moreBelow(scroll: ScrollState, ground: () -> Color): Modifier = drawWithContent {
    drawContent()
    if (scroll.canScrollForward) {
        val top = size.height - FrostSpacing.touchTarget.toPx()
        drawRect(
            Brush.verticalGradient(listOf(ground().copy(alpha = 0f), ground()), startY = top, endY = size.height),
            topLeft = Offset(0f, top),
        )
    }
}

/** The name of a screen where the menu has one line for it. */
internal val MainDestination.menuLabelRes: Int
    @StringRes get() = if (this == MainDestination.BackupRestore) R.string.rail_backup else labelRes

@Composable
private fun RailItem(
    destination: MainDestination?,
    active: Boolean,
    expanded: Boolean,
    colors: FrostSurfaceColors,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val label = stringResource(destination?.menuLabelRes ?: R.string.rail_home)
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

/** The menu glyph alone; the brand has its place in the picture and in the head of the menu. [expanded] is null where it opens a window. */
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

/** A button of the rail, of the menu or the menu button: a ring marks the focus, and Space activates it like Enter. */
@Composable
internal fun RailButton(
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
