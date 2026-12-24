package pro.depworks.frostmost.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostChoiceModal
import pro.depworks.frostmost.ui.compose.FrostSecondaryButton

/** The card without a pager: a remote cannot swipe, so a button opens the list of subscriptions instead of the dots. */
@Composable
internal fun HomeTelevisionSubscription(
    cards: List<HomeCard>,
    card: HomeCard,
    onSwitch: (String) -> Unit,
    hero: HeroCardSlot,
) {
    val powerFocus = remember { FocusRequester() }
    LaunchedEffect(powerFocus) { powerFocus.requestFocus() }

    hero(card, true, powerFocus)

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
