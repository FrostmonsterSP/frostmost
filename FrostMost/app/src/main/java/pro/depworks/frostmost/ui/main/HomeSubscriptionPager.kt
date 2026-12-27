package pro.depworks.frostmost.ui.main

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostChoiceModal
import pro.depworks.frostmost.ui.compose.FrostModalGroup
import pro.depworks.frostmost.ui.compose.FrostModalItem
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.HOME_MOTION_STANDARD_MS
import pro.depworks.frostmost.ui.compose.HomeMotionFadeSpec
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import kotlinx.coroutines.flow.distinctUntilChanged

// ---------- the page one of this file's blocks is drawn on ----------

/** Air on each side of a swipe dot; the mockup's `.dots` puts `6px` between two marks. */
private val HOME_DOT_GAP = 6.dp

/** The inactive mark of the swipe indicator: a short bar, the mockup's `20×8` pill. */
private val HOME_DOT_SIZE = 8.dp

/** The current mark of the swipe indicator. */
private val HOME_DOT_ACTIVE_WIDTH = 20.dp

/**
 * A dot of the swipe indicator.
 *
 * The dots sit on the *page*, never on the card, so the accent page needs its own pair: white for
 * the current mark and a dimmed white for the rest. The mockup puts the dim one at 0.45; 0.55 is the
 * measured floor that keeps every mark a visible edge (WCAG 1.4.11 asks for 3:1 against the page),
 * because a mark nobody can see is not an affordance. The neutral page keeps the scheme's own muted
 * line and its primary.
 */
@Composable
private fun swipeDotColor(current: Boolean, onAccent: Boolean): Color = when {
    onAccent && current -> ACCENT_ON_PAGE
    onAccent -> Color.White.copy(alpha = 0.55f)
    current -> MaterialTheme.colorScheme.primary
    // `outline`, not `outlineVariant`: the variant is 1.70:1 on the page, below the 3:1 this mark needs.
    else -> MaterialTheme.colorScheme.outline
}

/**
 * The swipe indicator: one mark per subscription, the current one drawn as a short bar.
 *
 * It reports the pager's page and carries no action of its own. A dot is smaller than a touch
 * target and swiping is the gesture it stands for, so making each dot a target would either break
 * the 48dp rule or offer a second, fiddly way to do what the swipe already does. It is therefore one
 * read-only node saying what it is. The name in the card opens the list of
 * subscriptions for everybody who cannot swipe.
 */
@Composable
private fun SwipeDots(count: Int, selected: Int, onAccent: Boolean) {
    val label = stringResource(R.string.home_subscription_position, selected + 1, count)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = homeGap(FrostSpacing.xs, 0.dp))
            .clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val current = index == selected
            val width by animateDpAsState(
                targetValue = if (current) HOME_DOT_ACTIVE_WIDTH else HOME_DOT_SIZE,
                animationSpec = tween(HOME_MOTION_STANDARD_MS),
                label = "subscriptionIndicatorWidth",
            )
            val color by animateColorAsState(
                targetValue = swipeDotColor(current, onAccent),
                animationSpec = HomeMotionFadeSpec,
                label = "subscriptionIndicatorColor",
            )
            Box(
                Modifier
                    .padding(horizontal = HOME_DOT_GAP / 2)
                    .size(width = width, height = HOME_DOT_SIZE)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/** Draws the card of one subscription: whether it is the shown one, and its focus target if it has one. */
internal typealias HeroCardSlot = @Composable (card: HomeCard, active: Boolean, focus: FocusRequester?) -> Unit

/** The connection block of the home screen: the card, swiped to change the subscription, and the list its name opens. */
@Composable
internal fun HomeSubscription(
    cards: List<HomeCard>,
    card: HomeCard,
    connection: HomeConnection,
    onAccent: Boolean,
    squeeze: HomeCardSqueeze,
    undoMillis: Long,
    onSwitch: (String) -> Unit,
    actions: HomeCardActions,
) {
    HomeSubscriptionPager(cards, card.id, onAccent, onSwitch) { shown, active, focus ->
        HomeHeroCard(
            card = shown,
            // Only the shown card reports the connection: a neighbour is a preview of another subscription.
            connection = if (active) connection else PREVIEW_CONNECTION,
            serverSizer = connection.serverName,
            accent = Color(accentColor(shown.accent, LocalDarkTheme.current)),
            active = active,
            squeeze = squeeze,
            undoMillis = undoMillis,
            actions = actions,
            focus = focus,
        )
    }
}

/** The list the name in the card opens, and the way to the screen that orders, shares and removes them. Options are group ids: a list rebuilt by an update keeps the mark. */
@Composable
internal fun SubscriptionsWindow(
    cards: List<HomeCard>,
    shownId: String,
    onSwitch: (String) -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    FrostChoiceModal(
        title = stringResource(R.string.home_subscriptions),
        options = cards.map { it.id },
        optionLabel = { id -> cards.firstOrNull { it.id == id }?.name.orEmpty() },
        selected = shownId,
        onSelected = { id -> if (id != shownId) onSwitch(id) },
        onDismiss = onDismiss,
        footer = {
            FrostModalGroup(title = null) {
                FrostModalItem(
                    stringResource(R.string.home_subscriptions_manage),
                    onClick = { onDismiss(); onManage() },
                    iconRes = R.drawable.ic_subscriptions_24dp,
                )
            }
        },
    )
}

/**
 * The subscription cards, swiped sideways, with the dot row under the current one.
 *
 * A swipe that settles on another card sends [onSwitch] once, keyed by the group id of the page it
 * landed on; repeating the swipe reaches the next one, and a further swipe past the last card has
 * nothing to switch to. Scrolls this composable starts itself to follow [shownId] never send it, so
 * state and pager cannot loop. Pages are keyed by domain id, never by position.
 *
 * A page fills the whole page area — the connection area above it already pads both sides with
 * [FrostSpacing.screenH], so each card reaches the same offset from the screen edges as the top bar
 * and the other blocks of the main screen, and no neighbour card slips past the screen edge.
 */
@Composable
private fun HomeSubscriptionPager(
    cards: List<HomeCard>,
    shownId: String,
    onAccent: Boolean,
    onSwitch: (String) -> Unit,
    hero: HeroCardSlot,
) {
    val initial = cards.indexOfFirst { it.id == shownId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initial) { cards.size }
    val latestCards by rememberUpdatedState(cards)
    val latestShown by rememberUpdatedState(shownId)
    val latestOnSwitch by rememberUpdatedState(onSwitch)
    // Plain holder, not snapshot state: it only marks scrolls this composable started.
    val programmatic = remember { booleanArrayOf(false) }

    LaunchedEffect(shownId, cards.map { it.id }) {
        val target = cards.indexOfFirst { it.id == shownId }
        if (target < 0 || pagerState.isScrollInProgress || pagerState.currentPage == target) return@LaunchedEffect
        programmatic[0] = true
        try {
            pagerState.animateScrollToPage(target)
        } finally {
            programmatic[0] = false
        }
    }

    LaunchedEffect(pagerState) {
        var userScroll = false
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) {
                    userScroll = !programmatic[0]
                    return@collect
                }
                val pageId = latestCards.getOrNull(pagerState.currentPage)?.id
                if (userScroll && pageId != null && pageId != latestShown) {
                    latestOnSwitch(pageId)
                } else if (!userScroll && pageId != latestShown) {
                    // A user drag interrupted our own scroll: settle back on the shown card.
                    val target = latestCards.indexOfFirst { it.id == latestShown }
                    if (target >= 0) pagerState.scrollToPage(target)
                }
                userScroll = false
            }
    }

    val single = cards.size <= 1
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 0.dp),
        pageSpacing = FrostSpacing.s,
        userScrollEnabled = !single,
        key = { page -> cards.getOrNull(page)?.id ?: "home-card-$page" },
    ) { page ->
        val card = cards.getOrNull(page) ?: return@HorizontalPager
        val active = card.id == shownId
        val cardFocus = remember { FocusRequester() }
        val input = LocalInputModeManager.current
        // A remote has no other way to reach the first card, whatever the input mode says at the start.
        val remote = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
            Configuration.UI_MODE_TYPE_TELEVISION
        LaunchedEffect(active) {
            if (active && (remote || input.inputMode == InputMode.Keyboard)) cardFocus.requestFocus()
        }
        hero(card, active, cardFocus.takeIf { active })
    }
    if (!single) {
        SwipeDots(count = cards.size, selected = pagerState.currentPage, onAccent = onAccent)
    }
}
