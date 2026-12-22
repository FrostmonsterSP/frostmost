package pro.depworks.frostmost.ui.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import pro.depworks.frostmost.R

/**
 * The one modal window of FrostMost: menus, choices, confirmations, input and QR codes all open in it
 * (design: docs/superpowers/specs/2026-12-22-frostmost-adaptive-ui-design.md §5).
 *
 * It is built on the stable [Dialog] rather than on Material's experimental `ModalBottomSheet`, and it
 * draws its own scrim and surface, so it looks the same on every screen. Below 600 dp of window width
 * it rises from the bottom, within reach of the thumb; from 600 dp it opens in the centre, where a
 * sheet stretched across a tablet would put its items far from each other.
 */
@Composable
fun FrostModal(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable FrostModalScope.() -> Unit,
) = FrostModalFrame(title = title, onDismiss = onDismiss, kind = FrostModalKind.Menu, content = content)

/**
 * What the content of a modal may use. [columns] is 2 on a wide window: a group lays its items out in
 * pairs there. The first item to ask for it receives the initial focus, so a keyboard or a remote
 * starts on the first command rather than on ✕.
 */
class FrostModalScope internal constructor(
    val columns: Int,
    private val initialFocus: FocusRequester?,
) {
    private var focusOwner: String? = null

    /** Attaches the initial focus to the first item composed, and keeps it on that item afterwards. */
    internal fun initialFocusModifier(key: String): Modifier {
        if (initialFocus == null) return Modifier
        if (focusOwner == null) focusOwner = key
        return if (focusOwner == key) Modifier.focusRequester(initialFocus) else Modifier
    }
}

/** A titled group of items. The title is a heading, so TalkBack can jump between groups. */
@Composable
fun FrostModalScope.FrostModalGroup(
    title: String?,
    content: @Composable FrostModalScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
        if (title != null) {
            Text(
                title,
                modifier = Modifier
                    .padding(top = FrostSpacing.s)
                    .semantics { heading() },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ModalGrid(columns = columns, gap = FrostSpacing.s) { content() }
    }
}

/**
 * One command of a modal: a whole tile, one semantic node named by its label. A [danger] item takes
 * the error colour; the caller still confirms what it destroys.
 */
@Composable
fun FrostModalScope.FrostModalItem(
    label: String,
    onClick: () -> Unit,
    iconRes: Int? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val inner = frostInnerColors()
    val colors = if (danger) inner.copy(content = MaterialTheme.colorScheme.error) else inner
    FrostSurface(
        colors = colors,
        modifier = modifier
            .fillMaxWidth()
            .then(initialFocusModifier(label))
            .semantics(mergeDescendants = true) {},
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = label,
        enabled = enabled,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.l, vertical = FrostSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
        ) {
            if (iconRes != null) {
                Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(22.dp))
            }
            Text(
                label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (enabled) colors.content else colors.muted(),
            )
        }
    }
}

/**
 * The window itself, shared by every variant. [title] null leaves only ✕ in the header (a bare
 * confirmation). [autoFocusFirstItem] false lets a variant place the initial focus itself.
 */
@Composable
internal fun FrostModalFrame(
    title: String?,
    onDismiss: () -> Unit,
    kind: FrostModalKind,
    autoFocusFirstItem: Boolean = true,
    footer: (@Composable FrostModalScope.() -> Unit)? = null,
    content: @Composable FrostModalScope.() -> Unit,
) {
    // Read the app window before the dialog opens its own: the decision is about the app's window.
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val windowWidth = with(density) { window.width.toDp() }
    val windowHeight = with(density) { window.height.toDp() }
    val placement = frostModalPlacement(windowWidth, kind.alwaysCenter)
    val columns = if (placement == FrostModalPlacement.Center) frostModalColumns(windowWidth) else 1
    val initialFocus = remember { FocusRequester() }
    val scope = remember(columns) { FrostModalScope(columns, initialFocus.takeIf { autoFocusFirstItem }) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        // The platform dims behind a dialog by its theme's amount; the scrim below is ours, so the
        // window's own dim is switched off to keep one darkening, the same on every Android version.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.setDimAmount(0f) }

        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = FROST_MODAL_SCRIM_ALPHA))
                // A tap, not a clickable: the scrim must not become a TalkBack node of its own.
                .pointerInput(kind) {
                    detectTapGestures { if (kind.dismissOnScrimTap) onDismiss() }
                }
                .imePadding(),
            contentAlignment = if (placement == FrostModalPlacement.Bottom) Alignment.BottomCenter else Alignment.Center,
        ) {
            val visible = remember { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(
                visibleState = visible,
                enter = if (placement == FrostModalPlacement.Bottom) {
                    slideInVertically(tween(HOME_MOTION_STANDARD_MS)) { it } + fadeIn(tween(HOME_MOTION_STANDARD_MS))
                } else {
                    fadeIn(tween(HOME_MOTION_STANDARD_MS)) + scaleIn(tween(HOME_MOTION_STANDARD_MS), initialScale = 0.96f)
                },
            ) {
                ModalCard(
                    title = title,
                    onDismiss = onDismiss,
                    placement = placement,
                    maxHeight = windowHeight * FROST_MODAL_MAX_HEIGHT_FRACTION,
                    scope = scope,
                    footer = footer,
                    content = content,
                )
            }
        }
        if (autoFocusFirstItem) {
            LaunchedEffect(Unit) {
                // A modal may have no item at all (a QR code, a message): then there is nothing to focus.
                runCatching { initialFocus.requestFocus() }
            }
        }
    }
}

@Composable
private fun ModalCard(
    title: String?,
    onDismiss: () -> Unit,
    placement: FrostModalPlacement,
    maxHeight: Dp,
    scope: FrostModalScope,
    footer: (@Composable FrostModalScope.() -> Unit)?,
    content: @Composable FrostModalScope.() -> Unit,
) {
    val radius = FrostRadius.card
    val shape = if (placement == FrostModalPlacement.Bottom) {
        radius.copy(bottomEnd = ZeroCornerSize, bottomStart = ZeroCornerSize)
    } else {
        radius
    }
    val outer = if (placement == FrostModalPlacement.Bottom) {
        Modifier.widthIn(max = FROST_MODAL_MAX_WIDTH).fillMaxWidth()
    } else {
        Modifier.safeDrawingPadding().padding(FrostSpacing.l).widthIn(max = FROST_MODAL_MAX_WIDTH).fillMaxWidth()
    }
    FrostSurface(
        colors = frostPageColors(),
        modifier = outer
            .heightIn(max = maxHeight)
            // Taps inside the card are the card's: they must not reach the scrim and close it.
            .pointerInput(Unit) { detectTapGestures { } },
        shape = shape,
        elevation = FrostElevation.overlay,
    ) {
        Column(
            Modifier.then(
                if (placement == FrostModalPlacement.Bottom) Modifier.navigationBarsPadding() else Modifier
            )
        ) {
            ModalHeader(title = title, onDismiss = onDismiss)
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = FrostSpacing.xl, end = FrostSpacing.xl, bottom = FrostSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(FrostSpacing.m),
            ) {
                scope.content()
            }
            if (footer != null) {
                Box(Modifier.padding(start = FrostSpacing.xl, end = FrostSpacing.xl, bottom = FrostSpacing.l)) {
                    scope.footer()
                }
            }
        }
    }
}

@Composable
private fun ModalHeader(title: String?, onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = FrostSpacing.xl, end = FrostSpacing.s, top = FrostSpacing.s, bottom = FrostSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title != null) {
            Text(
                title,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(FrostSpacing.touchTarget)) {
            Icon(
                painterResource(R.drawable.ic_close_24dp),
                contentDescription = stringResource(R.string.action_close),
            )
        }
    }
}

/**
 * Items in [columns] equal columns; the items of one row take the height of the tallest, so a
 * two-line label does not leave its neighbour short. An odd last item keeps one column's width.
 */
@Composable
private fun ModalGrid(columns: Int, gap: Dp, content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val cellWidth = ((constraints.maxWidth - gapPx * (columns - 1)) / columns).coerceAtLeast(0)
        val rows = measurables.chunked(columns)
        val placed = rows.map { row ->
            val rowHeight = row.maxOf { it.minIntrinsicHeight(cellWidth) }
            row.map { it.measure(Constraints.fixed(cellWidth, rowHeight)) }
        }
        val height = placed.sumOf { row -> row.maxOf { it.height } } + gapPx * (placed.size - 1).coerceAtLeast(0)
        layout(constraints.maxWidth, height) {
            var y = 0
            placed.forEach { row ->
                row.forEachIndexed { index, placeable -> placeable.place(index * (cellWidth + gapPx), y) }
                y += row.maxOf { it.height } + gapPx
            }
        }
    }
}

/** Scrim strength: the page stays recognisable behind the window, as with Material's own scrim. */
private const val FROST_MODAL_SCRIM_ALPHA = 0.32f
