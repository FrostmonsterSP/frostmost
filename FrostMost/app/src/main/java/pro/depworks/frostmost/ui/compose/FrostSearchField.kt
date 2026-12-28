package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R

/**
 * A single-line search input that is always visible: a leading glyph, a clear action and [label] as both the
 * placeholder and the accessible name. The search hidden behind an icon lives in the app bar instead. It lies on the
 * page or on a window, so it has the tone of the other fields there ([FrostTextField]).
 */
@Composable
internal fun FrostSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = frostRaisedColors()
    FrostSurface(
        colors = colors,
        modifier = modifier,
        shape = FrostRadius.chip,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            Icon(
                painterResource(R.drawable.ic_search_24dp),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.muted(),
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.content),
                cursorBrush = SolidColor(colors.content),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            label,
                            modifier = Modifier.clearAndSetSemantics {},
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        // A cross, not a bin: above a list a bin reads as "delete it".
                        painterResource(R.drawable.ic_close_24dp),
                        contentDescription = stringResource(R.string.home_search_clear),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
