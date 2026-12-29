package pro.depworks.frostmost.ui.compose

import android.graphics.Bitmap
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
import pro.depworks.frostmost.R
import kotlin.math.roundToInt

/**
 * The one modal window of FrostMost: menus, choices, confirmations, input and QR codes all open in it
 * (design: docs/superpowers/specs/2026-12-22-frostmost-adaptive-ui-design.md §5).
 *
 * Below 600 dp of window width it is Material's bottom sheet, within reach of the thumb and closed by a swipe
 * down; from 600 dp it opens in the centre, where a sheet stretched across a tablet would put its items far
 * from each other. That one, and every window with a text field, is built on the stable [Dialog].
 *
 * [keepsInput] true while the window holds typed text: a tap on the scrim then does not close it, so a
 * stray tap does not throw the text away. ✕ and the system back still close it. [hasTextField] true for a
 * window that has a field even while the field is empty.
 *
 * [anchor], the bounds on the screen of the bar whose control opened the window, hangs the window under that bar:
 * the bar stays in sight, dimmed like the rest of the page. It is a window of its own, so nothing on the page moves for it.
 *
 * [branded] makes the window a page of the app itself, for its own menu: the chosen picture stands at the foot of it, the
 * mark stands beside the title, and there is neither a sheet for the content nor a handle above it.
 */
@Composable
fun FrostModal(
    title: String,
    onDismiss: () -> Unit,
    keepsInput: Boolean = false,
    hasTextField: Boolean = keepsInput,
    anchor: Rect? = null,
    branded: Boolean = false,
    content: @Composable FrostModalScope.() -> Unit,
) = FrostModalFrame(
    title = title,
    onDismiss = onDismiss,
    kind = if (anchor != null) FrostModalKind.Message else frostModalKind(keepsInput),
    hasTextField = hasTextField,
    anchor = anchor,
    branded = branded,
    content = content,
)

/** How many windows of the app are open. One that nobody asked for waits until there is none. */
internal val LocalFrostOpenWindows = staticCompositionLocalOf { mutableIntStateOf(0) }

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
    internal fun Modifier.initialFocus(key: String): Modifier {
        if (initialFocus == null) return this
        if (focusOwner == null) focusOwner = key
        return if (focusOwner == key) focusRequester(initialFocus) else this
    }
}

/** A titled group of items. The title is a heading, so TalkBack can jump between groups. */
@Composable
fun FrostModalScope.FrostModalGroup(
    title: String?,
    content: @Composable FrostModalScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
        if (title != null) FrostSectionTitle(title, Modifier.padding(top = FrostSpacing.s))
        FrostListGroup(columns = columns) { content() }
    }
}

/** One command of a modal: a [FrostListItem] that can take the initial focus of the window. */
@Composable
fun FrostModalScope.FrostModalItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    note: String? = null,
) = FrostListItem(
    title = label,
    onClick = onClick,
    modifier = modifier.initialFocus(label),
    note = note,
    danger = danger,
    enabled = enabled,
    leading = iconRes?.let { { ModalItemIcon(it, danger) } },
)

/** The icon of a command on a small plate, as the buttons of the home screen have theirs. */
@Composable
private fun ModalItemIcon(iconRes: Int, danger: Boolean) {
    val scheme = MaterialTheme.colorScheme
    FrostSurface(
        colors = if (danger) FrostSurfaceColors(scheme.errorContainer, scheme.onErrorContainer)
        else FrostSurfaceColors(scheme.primaryContainer, scheme.onPrimaryContainer),
        modifier = Modifier.size(MODAL_ICON_PLATE),
        shape = FrostRadius.chip,
    ) {
        Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.align(Alignment.Center).size(20.dp))
    }
}

private val MODAL_ICON_PLATE = 36.dp

/**
 * The window itself, shared by every variant. [title] null leaves only ✕ in the header (a bare
 * confirmation). [autoFocusFirstItem] false lets a variant place the initial focus itself.
 */
@Composable
internal fun FrostModalFrame(
    title: String?,
    onDismiss: () -> Unit,
    kind: FrostModalKind,
    hasTextField: Boolean = kind == FrostModalKind.Input,
    anchor: Rect? = null,
    branded: Boolean = false,
    autoFocusFirstItem: Boolean = true,
    footer: (@Composable FrostModalScope.() -> Unit)? = null,
    content: @Composable FrostModalScope.() -> Unit,
) {
    val windows = LocalFrostOpenWindows.current
    DisposableEffect(windows) {
        windows.intValue++
        onDispose { windows.intValue-- }
    }
    // Always wrapped, also over a neutral page: the page can take its colour while the window is open, and a new
    // place in the composition would throw away what was typed in it.
    val base = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    val colors = LocalFrostWindowColors.current ?: remember(base, dark) {
        frostNeutralWindowColors(base, if (dark) FROST_BRAND_DARK else FROST_BRAND_LIGHT, dark)
    }
    MaterialTheme(colorScheme = colors.scheme) {
        // Provided again: a window opened from this one must not tint the tinted scheme once more.
        CompositionLocalProvider(LocalFrostWindowColors provides colors, LocalFrostOnAccent provides colors.onAccent) {
            ThemedFrame(title, onDismiss, kind, hasTextField, anchor, branded, autoFocusFirstItem, footer, content, colors.head)
        }
    }
}

@Composable
private fun ThemedFrame(
    title: String?,
    onDismiss: () -> Unit,
    kind: FrostModalKind,
    hasTextField: Boolean,
    anchor: Rect?,
    branded: Boolean,
    autoFocusFirstItem: Boolean,
    footer: (@Composable FrostModalScope.() -> Unit)?,
    content: @Composable FrostModalScope.() -> Unit,
    head: FrostSurfaceColors,
) {
    // Read the app window before the dialog opens its own: the decision is about the app's window.
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val windowWidth = with(density) { window.width.toDp() }
    val tallest = with(density) { window.height.toDp() } * FROST_MODAL_MAX_HEIGHT_FRACTION
    val placement = if (anchor != null) FrostModalPlacement.Top else frostModalPlacement(windowWidth, kind.alwaysCenter)
    val columns = if (placement == FrostModalPlacement.Center) frostModalColumns(windowWidth) else 1
    val initialFocus = remember { FocusRequester() }
    val scope = remember(columns) { FrostModalScope(columns, initialFocus.takeIf { autoFocusFirstItem }) }
    val body: @Composable (pinChrome: Boolean, close: () -> Unit, modifier: Modifier) -> Unit = { pinChrome, close, modifier ->
        ModalBody(
            title, close, pinChrome, readable = kind == FrostModalKind.Message, branded,
            atBottom = placement == FrostModalPlacement.Bottom, scope, footer, content, modifier,
        )
        if (autoFocusFirstItem) {
            LaunchedEffect(Unit) {
                // A modal may have no item at all (a QR code): then there is nothing to focus.
                runCatching { initialFocus.requestFocus() }
            }
        }
    }

    if (frostModalIsSheet(placement, hasTextField)) {
        FrostSheet(onDismiss, head, hasHandle = !branded) { close ->
            val height = if (branded) Modifier.height(tallest) else Modifier.heightIn(max = tallest - SHEET_HANDLE_HEIGHT)
            body(frostModalPinsChrome(tallest), close, height)
        }
        return
    }

    val pageWindow = LocalActivity.current?.window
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
        SideEffect {
            dialogWindow?.setDimAmount(0f)
            // The top bar stays in sight under this window, so the clock above it must keep the colour the page chose.
            if (placement == FrostModalPlacement.Top && dialogWindow != null && pageWindow != null) {
                WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView).isAppearanceLightStatusBars =
                    WindowCompat.getInsetsController(pageWindow, pageWindow.decorView).isAppearanceLightStatusBars
            }
        }

        // The page and this window are two windows of Android; only the screen is common to them.
        var origin by remember { mutableStateOf(Offset.Zero) }
        val bar = anchor?.translate(-origin)
        val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = FROST_MODAL_SCRIM_ALPHA)
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { origin = it.positionOnScreen() }
                .background(scrim)
                // A tap, not a clickable: the scrim must not become a TalkBack node of its own.
                .pointerInput(kind) {
                    detectTapGestures { if (kind.dismissOnScrimTap) onDismiss() }
                }
                .imePadding(),
            contentAlignment = when (placement) {
                FrostModalPlacement.Bottom -> Alignment.BottomCenter
                FrostModalPlacement.Center -> Alignment.Center
                FrostModalPlacement.Top -> AbsoluteAlignment.TopLeft
            },
        ) {
            val visible = remember { MutableTransitionState(false).apply { targetState = true } }
            val time = HOME_MOTION_STANDARD_MS
            // The height left above the keyboard, not the window's: it decides whether the chrome stays pinned.
            val card: @Composable (Dp) -> Unit = { room ->
                AnimatedVisibility(
                    visibleState = visible,
                    enter = when (placement) {
                        FrostModalPlacement.Bottom -> slideInVertically(tween(time)) { it } + fadeIn(tween(time))
                        FrostModalPlacement.Center -> fadeIn(tween(time)) + scaleIn(tween(time), initialScale = 0.96f)
                        FrostModalPlacement.Top -> slideInVertically(tween(time)) { -it } + fadeIn(tween(time))
                    },
                ) {
                    val pinChrome = frostModalPinsChrome(room)
                    ModalCard(placement, tallest, pinChrome, head) { modifier -> body(pinChrome, onDismiss, modifier) }
                }
            }
            if (bar == null) {
                card(maxHeight)
            } else {
                val room = (maxHeight - with(density) { bar.bottom.toDp() }).coerceAtLeast(0.dp)
                // Clipped at the edge of the bar: the card comes out from under it.
                Box(
                    Modifier
                        .absoluteOffset { IntOffset(bar.left.roundToInt(), bar.bottom.roundToInt()) }
                        .size(with(density) { bar.width.toDp() }, room)
                        .clipToBounds(),
                    contentAlignment = Alignment.TopEnd,
                ) { card(room) }
            }
        }
    }
}

/**
 * Material's bottom sheet, the only use of it in the app.
 *
 * `ExperimentalMaterial3Api`: Material 3 1.5.0 has no stable component that a swipe down closes, and its types stay inside
 * this function. Remove the opt-in, and look at this function again, when the release notes of `material3` move
 * `ModalBottomSheet` and `rememberBottomSheetState` out of the experimental API.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FrostSheet(
    onDismiss: () -> Unit,
    head: FrostSurfaceColors,
    hasHandle: Boolean,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    val motion = rememberCoroutineScope()
    val state = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        // No half-open stop: a menu cut in the middle hides its last commands.
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        sheetMaxWidth = FROST_MODAL_MAX_WIDTH,
        shape = FrostRadius.card.copy(bottomEnd = ZeroCornerSize, bottomStart = ZeroCornerSize),
        containerColor = head.container,
        contentColor = head.content,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = FROST_MODAL_SCRIM_ALPHA),
        dragHandle = if (hasHandle) {
            { BottomSheetDefaults.DragHandle(color = head.content.copy(alpha = 0.7f)) }
        } else {
            null
        },
        // The page of the window pads itself, or the head would show again under the navigation bar.
        contentWindowInsets = { WindowInsets(0) },
    ) {
        content { motion.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
    }
}

/** The handle Material draws above the content of a sheet. */
private val SHEET_HANDLE_HEIGHT = 48.dp

/** The surface of a window that is not a sheet. */
@Composable
private fun ModalCard(
    placement: FrostModalPlacement,
    maxHeight: Dp,
    pinChrome: Boolean,
    head: FrostSurfaceColors,
    content: @Composable (Modifier) -> Unit,
) {
    val bottom = placement == FrostModalPlacement.Bottom
    val outer = when (placement) {
        FrostModalPlacement.Bottom -> Modifier
        // With little height left the outer margin goes first: the content needs every dp of it.
        FrostModalPlacement.Center -> Modifier.safeDrawingPadding().padding(if (pinChrome) FrostSpacing.l else 0.dp)
        FrostModalPlacement.Top -> Modifier.navigationBarsPadding()
            .padding(start = FrostSpacing.screenH, end = FrostSpacing.screenH, bottom = if (pinChrome) FrostSpacing.l else 0.dp)
    }
    FrostSurface(
        colors = head,
        modifier = outer
            .widthIn(max = FROST_MODAL_MAX_WIDTH)
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            // Taps inside the card are the card's: they must not reach the scrim and close it.
            .pointerInput(Unit) { detectTapGestures { } },
        shape = if (bottom) FrostRadius.card.copy(bottomEnd = ZeroCornerSize, bottomStart = ZeroCornerSize) else FrostRadius.card,
        elevation = FrostElevation.overlay,
    ) { content(Modifier) }
}

/**
 * The head, the content and the buttons of any window: the page with the content lies over the head like a sheet of its
 * own. A [readable] one holds a text, which the arrow keys scroll. [atBottom] the page reaches under the navigation bar.
 */
@Composable
private fun ModalBody(
    title: String?,
    onClose: () -> Unit,
    pinChrome: Boolean,
    readable: Boolean,
    branded: Boolean,
    atBottom: Boolean,
    scope: FrostModalScope,
    footer: (@Composable FrostModalScope.() -> Unit)?,
    content: @Composable FrostModalScope.() -> Unit,
    modifier: Modifier,
) {
    val scroll = rememberScrollState()
    val reading = if (readable) with(scope) { Modifier.initialFocus(READABLE_TEXT) }.scrolledByKeys(scroll) else Modifier
    val body: @Composable (Modifier) -> Unit = {
        Column(
            it.padding(start = FrostSpacing.xl, end = FrostSpacing.xl, top = FrostSpacing.l, bottom = FrostSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.m),
        ) {
            scope.content()
        }
    }
    val buttons: @Composable () -> Unit = {
        if (footer != null) {
            Box(Modifier.padding(start = FrostSpacing.xl, end = FrostSpacing.xl, bottom = FrostSpacing.l)) {
                scope.footer()
            }
        }
    }
    val page: @Composable (Modifier, @Composable ColumnScope.() -> Unit) -> Unit = { place, inside ->
        if (branded) Column(place.fillMaxWidth().then(if (atBottom) Modifier.navigationBarsPadding() else Modifier), content = inside)
        else FrostSurface(
            colors = frostPageColors(),
            modifier = place.fillMaxWidth(),
            shape = FrostRadius.card.copy(bottomEnd = ZeroCornerSize, bottomStart = ZeroCornerSize),
        ) { Column(if (atBottom) Modifier.navigationBarsPadding() else Modifier, content = inside) }
    }
    val window = if (branded) modifier.frostBackdrop(FrostBackdropPlace.Foot) else modifier
    if (pinChrome) {
        Column(window) {
            ModalHeader(title, branded, onClose)
            page(Modifier.weight(1f, fill = false)) {
                body(Modifier.weight(1f, fill = false).then(reading).verticalScroll(scroll))
                buttons()
            }
        }
    } else {
        // Too little height for a pinned header and button row: everything scrolls as one, so the
        // first and the last field stay reachable above the keyboard.
        Column(window.then(reading).verticalScroll(scroll)) {
            ModalHeader(title, branded, onClose)
            page(Modifier) {
                body(Modifier)
                buttons()
            }
        }
    }
}

/** The key of the text of a [FrostModalKind.Message] window among the items that ask for the initial focus. */
private const val READABLE_TEXT = "text"

/** The part of the visible text one key press moves by. */
private const val KEY_SCROLL_STEP = 0.6f

/** A remote cannot drag: the up and down keys scroll the text, and leave it for the next control at its ends. */
@Composable
private fun Modifier.scrolledByKeys(state: ScrollState): Modifier {
    val motion = rememberCoroutineScope()
    return onKeyEvent {
        val step = when (it.key) {
            Key.DirectionDown -> KEY_SCROLL_STEP
            Key.DirectionUp -> -KEY_SCROLL_STEP
            else -> return@onKeyEvent false
        }
        if (!(if (step > 0) state.canScrollForward else state.canScrollBackward)) return@onKeyEvent false
        if (it.type == KeyEventType.KeyDown) motion.launch { state.animateScrollBy(state.viewportSize * step) }
        true
    }.focusable()
}

@Composable
private fun ModalHeader(title: String?, branded: Boolean, onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (branded) Modifier.padding(top = FrostSpacing.m) else Modifier.frostBackdrop(FrostBackdropPlace.Head))
            .padding(start = FrostSpacing.xl, end = FrostSpacing.s, top = FrostSpacing.s, bottom = FrostSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
    ) {
        if (branded) FrostMedallion()
        if (title != null) {
            Text(
                title,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = with(MaterialTheme.typography) { if (branded) headlineSmall else titleLarge }.copy(fontWeight = FontWeight.Bold),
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

/** Scrim strength: the page stays recognisable behind the window, as with Material's own scrim. */
private const val FROST_MODAL_SCRIM_ALPHA = 0.32f

/** One field of [FrostInputModal]. */
data class InputField(
    val label: String,
    val value: String,
    val keyboardType: KeyboardType = KeyboardType.Text,
    /** Masked until the user asks to see it. */
    val isSecret: Boolean = false,
)

/**
 * A question about one thing, always in the centre. [itemName] names what the answer acts on, on a
 * line of its own. The initial focus is on "Cancel" when there is one, so an accidental Enter or a
 * remote's centre key never confirms a deletion.
 */
@Composable
fun FrostConfirmModal(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    confirmLabel: String = stringResource(R.string.action_ok),
    dismissLabel: String? = stringResource(R.string.action_cancel),
    danger: Boolean = false,
    itemName: String? = null,
) {
    val confirmFocus = remember { FocusRequester() }
    val dismissFocus = remember { FocusRequester() }
    FrostModalFrame(
        title = title,
        onDismiss = onDismiss,
        kind = FrostModalKind.Confirm,
        autoFocusFirstItem = false,
        footer = {
            ModalButtonRow {
                if (dismissLabel != null) {
                    FrostTextButton(
                        label = dismissLabel,
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(dismissFocus),
                    )
                }
                ConfirmAction(
                    label = confirmLabel,
                    danger = danger,
                    onClick = { onConfirm(); onDismiss() },
                    modifier = Modifier.focusRequester(confirmFocus),
                )
            }
            LaunchedEffect(dismissLabel) {
                if (dismissLabel != null) dismissFocus.requestFocus() else confirmFocus.requestFocus()
            }
        },
    ) {
        Text(
            message,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = frostPageColors().muted(),
        )
        if (!itemName.isNullOrBlank()) {
            Text(itemName, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** [FrostConfirmModal] for a deletion: the verb is "Delete" and the action carries the error tone. */
@Composable
fun FrostDeleteConfirmModal(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    itemName: String? = null,
) = FrostConfirmModal(
    message = message,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    confirmLabel = stringResource(R.string.action_delete),
    danger = true,
    itemName = itemName,
)

/**
 * A short form in a modal. The scrim does not close it: the text typed so far is not saved yet.
 * The first field takes the focus when the window opens. The fields scroll and rise above the
 * keyboard; the buttons stay pinned under them while there is room. The caller
 * closes the window in [onConfirm], as it decides whether the value is accepted.
 */
@Composable
fun FrostInputModal(
    title: String,
    fields: List<InputField>,
    onFieldChange: (Int, String) -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstField = remember { FocusRequester() }
    FrostModalFrame(
        title = title,
        onDismiss = onDismiss,
        kind = FrostModalKind.Input,
        autoFocusFirstItem = false,
        footer = {
            ModalButtonRow {
                FrostTextButton(label = stringResource(R.string.action_cancel), onClick = onDismiss)
                FrostPrimaryButton(label = confirmLabel, onClick = onConfirm)
            }
        },
    ) {
        fields.forEachIndexed { index, field ->
            var revealed by rememberSaveable { mutableStateOf(false) }
            val masked = field.isSecret && !revealed
            FrostTextField(
                value = field.value,
                onValueChange = { onFieldChange(index, it) },
                label = field.label,
                modifier = if (index == 0) Modifier.focusRequester(firstField) else Modifier,
                singleLine = field.isSecret,
                maxLines = if (field.isSecret) 1 else 5,
                visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (field.isSecret) KeyboardType.Password else field.keyboardType,
                ),
                trailingIcon = if (field.isSecret) {
                    {
                        IconButton(onClick = { revealed = !revealed }) {
                            Icon(
                                painterResource(
                                    if (masked) R.drawable.ic_visibility_24dp else R.drawable.ic_visibility_off_24dp
                                ),
                                contentDescription = stringResource(
                                    if (masked) R.string.acc_show_value else R.string.acc_hide_value
                                ),
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }
        // A form starts in its first field, for touch, keyboard and remote alike.
        if (fields.isNotEmpty()) LaunchedEffect(Unit) { firstField.requestFocus() }
    }
}

/**
 * One of a set, as a radio list. Choosing an option closes the window. An option for which
 * [optionEnabled] is false is shown and announced but cannot be chosen; it keeps its mark when it is
 * the current state (the home screen's "own rules"). [footer] adds commands under the list.
 */
@Composable
fun <T> FrostChoiceModal(
    title: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    selected: T?,
    onSelected: (T) -> Unit,
    onDismiss: () -> Unit,
    /** A second line that says what the option means. */
    optionNote: @Composable (T) -> String? = { null },
    /** A small decorative preview at the end of the option. */
    optionPicture: (@Composable (T) -> Unit)? = null,
    optionEnabled: (T) -> Boolean = { true },
    /** The [footer] has a text field, and [keepsInput] while it holds text that is not saved; see [FrostModal]. */
    hasTextField: Boolean = false,
    keepsInput: Boolean = false,
    footer: (@Composable FrostModalScope.() -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    val focusIndex = choiceFocusIndex(options, selected, optionEnabled)
    FrostModalFrame(
        title = title,
        onDismiss = onDismiss,
        kind = if (keepsInput) FrostModalKind.Input else FrostModalKind.Choice,
        hasTextField = hasTextField,
        autoFocusFirstItem = false,
    ) {
        FrostListGroup {
            options.forEachIndexed { index, option ->
                val enabled = optionEnabled(option)
                FrostListItem(
                    title = optionLabel(option),
                    note = optionNote(option),
                    selected = option == selected,
                    enabled = enabled,
                    onClick = { onSelected(option); onDismiss() },
                    modifier = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
                    leading = {
                        RadioButton(
                            selected = option == selected,
                            onClick = null,
                            enabled = enabled,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                                unselectedColor = MaterialTheme.colorScheme.outline,
                            ),
                        )
                    },
                    trailing = optionPicture?.let { picture -> { picture(option) } },
                )
            }
        }
        if (footer != null) footer()
        if (focusIndex >= 0) {
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }
}

/** Read-only selections stay checked. The remote starts on the first actionable option instead. */
internal fun <T> choiceFocusIndex(
    options: List<T>,
    selected: T?,
    optionEnabled: (T) -> Boolean = { true },
): Int {
    val current = options.indexOfFirst { it == selected && optionEnabled(it) }
    return if (current >= 0) current else options.indexOfFirst(optionEnabled)
}

/** A QR code to scan from another device. */
@Composable
fun FrostQrModal(bitmap: Bitmap?, onDismiss: () -> Unit) {
    if (bitmap == null) return
    FrostModalFrame(
        title = stringResource(R.string.acc_qr_code),
        onDismiss = onDismiss,
        kind = FrostModalKind.Qr,
        autoFocusFirstItem = false,
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.acc_qr_code),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(FrostRadius.inner),
        )
    }
}

/** The buttons under a confirmation or a form, at the end of the row as Android places them. */
@Composable
private fun ModalButtonRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/**
 * The confirming button. A deletion must not look like "OK": it is a text action in the error tone
 * with the trash glyph, not the lifted primary button.
 */
@Composable
private fun ConfirmAction(label: String, danger: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (!danger) {
        FrostPrimaryButton(label = label, onClick = onClick, modifier = modifier)
        return
    }
    val error = MaterialTheme.colorScheme.error
    Row(
        modifier
            .heightIn(min = FrostSpacing.touchTarget)
            .clip(FrostRadius.tile)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = FrostSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
    ) {
        Icon(
            painterResource(R.drawable.ic_delete_24dp),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = error,
        )
        Text(label, style = MaterialTheme.typography.labelLarge, color = error, maxLines = 1)
    }
}

/**
 * A plain list of commands from one enum, one group without a title: the ⋯ menus of the secondary
 * screens. Choosing closes the window first, then acts, as an action may leave the screen.
 * [note] is one line above the commands: what choosing any of them means.
 */
@Composable
fun <T> FrostActionModal(
    title: String,
    actions: List<T>,
    labelRes: (T) -> Int,
    onSelected: (T) -> Unit,
    onDismiss: () -> Unit,
    danger: (T) -> Boolean = { false },
    note: String? = null,
) {
    FrostModal(title = title, onDismiss = onDismiss) {
        if (note != null) {
            Text(
                note,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = frostPageColors().muted(),
            )
        }
        FrostModalGroup(title = null) {
            actions.forEach { action ->
                FrostModalItem(
                    label = stringResource(labelRes(action)),
                    danger = danger(action),
                    onClick = {
                        onDismiss()
                        onSelected(action)
                    },
                )
            }
        }
    }
}
