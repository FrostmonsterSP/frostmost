package pro.depworks.frostmost.ui.compose

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R

/**
 * The field set every server editor is built from.
 *
 * What changed in the FrostMost rebuild and why:
 * - the field is Material's filled `TextField`, see [FrostTextField]: the corner is [FrostRadius.tile] (a field is the same "tile" weight as a button),
 *   the side padding is zero because the surrounding [FrostFormSection] card owns the outer
 *   rhythm, and the field is a filled block instead of an outlined one — see [frostFieldColors].
 * - errors are announced through `Modifier.semantics { error(...) }` as well as drawn, so a
 *   screen-reader user hears that the field is required and invalid rather than only seeing red.
 * - the label is passed to `TextField.label`, so it stays reachable for TalkBack, and it
 *   is also the field's own accessibility name.
 *
 * A field separates from its card by fill, not by a decorative line.
 *
 * The idle field is `surfaceContainerHigh` on the `surface` card, so it reads as a well cut into the
 * plate (a real tone step in both themes, measured 1.18:1 light / 1.15:1 dark). A border is drawn
 * only where it *carries state*: `primary` while focused and `error` while invalid, both of which
 * are also marked by the label and the supporting text. The idle and disabled outlines are
 * transparent for that reason — an outline that says nothing but "there is a box here" is exactly
 * the decoration this pass removes. The focused fill goes one step lighter than the idle one so the
 * field the keyboard is typing into is the one that stands out.
 */
@Composable
private fun frostFieldColors(): androidx.compose.material3.TextFieldColors =
    TextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        // The bottom indicator does not follow the rounded corner; FrostTextField outlines the
        // focused and the invalid state instead.
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        errorLabelColor = MaterialTheme.colorScheme.error,
        errorTextColor = MaterialTheme.colorScheme.onSurface,
        errorContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        errorSupportingTextColor = MaterialTheme.colorScheme.error,
        cursorColor = MaterialTheme.colorScheme.primary,
        errorCursorColor = MaterialTheme.colorScheme.error,
        selectionColors = TextSelectionColors(
            handleColor = MaterialTheme.colorScheme.primary,
            backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
        )
    )

/**
 * The one text field of the app: a filled block with the label inside it.
 *
 * It used to be an `OutlinedTextField` with a fill. That component cuts a gap into its outline for
 * the raised label, and with no outline to cut the gap showed as a rectangle of the page in the
 * corner of the field, while a two-line label covered the value. The filled field reserves the
 * label's height. The outline is drawn here and only while it carries a state.
 *
 * [modifier] belongs to the input itself, so a menu anchor or a focus listener can be attached. [action] is the button
 * this very text is for; it stands on the line of the field, and the [supportingText] goes under both.
 */
@Composable
internal fun FrostTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    placeholder: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else 5,
    trailingIcon: (@Composable () -> Unit)? = null,
    action: FrostFieldAction? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val outline = when {
        isError -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val input: @Composable (Modifier) -> Unit = { place ->
        TextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it) } },
            isError = isError,
            singleLine = singleLine,
            maxLines = maxLines,
            enabled = enabled,
            readOnly = readOnly,
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            interactionSource = interactionSource,
            shape = FrostRadius.tile,
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = frostFieldColors(),
            modifier = place
                .then(modifier)
                .fillMaxWidth()
                .border(if (focused) 2.dp else 1.dp, outline, FrostRadius.tile)
                .semantics { if (isError) error(supportingText ?: label) },
        )
    }
    Column(Modifier.fillMaxWidth()) {
        if (action == null) input(Modifier) else FrostFieldRow(action, input)
        if (supportingText != null) {
            Text(
                supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = FrostSpacing.l, end = FrostSpacing.l, top = FrostSpacing.xs),
            )
        }
    }
}

/**
 * The button that belongs to the text of a field. [isPrimary] is for the one filled action of a screen or a window. With
 * [iconOnly] the [label] is only spoken, even where the line has room for it.
 */
internal class FrostFieldAction(
    val label: String,
    @param:DrawableRes val iconRes: Int,
    val enabled: Boolean = true,
    val isPrimary: Boolean = false,
    val iconOnly: Boolean = false,
    val onClick: () -> Unit,
)

/** The most of the line a labelled button may take. Above it the button is its icon, so the text keeps its room. */
private const val FIELD_ACTION_SHARE = 0.4f

/** The height of a field with one line of text, which is also the least width of its button. */
private val FieldLineHeight = 56.dp

/** [field] and its button on one line and of one height, whatever the width, the text and its size. */
@Composable
private fun FrostFieldRow(action: FrostFieldAction, field: @Composable (Modifier) -> Unit) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val labelled = remember(action.label, style, density, maxWidth) {
            val text = with(density) { (measurer.measure(action.label, style, softWrap = false, maxLines = 1).size.width + 1).toDp() }
            text + FrostSpacing.l * 2 <= maxWidth * FIELD_ACTION_SHARE
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
            field(Modifier.weight(1f))
            FrostSurface(
                colors = if (action.isPrimary) frostActionColors(action.enabled) else frostSecondaryActionColors(action.enabled),
                modifier = Modifier.fillMaxHeight().widthIn(min = FieldLineHeight),
                shape = FrostRadius.tile,
                elevation = 0.dp,
                onClick = action.onClick,
                onClickLabel = action.label,
                enabled = action.enabled,
            ) {
                if (labelled && !action.iconOnly) {
                    Text(action.label, Modifier.align(Alignment.Center).padding(horizontal = FrostSpacing.l), style = style, maxLines = 1)
                } else {
                    Icon(painterResource(action.iconRes), contentDescription = action.label, modifier = Modifier.align(Alignment.Center))
                }
            }
        }
    }
}

@Composable
internal fun FormTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    placeholder: String? = null,
    maxLines: Int = 5,
    isError: Boolean = false,
    supportingText: String? = null,
    action: FrostFieldAction? = null,
) {
    Box(modifier.padding(vertical = FrostSpacing.xs)) {
        FrostTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            placeholder = placeholder,
            isError = isError,
            supportingText = supportingText,
            maxLines = maxLines,
            enabled = enabled,
            action = action,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        )
    }
}

/**
 * A field whose value comes from a list. The list opens in [FrostChoiceModal] rather than in a menu
 * hanging off the field (design §5.1: no drop-down menus).
 *
 * Read-only ([editable] false): the whole field is one button that opens the list; touch, Enter, the
 * remote's centre key and TalkBack all do the same, and focus alone opens nothing. Editable: the
 * text is typed as before and a separate "choose from list" button at the end opens the list, so
 * the two actions are two nodes with their own names.
 */
@Composable
fun FormDropdownField(
    label: String,
    value: String,
    options: List<String>,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
    enabled: Boolean = true,
    placeholder: String? = null,
    supportingText: String? = null,
    optionLabel: (String) -> String = { it },
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val chooseLabel = stringResource(R.string.form_choose_from_list)
    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = FrostSpacing.xs)
    ) {
        FrostTextField(
            value = optionLabel(value),
            onValueChange = { if (editable) onValueChange(it) },
            readOnly = !editable,
            enabled = enabled,
            label = label,
            placeholder = placeholder,
            supportingText = supportingText,
            trailingIcon = {
                if (editable) {
                    IconButton(onClick = { choosing = true }, enabled = enabled) {
                        Icon(painterResource(R.drawable.ic_expand_more_24dp), contentDescription = chooseLabel)
                    }
                } else {
                    Icon(painterResource(R.drawable.ic_expand_more_24dp), contentDescription = null)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (editable) Modifier
                    // The read-only text is not a target of its own: the cover below is the field's one node.
                    else Modifier.clearAndSetSemantics {}.focusProperties { canFocus = false }
                ),
        )
        if (!editable) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(FrostRadius.tile)
                    .clickable(enabled = enabled, role = Role.Button, onClickLabel = chooseLabel) { choosing = true }
                    .semantics {
                        contentDescription = label
                        stateDescription = optionLabel(value)
                    }
            )
        }
    }
    if (choosing) {
        FrostChoiceModal(
            title = label,
            options = options,
            optionLabel = { optionLabel(it) },
            selected = formChoiceSelected(options, value),
            onSelected = onValueChange,
            onDismiss = { choosing = false },
        )
    }
}

/** The option a form value matches, or null for a value typed by hand that the list does not hold. */
internal fun formChoiceSelected(options: List<String>, value: String): String? = value.takeIf { it in options }
