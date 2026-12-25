package pro.depworks.frostmost.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostElevation
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.HOME_MOTION_EVENT_MS
import pro.depworks.frostmost.ui.compose.HOME_MOTION_MAX_MS
import pro.depworks.frostmost.ui.compose.HomeMotionEmphasisColorSpec
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.compose.homeMotionSpringSpec
import kotlinx.coroutines.launch

/** What the card can ask the screen for. Every callback is about the shown card; previews call none. */
internal class HomeCardActions(
    val onToggle: () -> Unit,
    /** The second line of the panel was pressed; what it does depends on the state. */
    val onLine: (HomeLine) -> Unit,
    val onChooseSubscription: () -> Unit,
    val onConfigure: (groupId: String) -> Unit,
    val onReadMessage: (groupId: String) -> Unit,
    /** The centre of the power control in the window, from where the page fills with the accent. */
    val onPowerPlaced: (Offset) -> Unit,
)

/** What a card gives up in a window too low for it, in this order; see [HomePageLayout]. */
internal enum class HomeCardSqueeze { NONE, CONFIGURE, FIGURE }

/** The share of the panel's tint. On a lit card it darkens: white text on a lighter panel misses 4.5:1. */
private const val PANEL_TINT = 0.14f

internal fun heroPanelTint(lit: Boolean): Color = (if (lit) Color.Black else Color.White).copy(alpha = PANEL_TINT)

/** The height of both rails; one constant, so the two always look like one widget. */
private val HOME_FIGURE_BAR_HEIGHT = 8.dp

/** The lines a subscription name may take in the card. */
private const val NAME_LINES = 2

/** The chevron after a name that opens a list. */
private val NAME_CHEVRON = 20.dp
private val LINE_CHEVRON = 16.dp

/**
 * The hero card: what the app is for, in one plate. It is also the on/off switch of the VPN.
 *
 * - The plate is one toggle node with a name, the state in words and one action. The circle and the empty part
 *   of the panel belong to it, so touch, TalkBack, Enter and D-pad centre all reach the same target once.
 * - The name (when there is a choice), the "i", "Configure" and the second line of the panel are buttons of
 *   their own: a child consumes the press before the plate sees it.
 * - The state never changes the height: every text the panel and the captions can show is measured, and the
 *   tallest one holds the place.
 * - A card that is not the shown one is a preview: no toggle, no semantics, no claim about the connection.
 */
@Composable
internal fun HomeHeroCard(
    card: HomeCard,
    connection: HomeConnection,
    /** The server line every card reserves room for, so a preview is as tall as the shown card. */
    serverSizer: String?,
    accent: Color,
    active: Boolean,
    canChoose: Boolean,
    squeeze: HomeCardSqueeze,
    /** The page has no room for the provider's message, so the card offers it behind an "i". */
    messageHidden: Boolean,
    undoMillis: Long,
    actions: HomeCardActions,
    focus: FocusRequester?,
) {
    val onCard = ACCENT_ON_PAGE
    val muted = ACCENT_ON_PAGE_MUTED
    val status = connection.status

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f, homeMotionSpringSpec(), label = "heroPress")
    val surface by animateColorAsState(
        homeCardHighlight(accent, status.isLit).container, HomeMotionEmphasisColorSpec, label = "heroCardLit",
    )
    val haptic = LocalHapticFeedback.current

    val name = stringResource(R.string.home_card_vpn, card.name)
    val state = stringResource(homeStatusLabelRes(status))
    val action = stringResource(
        when (homeTap(status)) {
            HomeTap.TURN_ON -> R.string.home_power_on
            HomeTap.TURN_OFF -> R.string.home_power_off
            HomeTap.CANCEL -> R.string.home_power_cancel
        },
    )
    // A focused parent hides its children from the arrow keys, so the way through the card is spelled out.
    val nameFocus = remember { FocusRequester() }
    val configureFocus = remember { FocusRequester() }
    val lineFocus = remember { FocusRequester() }
    val first = if (canChoose) nameFocus else configureFocus

    val plate = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
    FrostSurface(
        colors = FrostSurfaceColors(surface, onCard),
        // The card draws no ripple, so this ring is the only focus mark for a keyboard or a remote.
        border = if (focused) BorderStroke(FrostSpacing.xxs * 1.5f, onCard) else null,
        modifier = if (active) {
            plate
                .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                .focusProperties { down = first }
                .semantics {
                    contentDescription = name
                    stateDescription = state
                    liveRegion = LiveRegionMode.Polite
                    onClick(label = action, action = null)
                }
                .toggleable(
                    value = homeSwitchOn(status),
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = null,
                    onValueChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        actions.onToggle()
                    },
                )
        } else {
            plate.clearAndSetSemantics {}
        },
        shape = FrostRadius.hero,
        elevation = if (status.isLit) FrostElevation.action else FrostElevation.hero,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .pressGlow(interactionSource)
                .padding(homeGap(FrostSpacing.cardPadding, FrostSpacing.l)),
            verticalArrangement = Arrangement.spacedBy(homeGap(FrostSpacing.m, FrostSpacing.s)),
        ) {
            BoxWithConstraints {
                val fit = rememberHomeTextFit()
                val hasMessage = !card.announce.isNullOrBlank()
                val large = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                // Every card reserves the chevron: the name must not wrap elsewhere on a single one.
                val free = maxWidth - NAME_CHEVRON - if (hasMessage) FrostSpacing.touchTarget else 0.dp
                val labelled = squeeze == HomeCardSqueeze.NONE &&
                    fit.whole(card.name, large, free - configureChipWidth(fit), NAME_LINES)
                val nameStyle = if (labelled || fit.whole(card.name, large, free - FrostSpacing.touchTarget, NAME_LINES)) {
                    large
                } else {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        CardName(
                            card.name, nameStyle, onCard,
                            modifier = if (active && canChoose) {
                                Modifier
                                    .touchTarget()
                                    .focusRequester(nameFocus)
                                    .focusProperties { right = configureFocus; down = lineFocus }
                                    .clip(FrostRadius.chip)
                                    .clickable(
                                        onClickLabel = stringResource(R.string.home_subscription_choose),
                                        role = Role.Button,
                                        onClick = actions.onChooseSubscription,
                                    )
                            } else {
                                Modifier
                            },
                            chevron = canChoose,
                        )
                        if (card.isManual) {
                            Text(
                                stringResource(R.string.home_manual_group),
                                style = MaterialTheme.typography.bodySmall,
                                color = muted,
                            )
                        }
                    }
                    // Laid out whenever there is a message, shown or not: the name must not wrap again when
                    // the page finds or loses room for the message.
                    if (hasMessage) {
                        MessageButton(
                            card, visible = active && messageHidden, color = onCard,
                            onRead = { actions.onReadMessage(card.id) },
                        )
                    }
                    ConfigureChip(
                        name = card.name,
                        onConfigure = { actions.onConfigure(card.id) },
                        color = onCard,
                        modifier = Modifier
                            .touchTarget()
                            .alpha(if (active) 1f else 0f)
                            .focusRequester(configureFocus)
                            .focusProperties { down = lineFocus },
                        enabled = active,
                        labelled = labelled,
                    )
                }
            }
            SubscriptionFigures(card, onCard, muted, small = squeeze == HomeCardSqueeze.FIGURE)
            StatusPanel(
                connection = connection,
                cardColor = surface,
                accent = accent,
                muted = muted,
                serverSizer = serverSizer,
                pressed = pressed,
                active = active,
                undoMillis = undoMillis,
                lineModifier = Modifier.focusRequester(lineFocus).focusProperties { up = first },
                actions = actions,
            )
        }
    }
}

/** A soft light that spreads from the finger, instead of a ripple that would fight the press scale. */
@Composable
private fun Modifier.pressGlow(source: InteractionSource): Modifier {
    val spread = remember { Animatable(1f) }
    var centre by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                centre = interaction.pressPosition
                scope.launch {
                    spread.snapTo(0f)
                    spread.animateTo(1f, tween(HOME_MOTION_EVENT_MS))
                }
            }
        }
    }
    return drawBehind {
        val t = spread.value
        if (t >= 1f) return@drawBehind
        val radius = 180.dp.toPx() * (0.2f + 1.1f * t)
        val alpha = 0.24f * if (t < 0.35f) t / 0.35f else (1f - t) / 0.65f
        drawCircle(
            Brush.radialGradient(0f to Color.White.copy(alpha = alpha), 1f to Color.Transparent, center = centre, radius = radius),
            radius, centre,
        )
    }
}

/**
 * A full touch target that takes only the height of its content: the rest reaches over the neighbours instead
 * of standing as an empty strip between them.
 */
private fun Modifier.touchTarget(): Modifier = layout { measurable, constraints ->
    val least = FrostSpacing.touchTarget.roundToPx()
    val target = measurable.measure(constraints.copy(minHeight = least.coerceAtMost(constraints.maxHeight)))
    // A two-line name is taller than the target and keeps its height; anything lower counts as one line.
    val height = if (target.height > least) target.height else (least * 2) / 3
    layout(target.width, height) { target.place(0, (height - target.height) / 2) }
}

@Composable
private fun CardName(name: String, style: TextStyle, color: Color, modifier: Modifier, chevron: Boolean) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            modifier = Modifier.weight(1f, fill = false),
            style = style,
            color = color,
            maxLines = NAME_LINES,
            overflow = TextOverflow.Ellipsis,
        )
        if (chevron) {
            Icon(painterResource(R.drawable.ic_chevron_right_24dp), null, Modifier.size(NAME_CHEVRON), tint = color)
        }
    }
}

/** The "i" of a provider message the page has no room for; a dot marks a text nobody has opened yet. */
@Composable
private fun MessageButton(card: HomeCard, visible: Boolean, color: Color, onRead: () -> Unit) {
    var open by rememberSaveable(card.id) { mutableStateOf(false) }
    val title = stringResource(R.string.home_announce_title)
    val fresh = stringResource(R.string.home_announce_new)
    Box(
        Modifier
            .touchTarget()
            .size(FrostSpacing.touchTarget)
            .alpha(if (visible) 1f else 0f)
            .then(
                if (visible) {
                    Modifier
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = stringResource(R.string.home_announce_open),
                            role = Role.Button,
                            onClick = { open = true; onRead() },
                        )
                        .semantics { if (card.announceUnread) stateDescription = fresh }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_about_24dp), contentDescription = title, tint = color, modifier = Modifier.size(24.dp))
        if (card.announceUnread) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(FrostSpacing.s)
                    .size(9.dp)
                    .background(LocalStatusColors.current.warning.chip, CircleShape),
            )
        }
    }
    if (open) {
        FrostModal(title = title, onDismiss = { open = false }) {
            SelectionContainer { Text(card.announce.orEmpty(), style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

/**
 * What is left of the subscription: the number, then a caption above each rail. It is one reading of its own
 * for TalkBack and carries no action.
 *
 * Both rails are drawn on every card with figures, empty when there is nothing to measure: a missing rail
 * changed the height between subscriptions and read as another widget.
 */
@Composable
private fun SubscriptionFigures(card: HomeCard, onAccent: Color, muted: Color, small: Boolean) {
    val info = card.info
    if (info == null) {
        Text(stringResource(R.string.home_traffic_unknown), style = MaterialTheme.typography.bodyMedium, color = muted)
        return
    }
    val limited = info.totalBytes > 0L
    val figure = if (limited) info.remainingBytes else info.usedBytes
    val shown by animateFloatAsState(figure.toFloat(), tween(HOME_MOTION_EVENT_MS), label = "trafficFigure")
    val number = trafficAmount(if (shown == figure.toFloat()) figure else shown.toLong())
    val numberStyle = if (small) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall
    val captionStyle = MaterialTheme.typography.bodyMedium
    val caption = if (limited) {
        stringResource(R.string.home_traffic_left_of, trafficAmount(info.totalBytes))
    } else {
        stringResource(R.string.home_traffic_used_unlimited)
    }
    val exhausted = stringResource(R.string.home_traffic_exhausted)
    val expire = info.expireMillis
    val expiry = when {
        expire == null -> stringResource(R.string.home_expire_none)
        else -> stringResource(R.string.home_expire_until, formatHomeDate(expire))
    }
    val expired = stringResource(R.string.home_expired_on, formatHomeDate(expire ?: 0L))

    Column(
        Modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fit = rememberHomeTextFit()
            val width = maxWidth
            val target = trafficAmount(figure)
            val numberFit = remember(fit, target, numberStyle, width) { fit.shrunk(listOf(target), numberStyle, width) ?: numberStyle }
            val captionWidth = maxOf(
                fit.width(caption, captionStyle), fit.width(exhausted, captionStyle.copy(fontWeight = FontWeight.SemiBold)) + FrostSpacing.s * 2,
            )
            val beside = fit.width(target, numberFit) + FrostSpacing.s + captionWidth <= width
            val figureText = @Composable { modifier: Modifier ->
                Text(number, modifier, style = numberFit, color = onAccent, maxLines = 1, softWrap = false)
            }
            if (beside) {
                Row(horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
                    figureText(Modifier.alignByBaseline())
                    FigureCaption(caption, exhausted, card.trafficExhausted, captionStyle, muted, Modifier.alignByBaseline())
                }
            } else {
                Column {
                    figureText(Modifier)
                    FigureCaption(caption, exhausted, card.trafficExhausted, captionStyle, muted, Modifier)
                }
            }
        }
        // White is what is left, as in the line of the expiry below.
        FigureRail(info.trafficFraction?.let { 1f - it } ?: 0f, onAccent)
        FigureCaption(
            expiry, expired, info.expired, captionStyle, muted, Modifier.padding(top = homeGap(FrostSpacing.xs, 0.dp)),
        )
        FigureRail(subscriptionExpiryProgress(expire, info.expired, System.currentTimeMillis()) ?: 0f, onAccent)
    }
}

/** A caption that turns into a danger chip; the place fits both, so the card does not move. */
@Composable
private fun FigureCaption(
    text: String,
    danger: String,
    isDanger: Boolean,
    style: TextStyle,
    muted: Color,
    modifier: Modifier,
) {
    val role = LocalStatusColors.current.danger
    val strong = style.copy(fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(modifier) {
        val fit = rememberHomeTextFit()
        val height = maxOf(
            fit.height(text, style, maxWidth, maxLines = 2),
            fit.height(danger, strong, maxWidth - FrostSpacing.s * 2, maxLines = 2),
        )
        Box(Modifier.heightIn(min = height), contentAlignment = Alignment.CenterStart) {
            if (isDanger) {
                Text(
                    danger,
                    Modifier.clip(FrostRadius.chip).background(role.chip).padding(horizontal = FrostSpacing.s),
                    style = strong, color = role.onChip, maxLines = 2,
                )
            } else {
                Text(text, style = style, color = muted, maxLines = 2)
            }
        }
    }
}

/** One of the two rails. The caption above says the same in words, so TalkBack does not get it twice. */
@Composable
private fun FigureRail(fraction: Float, color: Color) {
    val shown by animateFloatAsState(
        fraction.coerceIn(0f, 1f), tween(HOME_MOTION_EVENT_MS, easing = FastOutSlowInEasing), label = "figureRail",
    )
    LinearProgressIndicator(
        progress = { shown },
        modifier = Modifier.fillMaxWidth().height(HOME_FIGURE_BAR_HEIGHT).clip(FrostRadius.pill).clearAndSetSemantics {},
        color = color,
        trackColor = Color.White.copy(alpha = 0.28f),
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

/**
 * The power control, the state in a chip and the line under it: the server, or what the state offers instead.
 *
 * The chip and the line are one button as wide as their text, so the circle and the rest of the panel stay with
 * the card's toggle. The chip brings its own background: a status colour straight on an accent is unreadable.
 */
@Composable
private fun StatusPanel(
    connection: HomeConnection,
    cardColor: Color,
    accent: Color,
    muted: Color,
    serverSizer: String?,
    pressed: Boolean,
    active: Boolean,
    undoMillis: Long,
    lineModifier: Modifier,
    actions: HomeCardActions,
) {
    val status = connection.status
    val roles = LocalStatusColors.current
    val (chipTarget, chipContent) = when (status) {
        HomeStatus.CONNECTED -> roles.success.chip to roles.success.onChip
        HomeStatus.DISCONNECTED -> Color.Black.copy(alpha = 0.22f) to ACCENT_ON_PAGE
        HomeStatus.FAILED, HomeStatus.LOST, HomeStatus.NEEDS_PERMISSION -> roles.danger.chip to roles.danger.onChip
        else -> roles.warning.chip to roles.warning.onChip
    }
    val chip by animateColorAsState(chipTarget, HomeMotionEmphasisColorSpec, label = "statusChip")
    val panel by animateColorAsState(heroPanelTint(status.isLit), HomeMotionEmphasisColorSpec, label = "statusPanel")

    val haptic = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }
    val seen = remember { arrayOf(status) }
    LaunchedEffect(status) {
        val came = seen[0] != status
        seen[0] = status
        if (!came || !active) return@LaunchedEffect
        if (status == HomeStatus.CONNECTED) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        if (status == HomeStatus.FAILED || status == HomeStatus.LOST) {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
            shake.animateTo(0f, keyframes {
                durationMillis = HOME_MOTION_MAX_MS
                -5f at 64
                4f at 144
                -2f at 224
            })
        }
    }

    FrostSurface(
        colors = FrostSurfaceColors(panel, ACCENT_ON_PAGE),
        shape = FrostRadius.inner,
        modifier = Modifier.graphicsLayer { translationX = shake.value.dp.toPx() },
    ) {
        BoxWithConstraints {
            val fit = rememberHomeTextFit()
            val states = HomeStatus.entries.map { stringResource(homeStatusLabelRes(it)) }
            val fullStyle = MaterialTheme.typography.labelLarge
            val pad = homeGap(FrostSpacing.m, FrostSpacing.s)
            fun room(power: Dp) = maxWidth - FrostSpacing.m * 3 - power
            val chipPads = FrostSpacing.s * 2
            // Every state is measured, not the current one: neither the circle nor the text may change size with it.
            val narrow = states.any { fit.width(it, fullStyle) > room(POWER_DIAMETER) - chipPads }
            val textRoom = room(if (narrow) FrostSpacing.touchTarget else POWER_DIAMETER)
            val chipStyle = remember(fit, states, fullStyle, textRoom) {
                fit.shrunk(states, fullStyle, textRoom - chipPads) ?: fullStyle.copy(fontSize = MaterialLabelFloor)
            }
            val chipHeight = remember(fit, states, chipStyle, textRoom) {
                states.maxOf { fit.height(it, chipStyle, textRoom - chipPads, maxLines = 2) }
            }
            val lineStyle = MaterialTheme.typography.bodySmall
            val offers = HomeLine.entries.mapNotNull { line -> homeLineRes(line)?.let { stringResource(it) } }
            val lineRoom = textRoom - LINE_CHEVRON - FrostSpacing.xs
            // What to do must be readable whole; only a name may end in an ellipsis.
            val actionStyle = remember(fit, offers, lineRoom, lineStyle) {
                val full = lineStyle.copy(fontWeight = FontWeight.SemiBold)
                fit.shrunk(offers, full, lineRoom, maxLines = 2) ?: full.copy(fontSize = MaterialLabelFloor)
            }
            val noServer = stringResource(R.string.home_server_choose)
            val lineHeight = remember(fit, offers, serverSizer, lineRoom, lineStyle, actionStyle) {
                maxOf(
                    offers.maxOf { fit.height(it, actionStyle, lineRoom, maxLines = 2) },
                    fit.height(serverSizer ?: noServer, lineStyle, lineRoom, maxLines = 2),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = FrostSpacing.m, vertical = pad),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
            ) {
                FrostPowerControl(
                    status = status,
                    accent = accent,
                    undoMillis = undoMillis,
                    pressed = pressed,
                    compact = narrow,
                    modifier = if (active) {
                        Modifier.onGloballyPositioned { actions.onPowerPlaced(it.boundsInRoot().center) }
                    } else {
                        Modifier
                    },
                )
                val line = homeLine(status)
                val offer = homeLineRes(line)?.let { stringResource(it) }
                val server = connection.serverName?.takeIf { it.isNotBlank() }
                val text = offer ?: server ?: if (active) noServer else ""
                val spoken = if (offer == null && server != null) stringResource(R.string.home_server_named, server) else text
                val label = stringResource(homeLineActionRes(line))
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .then(
                            if (active) {
                                lineModifier
                                    .clip(FrostRadius.chip)
                                    .clickable(onClickLabel = label, role = Role.Button) { actions.onLine(line) }
                                    .semantics { contentDescription = spoken }
                            } else {
                                Modifier
                            },
                        )
                        .heightIn(min = FrostSpacing.touchTarget),
                    verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs, Alignment.CenterVertically),
                ) {
                    Box(Modifier.heightIn(min = chipHeight + FrostSpacing.xxs * 2), contentAlignment = Alignment.CenterStart) {
                        Text(
                            stringResource(homeStatusLabelRes(status)),
                            style = chipStyle,
                            color = readableHomeText(chipContent, chip.compositeOver(panel.compositeOver(cardColor))),
                            modifier = Modifier
                                // The card itself speaks the state.
                                .clearAndSetSemantics {}
                                .clip(FrostRadius.chip)
                                .background(chip)
                                .padding(horizontal = FrostSpacing.s, vertical = FrostSpacing.xxs),
                            maxLines = 2,
                        )
                    }
                    Box(Modifier.heightIn(min = lineHeight).clearAndSetSemantics {}, contentAlignment = Alignment.CenterStart) {
                        PanelLine(
                            text = text,
                            style = if (offer == null) lineStyle else actionStyle.copy(textDecoration = TextDecoration.Underline),
                            color = muted,
                            delayMillis = connection.delayMillis.takeIf { offer == null && server != null },
                            chevron = active && homeLineOpens(line),
                        )
                    }
                }
            }
        }
    }
}

/** The text a state offers instead of the server name; null for the name itself. */
private fun homeLineRes(line: HomeLine): Int? = when (line) {
    HomeLine.SERVERS -> null
    HomeLine.CANCEL -> R.string.home_line_cancel
    HomeLine.UNDO -> R.string.home_undo
    HomeLine.OTHER_SERVER -> R.string.home_line_other_server
    HomeLine.NETWORK_CHANGED -> R.string.home_line_network
    HomeLine.REASON -> R.string.home_line_reason
    HomeLine.ALLOW -> R.string.home_line_allow
}

private fun homeLineActionRes(line: HomeLine): Int = when (line) {
    HomeLine.SERVERS, HomeLine.OTHER_SERVER, HomeLine.NETWORK_CHANGED -> R.string.home_servers_show
    HomeLine.CANCEL -> R.string.home_power_cancel
    HomeLine.UNDO -> R.string.home_undo
    HomeLine.REASON -> R.string.home_announce_open
    HomeLine.ALLOW -> R.string.home_line_allow
}

/** Whether the line opens a window, which the chevron promises. */
private fun homeLineOpens(line: HomeLine): Boolean = line != HomeLine.CANCEL && line != HomeLine.UNDO

/** The smallest chip and action, for a panel too narrow for one line at any size. */
private val MaterialLabelFloor = 10.sp

/** One line of the panel. The delay gives way when the name would wrap or be cut beside it. */
@Composable
private fun PanelLine(text: String, style: TextStyle, color: Color, delayMillis: Long?, chevron: Boolean) {
    val fit = rememberHomeTextFit()
    val ping = delayMillis?.takeIf { it > 0L }?.let { stringResource(R.string.server_test_delay_value, it) }
    BoxWithConstraints {
        val room = maxWidth - LINE_CHEVRON - FrostSpacing.xs
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs)) {
            Text(
                text, Modifier.weight(1f, fill = false),
                style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (ping != null && fit.width(text, style) + FrostSpacing.xs + fit.width(ping, style) <= room) {
                Text(ping, style = style, color = color, maxLines = 1)
            }
            if (chevron) {
                Icon(painterResource(R.drawable.ic_chevron_right_24dp), null, Modifier.size(LINE_CHEVRON), tint = color)
            }
        }
    }
}
