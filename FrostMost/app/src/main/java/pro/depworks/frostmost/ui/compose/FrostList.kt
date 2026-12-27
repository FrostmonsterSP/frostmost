package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * The one list of FrostMost: the menu, the settings, the choices, the commands of a window and the servers. The rows
 * are Material 3's own segmented list items; this file only gives them the colours and corners of the app.
 */

/**
 * Rows of one topic as one card. The group clips its rows to the corners of a card, so a row does not have to know its
 * place in it, and shows the raised tone in the gaps between them.
 *
 * With two [columns] the rows of one line take the height of the tallest, and an odd last row fills its line.
 */
@Composable
fun FrostListGroup(
    modifier: Modifier = Modifier,
    columns: Int = 1,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier.fillMaxWidth().frostListPlate()) { measurables, constraints ->
        val gap = ListItemDefaults.SegmentedGap.roundToPx()
        val cell = ((constraints.maxWidth - gap * (columns - 1)) / columns).coerceAtLeast(0)
        val spans = frostGridSpans(measurables.size, columns)
        val lines = measurables.indices.chunked(columns).map { line ->
            val widths = line.map { cell * spans[it] + gap * (spans[it] - 1) }
            if (line.size == 1) {
                listOf(measurables[line[0]].measure(Constraints.fixedWidth(widths[0])))
            } else {
                val height = line.indices.maxOf { measurables[line[it]].minIntrinsicHeight(widths[it]) }
                line.indices.map { measurables[line[it]].measure(Constraints.fixed(widths[it], height)) }
            }
        }
        val height = lines.sumOf { line -> line.maxOf { it.height } } + gap * (lines.size - 1).coerceAtLeast(0)
        layout(constraints.maxWidth, height) {
            var y = 0
            lines.forEach { line ->
                line.forEachIndexed { index, row -> row.place(index * (cell + gap), y) }
                y += line.maxOf { it.height } + gap
            }
        }
    }
}

/** The plate under the rows of a group; a lazy list, which cannot be a [FrostListGroup], uses it directly. */
@Composable
internal fun Modifier.frostListPlate(): Modifier =
    clip(FrostRadius.card).background(frostRaisedColors().container)

/** How many columns each of [count] rows takes: the last one fills its line, so a group has no hole. */
internal fun frostGridSpans(count: Int, columns: Int): List<Int> =
    List(count) { index -> if (index == count - 1) columns - index % columns else 1 }

/**
 * One row and one semantic node: a command, a choice when [selected] is set, a switch when [checked] is, or plain text
 * without [onClick]. What stands in [leading] and [trailing] is decoration and must not take clicks of its own.
 *
 * A [danger] row takes the error colour; the caller still confirms what it destroys. [inForm] is for a row on the card
 * of a form, which brings the background and most of the side padding itself.
 */
@Composable
fun FrostListItem(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    note: String? = null,
    icon: Painter? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    selected: Boolean? = null,
    checked: Boolean? = null,
    singleLine: Boolean = false,
    inForm: Boolean = false,
    leading: (@Composable () -> Unit)? = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(22.dp)) } },
    trailing: (@Composable () -> Unit)? = null,
) {
    val shapes = ListItemDefaults.shapes(shape = FrostRadius.segment, selectedShape = FrostRadius.segment)
    val colors = frostListColors(danger = danger, inForm = inForm, marksSelection = selected != null)
    val padding = PaddingValues(horizontal = if (inForm) FrostSpacing.xs else FrostSpacing.l, vertical = FrostSpacing.m)
    val supporting: (@Composable () -> Unit)? = note?.takeIf { it.isNotBlank() }?.let {
        {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (singleLine) 1 else 8,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val content: @Composable () -> Unit = {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            // The mark must not be carried by the tone alone.
            fontWeight = if (selected == true) FontWeight.SemiBold else null,
            maxLines = if (singleLine) 1 else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
    when {
        onClick == null -> SegmentedListItem(
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = supporting,
            verticalAlignment = Alignment.CenterVertically,
            colors = colors,
            contentPadding = padding,
            content = content,
        )

        checked != null -> SegmentedListItem(
            checked = checked,
            onCheckedChange = { onClick() },
            shapes = shapes,
            // Material calls a checked row a checkbox. This one shows a switch, and the outer role wins.
            modifier = modifier.semantics { role = Role.Switch },
            enabled = enabled,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = supporting,
            verticalAlignment = Alignment.CenterVertically,
            colors = colors,
            contentPadding = padding,
            content = content,
        )

        selected != null -> SegmentedListItem(
            selected = selected,
            onClick = onClick,
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = supporting,
            verticalAlignment = Alignment.CenterVertically,
            colors = colors,
            contentPadding = padding,
            content = content,
        )

        else -> SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            modifier = modifier.semantics { role = Role.Button },
            enabled = enabled,
            leadingContent = leading,
            trailingContent = trailing,
            supportingContent = supporting,
            verticalAlignment = Alignment.CenterVertically,
            colors = colors,
            contentPadding = padding,
            content = content,
        )
    }
}

/**
 * The rows are the card tone; a selected one takes the raised neutral tone and not `primaryContainer`, on which the pale
 * chip of a server's delay disappears (1.04:1). A row that is off keeps readable text: it often explains why.
 */
@Composable
private fun frostListColors(danger: Boolean, inForm: Boolean, marksSelection: Boolean): ListItemColors {
    val card = frostCardColors()
    // No red is readable on an accent, so there a dangerous row brings its own plate.
    val plate = danger && LocalFrostOnAccent.current
    val container = when {
        inForm -> Color.Transparent
        plate -> MaterialTheme.colorScheme.errorContainer
        else -> card.container
    }
    val content = when {
        plate -> MaterialTheme.colorScheme.onErrorContainer
        danger -> MaterialTheme.colorScheme.error
        else -> card.content
    }
    val muted = card.muted()
    val lead = if (danger) content else muted
    return ListItemDefaults.segmentedColors(
        containerColor = container,
        contentColor = content,
        leadingContentColor = lead,
        trailingContentColor = muted,
        supportingContentColor = muted,
        disabledContainerColor = container,
        disabledContentColor = muted,
        disabledLeadingContentColor = muted,
        disabledTrailingContentColor = muted,
        disabledSupportingContentColor = muted,
        selectedContainerColor = if (marksSelection) frostRaisedColors().container else container,
        selectedContentColor = content,
        selectedLeadingContentColor = lead,
        selectedTrailingContentColor = muted,
        selectedSupportingContentColor = muted,
    )
}
