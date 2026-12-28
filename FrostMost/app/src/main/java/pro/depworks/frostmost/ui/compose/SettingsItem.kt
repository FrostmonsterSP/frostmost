package pro.depworks.frostmost.ui.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R

/**
 * The settings rows of FrostMost.
 *
 * Every piece of a settings screen lives here for one reason: the old switch was `SwitchDefaults.colors` with only the *checked* colours configured.
 * That single omission is what produced an invisible control — the unchecked track stayed at
 * surfaceContainerHighest (#E8E5E8, 1.19:1 against the page) and the disabled variant dimmed to the
 * same tone, i.e. "чёрное на чёрном". Both are fixed below, in one place, for both themes.
 *
 * Structure: a [FrostListGroup] groups the rows, and every row here is a [FrostListItem]; what this
 * file adds is the window a row opens and the switch it shows.
 *
 * Colour comes only from `MaterialTheme.colorScheme` / [FrostSurfaceColors], spacing only from
 * [FrostSpacing], radii only from [FrostRadius].
 */

// ---------- switch ----------

/**
 * The one switch visual of the app.
 *
 * Checked, unchecked, disabled-checked and disabled-unchecked are all set explicitly, because a
 * state left to the defaults is a state nobody measured. Each track is a step of the surface scale
 * that the row's own card tone cannot hide:
 *
 * - on — `primary` track with an `onPrimary` thumb: the action colour of the scheme, 6.4:1 (light)
 *   and 7.6:1 (dark) between thumb and track;
 * - off — `surfaceContainerHighest` track with a 1 dp `outline` border and an `onSurfaceVariant`
 *   thumb, so "off" reads as a control at rest rather than as a hole;
 * - disabled — `surfaceContainerHigh` track, `outline` thumb and `outline` border, which keeps a
 *   visible edge where the old dimmed switch lost its shape entirely.
 *
 * The palette does not branch on `enabled`: Material picks the `disabled*` roles itself, and a
 * palette that also branched would have to be kept in sync with that choice by hand.
 *
 * Those `*BorderColor` roles stay on purpose. Every other block in the app separates by tone alone;
 * a control does not, because an unchecked switch with no edge is a hole in its card (WCAG 1.4.11),
 * and an unchecked/disabled switch has no other mark of its state.
 */
@Composable
fun frostSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    checkedBorderColor = MaterialTheme.colorScheme.primary,
    checkedIconColor = MaterialTheme.colorScheme.onPrimary,
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
    uncheckedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    // A disabled row must still show *which* state it holds, so the tones stay apart instead of
    // collapsing into one grey.
    disabledCheckedThumbColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    disabledCheckedTrackColor = MaterialTheme.colorScheme.outline,
    disabledCheckedBorderColor = MaterialTheme.colorScheme.outline,
    disabledCheckedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledUncheckedThumbColor = MaterialTheme.colorScheme.outline,
    disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    disabledUncheckedBorderColor = MaterialTheme.colorScheme.outline,
    disabledUncheckedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

// ---------- surfaces ----------

/**
 * Section header: a [FrostSectionTitle] with the air a settings group needs above its card.
 *
 * Sticky Material labels sat inside the list; here the header belongs to the group, so it repeats
 * when the group is collapsed and the user can always see what the open card is about.
 */
@Composable
fun PreferenceGroupHeader(title: String, modifier: Modifier = Modifier) {
    FrostSectionTitle(
        text = title,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = FrostSpacing.l, bottom = FrostSpacing.s),
    )
}

/**
 * The header of a collapsible group. The whole header is one activation: it opens or closes the
 * card below, and it carries that state so a screen reader announces "expanded" and a keyboard can
 * fold the section with Enter.
 */
@Composable
fun CollapsiblePreferenceGroupHeader(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val toggleLabel = stringResource(
        if (expanded) R.string.settings_section_collapse else R.string.settings_section_expand
    )
    val expansion = stringResource(
        if (expanded) R.string.home_section_expanded else R.string.home_section_collapsed
    )
    val turn by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = homeMotionSpringSpec(),
        label = "settingsSectionChevron",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FrostSpacing.touchTarget)
            .clip(FrostRadius.tile)
            .clickable(
                onClickLabel = toggleLabel,
                role = Role.Button,
                onClick = { onExpandedChange(!expanded) },
            )
            .padding(
                start = FrostSpacing.xs,
                end = FrostSpacing.xs,
                top = FrostSpacing.l,
                bottom = FrostSpacing.s,
            )
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = expansion
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_expand_more_24dp),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(20.dp)
                .rotate(turn),
        )
    }
}

// ---------- rows ----------

/**
 * A row that opens an input dialog. The description shows the current value, or a mask for a
 * secret, so the row states what it holds without opening it.
 */
@Composable
fun SettingsEditItem(
    icon: Painter? = null,
    title: String,
    value: String,
    onValueChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    keyboardNumber: Boolean = false
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val description = if (isPassword) {
        if (value.isEmpty()) null else PASSWORD_MASK
    } else {
        value.ifEmpty { null }
    }

    FrostListItem(
        icon = icon,
        title = title,
        note = description,
        enabled = enabled,
        onClick = { showDialog = true },
        modifier = modifier
    )

    if (showDialog) {
        // The dialog keeps its own state; the stored value is only read here, never written by the
        // composable: the write goes through the MMKV-backed state the caller passes in. Typed text
        // survives recreation, except a secret: it is never put into the saved instance state.
        var text by if (isPassword) remember { mutableStateOf(value) } else rememberSaveable { mutableStateOf(value) }
        FrostInputModal(
            title = title,
            fields = listOf(
                InputField(
                    label = title,
                    value = text,
                    keyboardType = if (keyboardNumber) KeyboardType.Number else KeyboardType.Text,
                    isSecret = isPassword,
                )
            ),
            onFieldChange = { _, v -> text = v },
            confirmLabel = stringResource(R.string.action_ok),
            onConfirm = { showDialog = false; onValueChanged(text) },
            onDismiss = { showDialog = false }
        )
    }
}

/**
 * A row that picks one of a fixed set. The current choice is the description, and the row opens the
 * single choice in [FrostChoiceModal].
 */
@Composable
fun SettingsListItem(
    icon: Painter? = null,
    title: String,
    entries: List<String>,
    values: List<String>,
    selectedValue: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val options = entries.zip(values)
    val selectedOption = options.find { it.second == selectedValue } ?: options.firstOrNull()
    val summary = selectedOption?.first.orEmpty()

    FrostListItem(
        icon = icon,
        title = title,
        note = summary.ifEmpty { null },
        enabled = enabled,
        onClick = { showDialog = true },
        modifier = modifier
    )

    if (showDialog) {
        FrostChoiceModal(
            title = title,
            options = options,
            optionLabel = { it.first },
            selected = selectedOption,
            onSelected = { option -> onSelected(option.second) },
            onDismiss = { showDialog = false },
        )
    }
}

/** A row that only navigates or runs an action. */
@Composable
fun SettingsMenuItem(
    icon: Painter? = null,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    FrostListItem(
        icon = icon,
        title = title,
        note = subtitle,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier
    )
}

/**
 * A row with a switch.
 *
 * The switch is drawn, never owned: `onCheckedChange` is null so the component contributes no
 * second focus target, and the row carries `Role.Switch` and its state. The one activation
 * path calls [onCheckedChange] with the flipped value.
 */
@Composable
fun SettingsSwitchItem(
    icon: Painter? = null,
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** The row stands on the card of a form, which pads its content itself. */
    inForm: Boolean = false,
) {
    FrostListItem(
        icon = icon,
        title = title,
        note = summary,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        checked = checked,
        inForm = inForm,
        trailing = {
            FrostSwitch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = null,
            )
        }
    )
}

/**
 * A bare switch for a row that draws its own layout.
 *
 * `onCheckedChange` here is real: use this only when the switch is the row's single control and the
 * surrounding row sets `mergeDescendants = true` so the pair stays one focus target.
 */
@Composable
fun FrostSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onCheckedChange: ((Boolean) -> Unit)?,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = frostSwitchColors(),
    )
}

/** Placeholder shown instead of a stored secret. */
private const val PASSWORD_MASK = "••••••"
