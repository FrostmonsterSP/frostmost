package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostSecondaryButton
import pro.depworks.frostmost.ui.compose.LocalDarkTheme

@Composable
internal fun HomeTelevisionSubscription(
    cards: List<HomeCard>,
    card: HomeCard,
    connection: HomeConnection,
    onAccent: Boolean,
    onSwitch: (String) -> Unit,
    onToggle: () -> Unit,
    onConfigure: () -> Unit,
) {
    val powerFocus = remember { FocusRequester() }
    LaunchedEffect(powerFocus) { powerFocus.requestFocus() }

    HomeHeroCard(
        card = card,
        connection = connection,
        accent = Color(accentColor(card.accent, LocalDarkTheme.current)),
        active = true,
        onAccent = onAccent,
        onToggle = onToggle,
        onConfigure = onConfigure,
        televisionFocus = powerFocus,
    )

    if (cards.size > 1) {
        var expanded by remember { mutableStateOf(false) }
        Box {
            FrostSecondaryButton(
                label = stringResource(R.string.home_subscriptions),
                onClick = { expanded = true },
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 280.dp),
            ) {
                val currentOptionFocus = remember { FocusRequester() }
                if (expanded) {
                    LaunchedEffect(card.id) { currentOptionFocus.requestFocus() }
                }
                cards.forEach { option ->
                    key(option.id) {
                        val isCurrent = option.id == card.id
                        val focusTarget = if (isCurrent) Modifier.focusRequester(currentOptionFocus) else Modifier
                        DropdownMenuItem(
                            text = {
                                Text(
                                    option.name,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.Unspecified,
                                )
                            },
                            modifier = focusTarget.semantics { selected = isCurrent },
                            onClick = {
                                expanded = false
                                if (!isCurrent) onSwitch(option.id)
                            },
                        )
                    }
                }
            }
        }
    }
}
