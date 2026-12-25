package pro.depworks.frostmost.ui.compose

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
 *
 * [keepsInput] true for a window with a text field: a tap on the scrim then does not close it, so a
 * stray tap does not throw away what was typed. ✕ and the system back still close it.
 */
@Composable
fun FrostModal(
    title: String,
    onDismiss: () -> Unit,
    keepsInput: Boolean = false,
    content: @Composable FrostModalScope.() -> Unit,
) = FrostModalFrame(title = title, onDismiss = onDismiss, kind = frostModalKind(keepsInput), content = content)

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
 * the error colour; the caller still confirms what it destroys. [note] is a second line read together
 * with the label, for instance why the item is not [enabled].
 */
@Composable
fun FrostModalScope.FrostModalItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    note: String? = null,
) {
    val inner = frostInnerColors()
    val colors = if (danger) inner.copy(content = MaterialTheme.colorScheme.error) else inner
    FrostSurface(
        colors = colors,
        modifier = modifier
            .fillMaxWidth()
            .initialFocus(label)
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
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (enabled) colors.content else colors.muted(),
                )
                if (note != null) {
                    Text(note, style = MaterialTheme.typography.bodySmall, color = colors.muted())
                }
            }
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

        BoxWithConstraints(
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
            // The height left above the keyboard, not the window's: it decides whether the chrome stays pinned.
            val pinChrome = frostModalPinsChrome(maxHeight)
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
                    pinChrome = pinChrome,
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
    pinChrome: Boolean,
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
        // With little height left the outer margin goes first: the content needs every dp of it.
        Modifier.safeDrawingPadding().padding(if (pinChrome) FrostSpacing.l else 0.dp)
            .widthIn(max = FROST_MODAL_MAX_WIDTH).fillMaxWidth()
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
        val base = if (placement == FrostModalPlacement.Bottom) Modifier.navigationBarsPadding() else Modifier
        val body: @Composable (Modifier) -> Unit = { modifier ->
            Column(
                modifier.padding(start = FrostSpacing.xl, end = FrostSpacing.xl, bottom = FrostSpacing.xl),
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
        if (pinChrome) {
            Column(base) {
                ModalHeader(title = title, onDismiss = onDismiss)
                body(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
                buttons()
            }
        } else {
            // Too little height for a pinned header and button row: everything scrolls as one, so the
            // first and the last field stay reachable above the keyboard.
            Column(base.verticalScroll(rememberScrollState())) {
                ModalHeader(title = title, onDismiss = onDismiss)
                body(Modifier)
                buttons()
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
    optionPicture: @Composable (T) -> Unit = {},
    optionEnabled: (T) -> Boolean = { true },
    footer: (@Composable FrostModalScope.() -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    val focusIndex = choiceFocusIndex(options, selected, optionEnabled)
    FrostModalFrame(
        title = title,
        onDismiss = onDismiss,
        kind = FrostModalKind.Choice,
        autoFocusFirstItem = false,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs)) {
            options.forEachIndexed { index, option ->
                ChoiceRow(
                    label = optionLabel(option),
                    note = optionNote(option),
                    picture = { optionPicture(option) },
                    selected = option == selected,
                    enabled = optionEnabled(option),
                    onClick = { onSelected(option); onDismiss() },
                    modifier = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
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

@Composable
private fun ChoiceRow(
    label: String,
    note: String?,
    picture: @Composable () -> Unit,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = frostInnerColors()
    FrostSurface(
        colors = colors,
        // The tile clips the ripple of its own selection; the radio is decorative, so the row is one node.
        modifier = modifier
            .fillMaxWidth()
            .clip(FrostRadius.tile)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        shape = FrostRadius.tile,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.m, vertical = FrostSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.outline,
                ),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) colors.content else colors.muted(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = colors.muted())
            }
            picture()
        }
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
