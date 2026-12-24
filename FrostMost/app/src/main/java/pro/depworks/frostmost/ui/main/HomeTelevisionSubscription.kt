package pro.depworks.frostmost.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostChoiceModal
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
    onOpenServers: () -> Unit,
    messageHidden: Boolean,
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
        onOpenServers = onOpenServers,
        messageHidden = messageHidden,
        onConfigure = onConfigure,
        televisionFocus = powerFocus,
    )

    if (cards.size > 1) {
        var choosing by rememberSaveable { mutableStateOf(false) }
        FrostSecondaryButton(
            label = stringResource(R.string.home_subscriptions),
            onClick = { choosing = true },
        )
        if (choosing) {
            // Options are matched by group id: a card list rebuilt by an update keeps the current mark.
            FrostChoiceModal(
                title = stringResource(R.string.home_subscriptions),
                options = cards.map { it.id },
                optionLabel = { id -> cards.firstOrNull { it.id == id }?.name.orEmpty() },
                selected = card.id,
                onSelected = { id -> if (id != card.id) onSwitch(id) },
                onDismiss = { choosing = false },
            )
        }
    }
}
