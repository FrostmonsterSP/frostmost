package pro.depworks.frostmost.ui.main

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.extension.toTrafficString
import pro.depworks.frostmost.ui.compose.FrostElevation
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.HOME_MOTION_STANDARD_MS
import pro.depworks.frostmost.ui.compose.HomeMotionEmphasisColorSpec
import pro.depworks.frostmost.ui.compose.HomeMotionFadeSpec
import pro.depworks.frostmost.ui.compose.HomeMotionRevealSpec
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.compose.homeMotionSpringSpec
import kotlinx.coroutines.flow.distinctUntilChanged

// ---------- the page one of this file's blocks is drawn on ----------

/** Air on each side of a swipe dot; the mockup's `.dots` puts `6px` between two marks. */
private val HOME_DOT_GAP = 6.dp

/** The inactive mark of the swipe indicator: a short bar, the mockup's `20×8` pill. */
private val HOME_DOT_SIZE = 8.dp

/** The current mark of the swipe indicator. */
private val HOME_DOT_ACTIVE_WIDTH = 20.dp

/**
 * The height of both figure rails in the card, traffic and expiry.
 *
 * One constant for the pair keeps them from drifting apart: two rails measuring different things
 * must still look like one widget. The pill shape is derived from it ([FrostRadius.pill]), so the
 * rail's corners are always exactly half its height and can never be set out of scale.
 */
private val HOME_FIGURE_BAR_HEIGHT = 8.dp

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
 * read-only node saying what it is. The swipe is the only way to change subscription, and the dots
 * count the cards so the marks say whether there is anything to swipe to.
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

/**
 * The connection block of the home screen: the card and the way to change subscription. The card is the
 * same everywhere; only that way differs, because a remote cannot swipe the pager.
 */
@Composable
internal fun HomeSubscription(
    cards: List<HomeCard>,
    card: HomeCard,
    connection: HomeConnection,
    onAccent: Boolean,
    onSwitch: (String) -> Unit,
    onToggle: () -> Unit,
    onOpenServers: () -> Unit,
    messageHidden: Boolean,
    onConfigure: (String) -> Unit,
) {
    val hero: HeroCardSlot = { shown, active, focus ->
        HomeHeroCard(
            card = shown,
            // Only the shown card reports the connection: a neighbour is a preview of another
            // subscription, and its own state is not what this screen is showing.
            connection = if (active) connection else connection.disconnected(serverName = null),
            accent = Color(accentColor(shown.accent, LocalDarkTheme.current)),
            active = active,
            onToggle = { if (active) onToggle() },
            onOpenServers = onOpenServers,
            messageHidden = messageHidden,
            onConfigure = { onConfigure(shown.id) },
            focus = focus,
        )
    }
    val isTelevision = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    if (isTelevision) {
        HomeTelevisionSubscription(cards, card, onSwitch, hero)
    } else {
        HomeSubscriptionPager(cards, card.id, onAccent, onSwitch, hero)
    }
}

/**
 * The subscription cards, swiped sideways, with the dot row under the current one.
 *
 * The named chip row that used to stand above the card is gone: it repeated every name in text
 * above a card that already says which subscription it is, and the design asks for a swipe. The menu
 * button that offered the same choice under the card is gone too, so the swipe and its dots are now
 * the *only* way to change subscription — which is why the pager is a real pager rather than a
 * one-card view, and why the dots are the affordance that says there is something to swipe to.
 *
 * A swipe that settles on another card sends [onSwitch] once, keyed by the group id of the page it
 * landed on; repeating the swipe reaches the next one, and a further swipe past the last card has
 * nothing to switch to. Scrolls this composable starts itself to follow [shownId] never send it, so
 * state and pager cannot loop. Pages are keyed by domain id, never by position.
 *
 * A page fills the whole page area — the connection area above it already pads both sides with
 * [FrostSpacing.screenH], so each card reaches the same offset from the screen edges as the top bar
 * and the other blocks of the main screen, and no neighbour card slips past the screen edge. The
 * swipe dots under the current card remain the only affordance that more subscriptions exist.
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
        LaunchedEffect(active) {
            if (active && input.inputMode == InputMode.Keyboard) cardFocus.requestFocus()
        }
        hero(card, active, cardFocus.takeIf { active })
    }
    if (!single) {
        SwipeDots(count = cards.size, selected = pagerState.currentPage, onAccent = onAccent)
    }
}

/**
 * The hero card: what the app is for, in one plate. It is also the on/off switch of the VPN.
 *
 * Design rules applied here (this is the "financial" language):
 * - the subscription accent fills this card, and the page below it while the VPN is on;
 * - the traffic figure is the largest number on screen, because it is the number people open the
 *   app to see; the connection state is second;
 * - depth comes from one soft shadow and a tonal inner panel, not from stacked borders;
 * - every colour pair is created by the surface system, so text cannot end up black on black.
 *
 * Interaction rules, which are the fragile part:
 * - the plate is a single toggle node: one name, one on/off state, one action. The circle and the
 *   empty part of the state panel carry no action of their own, so touch, TalkBack, Enter and D-pad
 *   centre all reach the same target once;
 * - the state and the server name in the middle of the panel are a button of their own: they open the
 *   servers window ([StatusPanel]). So does the "i" of a hidden provider message ([MessageButton]);
 * - "Configure" keeps its own node too, because it does something else. That
 *   holds on the shown card; the chip is still laid out on a preview, so the name keeps the same
 *   width and the header the same height everywhere, but there it is invisible and disabled, with
 *   neither a click nor a focus stop. The
 *   plate stays enabled while a start is in flight and the action itself refuses the repeat
 *   ([canStartFromOff]). A disabled plate would swallow the tap and would report the card as
 *   unavailable, which it is not: it is still a switch;
 * - a card that is not the shown one is a *preview*: it draws its own name and figures, reports no
 *   connection and carries no toggle. Swiping to it is the action; a tap on a neighbour that also
 *   switched would make the card it landed on look like it had already started something.
 */
@Composable
private fun HomeHeroCard(
    card: HomeCard,
    connection: HomeConnection,
    accent: Color,
    active: Boolean,
    onToggle: () -> Unit,
    onOpenServers: () -> Unit,
    /** The page has no room for the provider's message, so the card offers it behind an "i". */
    messageHidden: Boolean,
    onConfigure: () -> Unit,
    focus: FocusRequester?,
) {
    // The accent palette is fixed so white always reads on it; the check keeps that true if a
    // future palette entry is added carelessly.
    val onCard = ACCENT_ON_PAGE
    val muted = ACCENT_ON_PAGE_MUTED

    val status = connection.status
    val on = heroSwitchOn(connection.isRunning, status == HomeStatus.SWITCHING)
    val canToggle = active && canStartFromOff(connection.isRunning, connection.isConnecting, connection.powerEnabled)

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    // The press is animated on the whole card and read by the circle inside it: a press that lands
    // on the plate is not visible to its children, so it is passed down from here.
    val scale by animateFloatAsState(
        targetValue = if (canToggle && pressed) 0.99f else 1f,
        animationSpec = homeMotionSpringSpec(),
        label = "heroPress",
    )

    // --- the card lighting up and opening while the VPN is on ---
    //
    // Which card is "on" is a property of the connection this card reports, not of the screen:
    // a neighbour is drawn with `connection.disconnected(...)`, so a card the user has not
    // swiped to stays at rest even while the VPN is up. The panel also opens partway while connecting.
    val lit = connection.isRunning
    val surface by animateColorAsState(
        targetValue = homeCardHighlight(accent, lit).container,
        animationSpec = HomeMotionEmphasisColorSpec,
        label = "heroCardLit",
    )
    // 0 = at rest, 0.5 = in progress, 1 = open. Two consumers read it: the plate's
    // elevation and the inner panel's breathing room. Animating a height instead would make the
    // card change its measured size, which moves the configuration list under a finger that has
    // just pressed the card.
    val open by animateFloatAsState(
        targetValue = when (status) {
            HomeStatus.CONNECTED -> 1f
            HomeStatus.CONNECTING, HomeStatus.SWITCHING -> 0.5f
            HomeStatus.DISCONNECTED, HomeStatus.FAILED -> 0f
        },
        animationSpec = HomeMotionRevealSpec,
        label = "heroCardOpen",
    )
    val panelInset = FrostSpacing.xs * open
    val cardLift = FrostElevation.hero + (FrostElevation.action - FrostElevation.hero) * open

    val plate = Modifier
        .fillMaxWidth()
        .graphicsLayer { scaleX = scale; scaleY = scale }
    val focusTarget = if (focus != null) plate.focusRequester(focus) else plate
    FrostSurface(
        colors = FrostSurfaceColors(surface, onCard),
        // The card draws no ripple, so this ring is the only focus mark for a keyboard or a D-pad. It is
        // not limited to television: a phone or a tablet with a keyboard reaches the same card.
        border = if (focused) BorderStroke(FrostSpacing.xxs, onCard) else null,
        modifier = if (active) {
            focusTarget.toggleable(
                value = on,
                role = Role.Switch,
                interactionSource = interactionSource,
                // The press is animated on the card itself, so the ripple would only fight the
                // scale for the same gesture.
                indication = null,
                onValueChange = { if (canToggle) onToggle() },
            )
        } else {
            // A preview: no toggle and no press. It takes no semantics of its own either —
            // `clearAndSetSemantics` keeps the node's own properties, so it left a focusable node
            // on every neighbour page: a focus stop, reachable by D-pad, Tab and TalkBack, that did
            // nothing when activated. A page the user has not swiped to is not a target; the card
            // announces itself once it is the shown one.
            plate
        },
        shape = FrostRadius.hero,
        elevation = cardLift,
    ) {
        Column(
            // Everything inside is one reading of the same card, so it merges into the toggle
            // node instead of offering separate nodes for the name, the figures and the state.
            // The configure chip opts out of the merge below with its own semantics node.
            Modifier
                .semantics(mergeDescendants = true) {}
                .padding(homeGap(FrostSpacing.cardPadding, FrostSpacing.l)),
            verticalArrangement = Arrangement.spacedBy(homeGap(FrostSpacing.m, FrostSpacing.s)),
        ) {
            BoxWithConstraints {
                // The name is what tells the cards apart, so it is never cut while something else can give
                // way: first the label of "Configure", then the size of the name.
                val fit = rememberHomeTextFit()
                val large = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                val free = maxWidth - if (card.announce.isNullOrBlank()) 0.dp else FrostSpacing.touchTarget
                val labelled = fit.whole(card.name, large, free - configureChipWidth(fit), NAME_LINES)
                val nameStyle = if (labelled || fit.whole(card.name, large, free - FrostSpacing.touchTarget, NAME_LINES)) {
                    large
                } else {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            card.name,
                            style = nameStyle,
                            color = onCard,
                            maxLines = NAME_LINES,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (card.isManual) {
                            Text(
                                stringResource(R.string.home_manual_group),
                                style = MaterialTheme.typography.bodySmall,
                                color = muted,
                            )
                        }
                    }
                    // Laid out whenever there is a message, shown or not: the name must not re-wrap, and the
                    // card must not change height, when the page finds or loses room for the message.
                    card.announce?.takeIf { it.isNotBlank() }?.let { message ->
                        MessageButton(card.id, message, visible = active && messageHidden, color = onCard)
                    }
                    // Outside the `if (active)`: the chip is laid out on every card so the name gets the
                    // same width and the header the same height on all of them — mounting it only on the
                    // shown card made its name wrap one line earlier, and the whole plate changed size
                    // as the pager moved. On a preview it is drawn but invisible (`alpha(0f)`) and
                    // disabled, so it is neither a click nor a focus stop.
                    // Inside the plate, because it belongs to this card and looked like a loose
                    // fragment while it sat beside it. A child with its own click handler consumes
                    // the press before the parent toggleable sees it, so "configure" still cannot
                    // turn the VPN on; clearAndSetSemantics keeps it a separate TalkBack node with
                    // its own name instead of being merged into the card's single reading.
                    ConfigureChip(
                        name = card.name,
                        onConfigure = onConfigure,
                        color = onCard,
                        modifier = Modifier
                            .outOfLineHeight()
                            .padding(top = if (labelled) FrostSpacing.xs else 0.dp)
                            .alpha(if (active) 1f else 0f),
                        enabled = active,
                        labelled = labelled,
                        // The chip's 48dp box is as tall as the whole two-line title, and its content
                        // sits in the middle of it — which put "Настроить" across the title's *second*
                        // line. Aligning it to the first line is what keeps the two apart, and it does
                        // so without shrinking the touch target.
                        alignToFirstLine = true,
                    )
                }
            }

            // --- the number: traffic used of total ---
            SubscriptionFigures(card = card, onAccent = onCard, muted = muted)

            // --- the power control and the state, inside the hero ---
            StatusPanel(
                status = status,
                cardColor = surface,
                onAccent = onCard,
                muted = muted,
                serverName = connection.serverName,
                delayMillis = connection.delayMillis,
                isRunning = connection.isRunning,
                // The screen's own rule, reused rather than restated: a running VPN is always
                // stoppable, and a start in flight is not started twice.
                enabled = canToggle,
                pressed = pressed,
                active = active,
                // The panel is what opens: the air it gains at the top and bottom is the whole
                // visible growth of the plate, so the card reads as unfolding around its switch.
                openInset = panelInset,
                onOpenServers = onOpenServers,
            )
        }
    }
}

/** The lines a subscription name may take in the card. */
private const val NAME_LINES = 2

/**
 * Keeps the full touch target but lends no height to the row: the target is taller than the name
 * beside it, and the difference stood as an empty strip above the traffic figure.
 */
private fun Modifier.outOfLineHeight(): Modifier = layout { measurable, constraints ->
    val target = measurable.measure(constraints)
    layout(target.width, 0) { target.place(0, 0) }
}

/** The "i" of a provider message the page has no room for; it opens the whole text. */
@Composable
private fun MessageButton(cardId: String, message: String, visible: Boolean, color: Color) {
    var open by rememberSaveable(cardId) { mutableStateOf(false) }
    val title = stringResource(R.string.home_announce_title)
    Box(
        Modifier
            .outOfLineHeight()
            .size(FrostSpacing.touchTarget)
            .alpha(if (visible) 1f else 0f)
            .then(
                if (visible) {
                    Modifier
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = stringResource(R.string.home_announce_open),
                            role = Role.Button,
                            onClick = { open = true },
                        )
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
        // On the first line of the name, level with "Configure" beside it.
        contentAlignment = Alignment.TopCenter,
    ) {
        Icon(
            painterResource(R.drawable.ic_about_24dp),
            contentDescription = title,
            tint = color,
            modifier = Modifier.padding(top = FrostSpacing.s).size(24.dp),
        )
    }
    if (open) {
        FrostModal(title = title, onDismiss = { open = false }) {
            SelectionContainer {
                Text(message, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Traffic and expiry, sized as the primary information of the card. */
@Composable
private fun SubscriptionFigures(
    card: HomeCard,
    onAccent: Color,
    muted: Color,
) {
    val info = card.info
    if (info == null) {
        Text(
            stringResource(R.string.home_traffic_unknown),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs)) {
        Text(
            info.usedBytes.toTrafficString(),
            style = MaterialTheme.typography.displaySmall,
            color = onAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // --- traffic: the bar, then the sentence that gives it a denominator ---
        // The rail is drawn even without a quota. Leaving it out changed the card's height and made
        // the two cases look like different widgets; the answer to "there is no share" is carried by
        // the caption ("No limit" / "no expiry") and by an empty rail, which reads as "nothing used
        // of nothing" — the numerals above it stay the figure that actually means something.
        SubscriptionFigureBar(
            fraction = info.trafficFraction ?: 0f,
            onAccent = onAccent,
            // Cleared, not described: the caption right below reads the figure aloud, and a
            // second node for the bar would repeat it.
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(
            if (info.totalBytes <= 0L) {
                stringResource(R.string.home_traffic_unlimited_short)
            } else {
                stringResource(R.string.home_traffic_of_short, info.totalBytes.toTrafficString())
            },
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        // --- expiry: the bar, then the date it counts down to ---
        val expire = info.expireMillis
        // Same rule as traffic: a subscription that never expires still shows the rail, empty, instead
        // of dropping a line and shrinking the card. [subscriptionExpiryProgress] returns null only for
        // that case, so the fallback is exactly "no end date to count down to".
        SubscriptionFigureBar(
            fraction = subscriptionExpiryProgress(expire, info.expired, System.currentTimeMillis()) ?: 0f,
            onAccent = onAccent,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(
            if (expire == null) {
                stringResource(R.string.home_expire_none)
            } else {
                val date = formatHomeDate(expire)
                stringResource(if (info.expired) R.string.home_expired_on else R.string.home_expire_until, date)
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (info.expired) FontWeight.SemiBold else FontWeight.Normal,
            color = muted,
        )
    }
}

/**
 * One of the card's two progress rails: the traffic share, or the remaining expiry window.
 *
 * Both rails are the same object, so they read as one device: [HOME_FIGURE_BAR_HEIGHT] tall, a pill
 * at half that height, solid [onAccent] fill over a translucent white rail. White on an accent was
 * measured at 4.5:1 or better for every palette entry, which is why the fill is the accent's own
 * on-colour rather than a theme lookup; the translucent rail only ever sits on a saturated accent,
 * so it never has to hold contrast on its own.
 *
 * Every card draws both rails. A plan without a quota and one without an end date pass `0f` rather
 * than skipping the bar: a missing rail changed the card's height between subscriptions, and the
 * caption under it already says why the share is empty.
 */
@Composable
private fun SubscriptionFigureBar(
    fraction: Float,
    onAccent: Color,
    modifier: Modifier = Modifier,
) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(HOME_FIGURE_BAR_HEIGHT)
            .clip(FrostRadius.pill),
        color = onAccent,
        trackColor = Color.White.copy(alpha = 0.28f),
        drawStopIndicator = {},
    )
}

/**
 * The power control and the connection state, on a tonal panel so the reading part of the card
 * stays grouped. The middle, the state and the server name, is a button that opens the servers window;
 * it is as wide as its text, so the circle and the empty rest of the panel still belong to the card's
 * toggle. A preview has no such button: only the shown card has a server to choose.
 *
 * The status label travels in a chip that brings its own background. A saturated status colour
 * drawn straight on an accent was measured at 1.08–1.29:1 at every hue, which is why the scheme
 * gives each role a `chip`/`onChip` pair; disconnection has no role, so it takes a translucent
 * white plate and the accent's own on-colour.
 *
 * [openInset] is the card's "open" amount as vertical air. The panel is where that growth is spent:
 * it gains this much above and below its row while the VPN is on, so the card unfolding is read as
 * the panel making room for its switch rather than as the whole plate jumping in height.
 *
 * The second line under the status chip names the server and its ping: what the switch will connect,
 * or what it is connected through. It is the plain server name and the number alone — the state
 * already says whether the VPN is up, so repeating "connected" beside it would be the same fact twice.
 */
@Composable
private fun StatusPanel(
    status: HomeStatus,
    cardColor: Color,
    onAccent: Color,
    muted: Color,
    serverName: String?,
    delayMillis: Long?,
    isRunning: Boolean,
    enabled: Boolean,
    pressed: Boolean,
    active: Boolean,
    openInset: Dp,
    onOpenServers: () -> Unit,
) {
    val roles = LocalStatusColors.current
    val (chipTarget, chipContent) = when (status) {
        HomeStatus.CONNECTED -> roles.success.chip to roles.success.onChip
        HomeStatus.CONNECTING, HomeStatus.SWITCHING -> roles.warning.chip to roles.warning.onChip
        HomeStatus.FAILED -> roles.danger.chip to roles.danger.onChip
        // A darker plate, not a lighter one: white on a lighter plate misses 4.5:1 and turned black.
        HomeStatus.DISCONNECTED -> Color.Black.copy(alpha = 0.22f) to onAccent
    }
    val panelColor = Color.White.copy(alpha = 0.14f)
    val chipContainer by animateColorAsState(
        targetValue = chipTarget,
        animationSpec = HomeMotionEmphasisColorSpec,
        label = "connectionStatusColor",
    )
    val chipBackground = chipContainer.compositeOver(panelColor.compositeOver(cardColor))
    FrostSurface(
        colors = FrostSurfaceColors(panelColor, onAccent),
        shape = FrostRadius.inner,
    ) {
        BoxWithConstraints {
            // Every state is measured, not the current one: the circle must not change size with the state.
            val statusStyle = MaterialTheme.typography.labelLarge
            val fit = rememberHomeTextFit()
            val longestWord = HomeStatus.entries.flatMap { stringResource(homeStatusLabelRes(it)).split(' ') }
                .maxOf { fit.width(it, statusStyle) }
            val narrow = maxWidth - FrostSpacing.m * 3 - POWER_DIAMETER - FrostSpacing.s * 2 < longestWord
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = FrostSpacing.m,
                        end = FrostSpacing.m,
                        top = homeGap(FrostSpacing.m, FrostSpacing.s) + openInset,
                        bottom = homeGap(FrostSpacing.m, FrostSpacing.s) + openInset,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (narrow) FrostSpacing.s else FrostSpacing.m),
            ) {
                FrostPowerControl(
                    isRunning = isRunning,
                    enabled = enabled,
                    busy = status == HomeStatus.CONNECTING || status == HomeStatus.SWITCHING,
                    pressed = pressed,
                    active = active,
                    compact = narrow,
                )
                val servers = if (active) {
                    Modifier
                        .clip(FrostRadius.chip)
                        .clickable(
                            onClickLabel = stringResource(R.string.home_servers_show),
                            role = Role.Button,
                            onClick = onOpenServers,
                        )
                } else {
                    Modifier
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .then(servers)
                        .heightIn(min = FrostSpacing.touchTarget),
                    verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs, Alignment.CenterVertically),
                ) {
                    Text(
                        stringResource(homeStatusLabelRes(status)),
                        style = if (narrow) MaterialTheme.typography.labelSmall else statusStyle,
                        color = readableHomeText(chipContent, chipBackground),
                        modifier = Modifier
                            .clip(FrostRadius.chip)
                            .background(chipContainer)
                            .padding(horizontal = FrostSpacing.s, vertical = FrostSpacing.xxs),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ServerAndPing(
                        // With no server chosen the line is still the way to the list.
                        serverName = serverName?.takeIf { it.isNotBlank() }
                            ?: if (active) stringResource(R.string.home_server_choose) else null,
                        delayMillis = delayMillis,
                        muted = muted,
                        opens = active,
                    )
                }
            }
        }
    }
}

/** The chevron after the server name. */
private val SERVER_CHEVRON = 16.dp

/**
 * The server the switch acts on, and its ping: the name as the user typed it, then the delay alone.
 *
 * No verb and no state word: the chip above already says whether the VPN is up, so "connected" beside
 * a server name would be the same fact twice, and a "ping" label would crowd a line that only has room
 * for the number. A server with no measurement yet shows its name alone rather than a placeholder. The
 * number also gives way when the name would be cut beside it; a longer name takes a second line.
 */
@Composable
private fun ServerAndPing(
    serverName: String?,
    delayMillis: Long?,
    muted: Color,
    opens: Boolean,
) {
    if (serverName == null) return
    val style = MaterialTheme.typography.bodySmall
    val fit = rememberHomeTextFit()
    val ping = delayMillis?.takeIf { it > 0L }?.let { stringResource(R.string.server_test_delay_value, it) }
    BoxWithConstraints {
        val nameRoom = maxWidth - if (opens) SERVER_CHEVRON + FrostSpacing.xs else 0.dp
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
        ) {
            Text(
                serverName,
                style = style,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (ping != null && fit.width(serverName, style) + FrostSpacing.xs + fit.width(ping, style) <= nameRoom) {
                Text(ping, style = style, color = muted, maxLines = 1)
            }
            if (opens) {
                Icon(
                    painterResource(R.drawable.ic_chevron_right_24dp),
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier.size(SERVER_CHEVRON),
                )
            }
        }
    }
}
