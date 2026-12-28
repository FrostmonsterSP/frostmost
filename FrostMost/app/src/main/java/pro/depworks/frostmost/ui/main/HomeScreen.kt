package pro.depworks.frostmost.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.toSize
import pro.depworks.frostmost.ui.main.scene.rememberSceneBackdrop
import pro.depworks.frostmost.ui.compose.ThemeManager
import pro.depworks.frostmost.ui.compose.LocalFrostBackdrop
import pro.depworks.frostmost.handler.SubscriptionInfoParser
import pro.depworks.frostmost.ui.compose.FrostConfirmModal
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.HOME_MOTION_EVENT_MS
import pro.depworks.frostmost.ui.compose.LocalAppSnackbar
import pro.depworks.frostmost.ui.main.scene.HomeScene
import pro.depworks.frostmost.ui.main.scene.HomeSceneKind
import pro.depworks.frostmost.ui.main.scene.SceneFade
import pro.depworks.frostmost.ui.main.scene.resolveScene
import kotlin.math.hypot
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import pro.depworks.frostmost.ui.compose.FrostWindowClass
import pro.depworks.frostmost.ui.compose.FrostWindowColors
import pro.depworks.frostmost.ui.compose.LocalFrostWindowClass
import pro.depworks.frostmost.ui.compose.frostWindowClass
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import java.text.DateFormat
import java.util.Date
import kotlin.math.sqrt
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.HomeMotionEmphasisColorSpec
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.LocalFrostWindowColors
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.compose.frostActionColors
import pro.depworks.frostmost.ui.compose.frostNeutralWindowColors
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.frostRaisedColors

/**
 * Home screen of the fork: which subscription, whether the VPN is on, and how to turn it on.
 * Durable state comes from [MainViewModel]; menus are local.
 *
 * One page for every window: the top bar, the picture, then the configuration rows, the card and its actions in
 * one column. A phone held upright keeps that column at the bottom edge ([homeBlocksAtBottom]), any other window centres it together with the picture. In a
 * window too low for the column the card and its actions take the right half and the picture with the rows the left one
 * ([homeBesideCard]). The page never
 * scrolls: what gives way after that is the order of [HomeFit], and then the scale ([homeShrink]).
 *
 * No message moves the card. A problem is told where it belongs: in the status and the line of the card, in the
 * figures, or in the button that solves it.
 */
@Composable
internal fun HomeScreen(
    navigator: FrostNavigator,
    mainViewModel: MainViewModel,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
    onEditSubscription: (String) -> Unit,
    /** The rules and the apps belong to a group, so their screens open for one. */
    onOpenForGroup: (MainDestination, groupId: String) -> Unit,
    onAddRoutingRule: (groupId: String) -> Unit,
) {
    val latest = mainViewModel.uiState.collectAsStateWithLifecycle()
    // This page shows no progress of a server check, which changes many times a second.
    val uiState by remember {
        derivedStateOf {
            latest.value.let { if (it.status is MainStatus.TestProgress) it.copy(status = MainStatus.Testing) else it }
        }
    }
    val isLoading by mainViewModel.isLoading.collectAsStateWithLifecycle()
    val cards = remember(uiState.groups, uiState.subscriptionUrls) {
        buildHomeCards(uiState.groups, uiState.subscriptionUrls, System.currentTimeMillis())
    }
    val shownId = displayedCardId(cards, uiState.selectedGroupId)
    val card = cards.firstOrNull { it.id == shownId }
    val servers = remember(uiState.selectedGroupId) {
        mainViewModel.serverGroupState(uiState.selectedGroupId)
    }.collectAsStateWithLifecycle()
    // Name and ping of the chosen server alone: the other rows change during a check too.
    val chosenServer by remember(servers, uiState.selectedGuid) {
        derivedStateOf {
            servers.value.rows.firstOrNull { it.guid == uiState.selectedGuid }?.let { it.remarks to it.testDelayMillis }
        }
    }
    val serverName = chosenServer?.first
    // The ping of the chosen server as last measured, so the card shows a value without waiting for
    // a test run from this screen. A fresh test of the current server replaces it.
    val storedDelay = chosenServer?.second
    val delay = (uiState.status as? MainStatus.ConnectionTest)?.result?.delayMillis
        ?: storedDelay?.takeIf { it > 0L }
    val connection = HomeConnection(
        status = homeStatus(
            isRunning = uiState.isRunning,
            isConnecting = uiState.isConnecting,
            isRecovering = uiState.isRecovering,
            undoPending = uiState.undoTargetId != null,
            check = uiState.serverCheck,
            issue = uiState.connectionIssue,
        ),
        serverName = serverName,
        delayMillis = delay,
    )

    val dark = LocalDarkTheme.current
    val storedScene by ThemeManager.homeScene.collectAsStateWithLifecycle()
    val accent = card?.let { Color(accentColor(it.accent, dark)) } ?: MaterialTheme.colorScheme.primary
    val neutralPage = frostPageColors()
    val lit = card != null && connection.status.isLit
    // The accent the page was filled with: it stays while the light goes out, whatever card is shown by then.
    var litAccent by remember { mutableStateOf(accent) }
    LaunchedEffect(lit, accent) { if (lit) litAccent = accent }
    val filled = if (lit) accent else litAccent
    val flood = animateFloatAsState(
        if (lit) 1f else 0f, tween(HOME_MOTION_EVENT_MS, easing = FastOutSlowInEasing), label = "homeFlood",
    )
    // The neutral blocks are opaque and read over the accent; the texts on the page itself stand in the part
    // the light reaches last, so the colours change once most of the page is filled.
    val flooded by remember { derivedStateOf { flood.value >= FLOOD_TURN } }
    val onAccent = flooded && supportsHomeAccentColors(filled)
    val page = if (flooded) FrostSurfaceColors(filled, readableHomeText(ACCENT_ON_PAGE, filled)) else neutralPage
    // While connected, a screen is filled with the colour of the subscription it is about, any other with the one of the app.
    val brand = brandAccent()
    val screenAccent = cards.firstOrNull { it.id == navigator.group }?.let { Color(accentColor(it.accent, dark)) } ?: brand
    val atHome = navigator.isHome
    val shownPage = if (atHome || !flooded) page else FrostSurfaceColors(screenAccent, ACCENT_ON_PAGE)
    val rail = animateColorAsState(shownPage.container, HomeMotionEmphasisColorSpec, label = "homeRailColor")
    val powerCentre = remember { mutableStateOf(Offset.Unspecified) }
    SystemBarIcons(darkIcons = shownPage.content.luminance() < 0.5f)

    val snackbar = LocalAppSnackbar.current
    DisposableEffect(snackbar, navigator.selected) {
        // The bottom edge is where the power control is: a message must not cover it.
        snackbar.atTop = navigator.selected == null
        onDispose { snackbar.atTop = false }
    }

    // Every rememberSaveable of the screen lives above the early returns below: the downloading and
    // first-run branches skip the rest of the composable, and a slot created on only one side of
    // that branch would be a different slot each time the state flipped.
    val windowSize = LocalWindowInfo.current.containerSize
    val windowClass = with(LocalDensity.current) { frostWindowClass(windowSize.width.toDp()) }
    val wide = windowSize.width > windowSize.height
    val atBottom = with(LocalDensity.current) { homeBlocksAtBottom(windowSize.width.toDp(), windowSize.height.toDp()) }
    // A window takes the colours of the page under it. Without a card its accent is the one of the app.
    val scheme = MaterialTheme.colorScheme
    val danger = LocalStatusColors.current.danger
    val windowAccent = if (card != null) accent else brand
    val pageAccent = if (atHome) filled.takeIf { onAccent } else screenAccent.takeIf { flooded }
    val windowColors = remember(pageAccent, windowAccent, scheme, danger, dark) {
        if (pageAccent != null) FrostWindowColors(homeWindowScheme(scheme, pageAccent, danger), pageAccent, onAccent = true)
        else frostNeutralWindowColors(scheme, windowAccent, dark)
    }
    val addLabelled = with(LocalDensity.current) { homeAddIsLabelled(windowSize.width.toDp(), fontScale) }
    CompositionLocalProvider(
        LocalFrostWindowClass provides windowClass,
        LocalFrostWindowColors provides windowColors,
        LocalFrostBackdrop provides rememberSceneBackdrop(),
        LocalHomeAddLabelled provides addLabelled,
    ) {
        var sheet by rememberSaveable { mutableStateOf<HomeSheet?>(null) }
        // A clipboard, QR or file result arrives after the Add sheet closed: reopen it with the text and its type.
        LaunchedEffect(uiState.importDraft) { if (uiState.importDraft != null) sheet = HomeSheet.Add }
        HomeSheetHost(
            sheet = sheet,
            onSheetChange = {
                sheet = it
                if (it != HomeSheet.Add) onAction(MainAction.ClearImportDraft)
            },
            pendingRules = uiState.pendingRules,
            importDraft = uiState.importDraft,
            importDraftFailure = uiState.importDraftFailure,
            onAction = onAction,
            onNavigate = onNavigate,
        )

        var choosingSubscription by rememberSaveable { mutableStateOf(false) }
        if (choosingSubscription && shownId != null) {
            SubscriptionsWindow(
                cards, shownId,
                onSwitch = { id -> onAction(MainAction.SwitchSubscription(id, shownId)) },
                onManage = { onNavigate(MainDestination.Subscriptions) },
                onDismiss = { choosingSubscription = false },
            )
        }

        val dialogs = rememberHomeDialogs(onAction)
        dialogs.Show(qrBitmap = uiState.shareQRCodeBitmap)

        // Hosted here, not in the rows: the window and its search text outlive the page that opened them.
        val displayedGroup = shownId ?: uiState.selectedGroupId
        var serversWindowGroup by rememberSaveable { mutableStateOf<String?>(null) }
        serversWindowGroup?.let { groupId ->
            if (groupId == displayedGroup) {
                ServersWindow(
                    groupId, mainViewModel, uiState.selectedGuid, uiState.isTesting, uiState.isRunning, dialogs, onAction,
                    staleSince = uiState.updateIssue?.takeIf { it.groupId == groupId },
                    onDismiss = { serversWindowGroup = null },
                )
            } else if (uiState.groups.isNotEmpty()) {
                LaunchedEffect(groupId, displayedGroup) { serversWindowGroup = null }
            }
        }
        (uiState.importState as? HomeImportState.Confirm)?.let { HomeLinkConfirm(it, onAction) }

        // By subscription id: a card swiped away must not leave its window over another one.
        var messageWindow by rememberSaveable { mutableStateOf<String?>(null) }
        // The window hangs under the top bar, over the page: the picture and the card must not move for a message.
        var topBar by remember { mutableStateOf<Rect?>(null) }
        val bar = topBar
        if (bar != null && messageWindow == card?.id.orEmpty()) {
            FrostModal(
                title = stringResource(R.string.home_announce_title),
                onDismiss = { messageWindow = null },
                anchor = bar,
            ) {
                val text = card?.announce ?: stringResource(R.string.home_announce_empty)
                SelectionContainer { Text(text, style = MaterialTheme.typography.bodyLarge) }
            }
        }

        var showReason by rememberSaveable { mutableStateOf(false) }
        uiState.connectionIssue?.takeIf { showReason }?.let { issue ->
            IssueWindow(
                issue = issue,
                canUpdate = card != null && !card.isManual,
                onUpdateAndRetry = { onAction(MainAction.UpdateAndRetry) },
                onRetry = { onAction(MainAction.ToggleService) },
                onOtherServer = { serversWindowGroup = displayedGroup },
                onCopyReport = { onAction(MainAction.CopyIssueReport(issue)) },
                onDismiss = { showReason = false },
            )
        }
        if (uiState.vpnExplanation) {
            FrostConfirmModal(
                title = stringResource(R.string.home_permission_title),
                message = stringResource(R.string.home_permission_text),
                confirmLabel = stringResource(R.string.home_permission_continue),
                onConfirm = { onAction(MainAction.RequestVpnPermission) },
                onDismiss = { onAction(MainAction.DismissVpnExplanation) },
            )
        }

        // The top bar of the open screen: the home one is measured, any other stands at the top of its page. The update
        // screen tells about the release itself.
        var sectionBar by remember { mutableStateOf<Rect?>(null) }
        AppUpdateHost(
            uiState.appUpdate, quiet = uiState.importState is HomeImportState.Idle && !navigator.isCheckingUpdate, anchor = { if (atHome) topBar else sectionBar }, onAction,
        )

        FrostRailHost(
            wide = windowClass != FrostWindowClass.Compact,
            selected = navigator.selected,
            page = shownPage,
            ground = { rail.value },
            onAccent = pageAccent != null,
            onNavigate = { if (it == null) navigator.home() else onNavigate(it) },
            onUpdateAll = { onAction(MainAction.UpdateAllSubscriptions) },
            onAdd = { sheet = HomeSheet.Add },
        ) {
            val statusBar = WindowInsets.statusBars
            val density = LocalDensity.current
            navigator.Content(uiState.selectedGuid.takeIf { uiState.isRunning }, windowColors, Modifier.onGloballyPositioned {
                val high = statusBar.getTop(density) + with(density) { SECTION_BAR_HEIGHT.toPx() }
                sectionBar = Rect(it.positionOnScreen(), Size(it.size.width.toFloat(), high))
            }) {
                // Downloading replaces the page (never an empty home); first run shows only its form.
                if (uiState.importState is HomeImportState.Downloading) {
                    HomeDownloading()
                    return@Content
                }
                val serverCount = uiState.serverCount
                if (serverCount != null && shouldShowFirstRun(cards, serverCount)) {
                    HomeFirstRun(
                        failed = uiState.importState as? HomeImportState.Failed,
                        onAction = onAction,
                        onOtherWays = { sheet = HomeSheet.AddWithoutInput },
                    )
                    return@Content
                }

                val cardActions = HomeCardActions(
                    onToggle = { onAction(MainAction.ToggleService) },
                    onLine = { line ->
                        when (line) {
                            HomeLine.SERVERS, HomeLine.OTHER_SERVER, HomeLine.NETWORK_CHANGED ->
                                serversWindowGroup = displayedGroup
                            HomeLine.CANCEL, HomeLine.ALLOW -> onAction(MainAction.ToggleService)
                            HomeLine.UNDO -> onAction(MainAction.UndoSwitch)
                            HomeLine.REASON -> showReason = true
                        }
                    },
                    onChooseSubscription = { choosingSubscription = true },
                    onConfigure = onEditSubscription,
                    onPowerPlaced = { powerCentre.value = it },
                )
                val progress = uiState.updateProgress
                HomePullToUpdate(
                    // One update at a time: a pull during the update of one card would do nothing.
                    enabled = cards.any { !it.isManual } && (progress == null || progress.isAll),
                    updating = progress?.isAll == true && !progress.done,
                    colors = if (onAccent) FrostSurfaceColors(ACCENT_ON_PAGE, filled) else frostActionColors(enabled = true),
                    onUpdate = { onAction(MainAction.UpdateAllSubscriptions) },
                ) {
                    HomePageLayout(
                        neutral = neutralPage.container,
                        filled = filled,
                        flood = { flood.value },
                        floodCentre = { powerCentre.value },
                        atBottom = atBottom,
                        wide = wide,
                        picture = { beside ->
                            val kind = resolveScene(storedScene)
                            if (card != null) {
                                HomeScene(
                                    kind = kind,
                                    status = connection.status,
                                    accent = accent,
                                    page = neutralPage.container,
                                    dark = dark,
                                    seed = card.id.hashCode(),
                                    fade = when {
                                        beside -> SceneFade.SIDES
                                        kind == HomeSceneKind.BRIDGE || kind == HomeSceneKind.AURORA -> SceneFade.BOTTOM
                                        else -> SceneFade.NONE
                                    },
                                    modifier = Modifier.homePictureControl(
                                        connection = connection,
                                        ring = page.content,
                                        onToggle = cardActions.onToggle,
                                        onServers = { cardActions.onLine(HomeLine.SERVERS) },
                                    ),
                                )
                            }
                        },
                        header = {
                            HomeTopBar(
                                modifier = Modifier.onGloballyPositioned { topBar = Rect(it.positionOnScreen(), it.size.toSize()) },
                                page = page,
                                onAccent = onAccent,
                                onAdd = { sheet = HomeSheet.Add },
                                onMore = { sheet = HomeSheet.More },
                                unread = card?.announceUnread == true,
                                onMessage = {
                                    messageWindow = card?.id.orEmpty()
                                    card?.let { onAction(MainAction.ReadMessage(it.id)) }
                                },
                            )
                        },
                        rows = { low ->
                            HomeConfigurationList(
                                low = low,
                                // The card on screen, so the list always matches it; with no card at all the
                                // stored selection is the only group there is to show.
                                groupId = displayedGroup,
                                onOpenApps = { onOpenForGroup(MainDestination.PerAppProxy, displayedGroup) },
                                onOpenRouting = { onOpenForGroup(MainDestination.Routing, displayedGroup) },
                                // Routing needs a card: with no subscription there is no preset to change.
                                routingAvailable = card != null,
                                onAction = onAction,
                                mainViewModel = mainViewModel,
                                uiState = uiState,
                                dialogs = dialogs,
                                onAddOwnRules = { onAddRoutingRule(displayedGroup) },
                                // The same flag every other block reads, passed rather than derived again:
                                // with the scheme's opaque surface the rows read as holes in the accent.
                                onAccent = onAccent,
                            )
                        },
                        card = { squeeze ->
                            if (card == null) {
                                HomeEmpty(onAdd = { sheet = HomeSheet.Add })
                            } else {
                                HomeSubscription(
                                    cards = cards,
                                    card = card,
                                    connection = connection,
                                    onAccent = onAccent,
                                    squeeze = squeeze,
                                    undoMillis = uiState.undoMillis,
                                    onSwitch = { id -> onAction(MainAction.SwitchSubscription(id, card.id)) },
                                    actions = cardActions,
                                )
                            }
                        },
                        actions = { bare ->
                            if (card != null) {
                                HomeActionRow(
                                    card = card,
                                    updateFailed = uiState.updateIssue?.groupId == card.id,
                                    progress = progress?.takeIf { it.isAll || it.groupId == card.id },
                                    bare = bare,
                                    accent = accent,
                                    onAccent = onAccent,
                                    onUpdate = { onAction(MainAction.UpdateCard(card.id)) },
                                    onOpenLink = { url -> onAction(MainAction.OpenSubscriptionLink(url)) },
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * The name of the app, the menu, the bell of the provider's message and "Add". The state of the connection is the
 * card's to tell. "Add" has its label only where [homeAddIsLabelled] allows it and the name fits beside it; the name is
 * only made smaller, and leaves when it does not fit even then.
 */
@Composable
private fun HomeTopBar(
    page: FrostSurfaceColors,
    onAccent: Boolean,
    onAdd: () -> Unit,
    onMore: () -> Unit,
    unread: Boolean,
    onMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(R.string.app_name)
    val full = MaterialTheme.typography.titleLarge
    val fit = rememberHomeTextFit()
    val addLabel = fit.width(stringResource(R.string.home_add), MaterialTheme.typography.labelMedium)
    val branded = LocalFrostWindowClass.current == FrostWindowClass.Compact
    BoxWithConstraints(modifier) {
        val room = maxWidth - FrostSpacing.screenH * 2 - FrostSpacing.touchTarget - FrostSpacing.m -
            (if (branded) FrostSpacing.touchTarget + FrostSpacing.m else 0.dp) -
            // The bell.
            (FrostSpacing.touchTarget + FrostSpacing.m)
        val addGrowth = ADD_GLYPH + FrostSpacing.xs + addLabel + FrostSpacing.m * 2 - FrostSpacing.touchTarget
        val labelled = LocalHomeAddLabelled.current && fit.width(name, full) + addGrowth <= room
        val style = fit.shrunk(listOf(name), full, room)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.screenH, vertical = homeGap(FrostSpacing.s, FrostSpacing.xs)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
        ) {
            if (branded) MenuButton(homePlateColors(onAccent, frostRaisedColors()), onClick = onMore)
            if (style != null) {
                Text(name, Modifier.weight(1f), style = style, color = page.content, maxLines = 1)
            } else {
                Spacer(Modifier.weight(1f))
            }
            MessageBell(onAccent, unread, onMessage)
            AddButton(onAccent = onAccent, labelled = labelled, onClick = onAdd)
        }
    }
}

/** The row of the top bar of a screen behind the home one, under the status bar. */
private val SECTION_BAR_HEIGHT = 64.dp

/** The narrowest window that writes "Add" out, at the normal text size. */
private val ADD_LABEL_MIN_WIDTH = 720.dp

/**
 * Whether the buttons "Add" of the home screen and its windows are written out. A phone held upright, a small window on
 * its side and large text get the icon alone, everywhere at once: large text makes a window as narrow as a smaller one.
 */
internal fun homeAddIsLabelled(windowWidth: Dp, fontScale: Float): Boolean = windowWidth / fontScale >= ADD_LABEL_MIN_WIDTH

/** The answer of [homeAddIsLabelled] for the window of the app. */
internal val LocalHomeAddLabelled = staticCompositionLocalOf { false }

/** The glyph beside the "Add" label. */
private val ADD_GLYPH = 18.dp

/**
 * "Add" opens the Add sheet: the one action of the top bar.
 *
 * A filled action on the neutral page, the page's own translucent plate on the accent ([homePlateColors]).
 */
@Composable
private fun AddButton(onAccent: Boolean, labelled: Boolean, onClick: () -> Unit) {
    FrostSurface(
        colors = homePlateColors(onAccent, frostActionColors(enabled = true)),
        modifier = Modifier.defaultMinSize(minHeight = FrostSpacing.touchTarget),
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = stringResource(R.string.home_add),
    ) {
        Row(
            Modifier
                .defaultMinSize(minHeight = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
        ) {
            Icon(
                painterResource(R.drawable.ic_add_24dp),
                contentDescription = if (labelled) null else stringResource(R.string.home_add),
                modifier = Modifier.size(if (labelled) ADD_GLYPH else 24.dp),
            )
            if (labelled) {
                Text(
                    stringResource(R.string.home_add),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Fallback for servers that no group holds: [shouldShowFirstRun] has already claimed the truly empty
 * install, so this screen never means "no subscriptions yet" and must not say so.
 */
@Composable
private fun HomeEmpty(onAdd: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = FrostSpacing.screenH, vertical = FrostSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FrostSpacing.m),
    ) {
        Text(stringResource(R.string.home_empty), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.home_empty_hint), style = MaterialTheme.typography.bodyMedium)
        AddButton(onAccent = false, labelled = LocalHomeAddLabelled.current, onClick = onAdd)
    }
}

/** The widest one column of blocks grows; a wider card would only stretch its rails. */
private val HOME_COLUMN_WIDTH = 720.dp

/**
 * A phone held upright keeps the blocks at the bottom edge, within reach of a thumb. Every other window,
 * a tablet either way up, a television or a phone on its side, has them in the middle.
 */
internal fun homeBlocksAtBottom(width: Dp, height: Dp): Boolean =
    frostWindowClass(width) == FrostWindowClass.Compact && height >= width

/** The narrowest card and the narrowest blocks that can stand beside each other without breaking a name. */
private val HOME_BESIDE_WIDTH = 200.dp

/** Whether a page of [width] has room for the card and the other blocks beside each other. */
internal fun homeHasTwoHalves(width: Dp): Boolean =
    (width - FrostSpacing.screenH * 2 - FrostSpacing.cardGap) / 2 >= HOME_BESIDE_WIDTH

/** The room a column leaves for the picture before the page prefers two halves: a television keeps the column, a phone on its side does not. */
internal val HOME_PICTURE_ROOM = 56.dp

/**
 * Whether the picture and the rows stand beside the card instead of above it: only in a [wide]
 * window, and only when the one column ([columnHeight]) and the [pictureRoom] do not fit in a page of
 * [pageHeight]. The room counts whether a picture is chosen or not, so that setting never moves the blocks.
 */
internal fun homeBesideCard(wide: Boolean, columnHeight: Int, pictureRoom: Int, pageHeight: Int): Boolean =
    wide && columnHeight > 0 && columnHeight + pictureRoom > pageHeight

/** What the page has given up so far to fit without a scroll. */
internal data class HomeFit(
    /** The values of "Rules" and "Apps" have no second line: one that needs it is only spoken. */
    val rowsLow: Boolean = false,
    val card: HomeCardSqueeze = HomeCardSqueeze.NONE,
    /** Three actions under the card are glyphs without labels; one or two keep theirs, which take no height. */
    val bareActions: Boolean = false,
) {
    /**
     * The next thing to give up, or null when only the scale is left. In two halves only the half that lacks
     * height gives way: [rowsTight] is about the rows, [cardTight] about the card and its actions.
     */
    fun next(rowsTight: Boolean, cardTight: Boolean): HomeFit? = when {
        rowsTight && !rowsLow -> copy(rowsLow = true)
        cardTight && card != HomeCardSqueeze.entries.last() -> copy(card = HomeCardSqueeze.entries[card.ordinal + 1])
        cardTight && !bareActions -> copy(bareActions = true)
        else -> null
    }
}

private val PICTURE_LEAST = 40.dp
private val PICTURE_MOST = 440.dp

/** The free place from which a picture is not squeezed, and the gaps around it then. */
private val PICTURE_AIRY = 112.dp
private val PICTURE_AIR = 10.dp

/**
 * The height of the picture in a page of [page] height with [free] left by the blocks; zero for no picture.
 * It takes the free place, up to a share of the page, and is the first thing to give way. [beside] the card there
 * is no share, and no air either: with the rows under it the picture is as high as the other half.
 */
internal fun homePictureHeight(free: Dp, page: Dp, beside: Boolean = false): Dp {
    if (free < PICTURE_LEAST) return 0.dp
    val air = if (beside || free < PICTURE_AIRY) FrostSpacing.xs else PICTURE_AIR
    return minOf(free - air, PICTURE_MOST, if (beside) PICTURE_MOST else maxOf(260.dp, page * 0.38f))
}

/** Every step shrinks by at least this much, so the steps reach the end. */
private const val HOME_SHRINK_STEP = 0.99f

/**
 * The next scale to try for a page of [neededHeight], now drawn at [current], in a page of [pageHeight]; unchanged
 * when it fits. A step goes half of the way: a smaller page wraps fewer lines, so the whole way would shrink too much.
 */
internal fun homeShrink(current: Float, neededHeight: Int, pageHeight: Int): Float =
    if (neededHeight <= pageHeight || pageHeight <= 0) current else current * HOME_SHRINK_STEP * sqrt(pageHeight.toFloat() / neededHeight)

/** The share of the light that turns the colours of the texts over. */
private const val FLOOD_TURN = 0.6f

/** Fills the page with [filled] from the power control, or from the bottom edge while it is not placed yet. */
private fun Modifier.floodedPage(neutral: Color, filled: Color, flood: () -> Float, centre: () -> Offset): Modifier {
    // A plain holder: it is written by the layout and read by the drawing that follows it.
    val place = arrayOf(Offset.Zero)
    return onGloballyPositioned { place[0] = it.positionInRoot() }.drawBehind {
        val share = flood()
        if (share < 1f) drawRect(neutral)
        if (share <= 0f) return@drawBehind
        if (share >= 1f) {
            drawRect(filled)
            return@drawBehind
        }
        val from = centre().takeIf { it.isSpecified }?.minus(place[0]) ?: Offset(size.width / 2, size.height)
        val reach = hypot(maxOf(from.x, size.width - from.x), maxOf(from.y, size.height - from.y))
        drawCircle(filled, reach * share, from)
    }
}

/**
 * The one page of the home screen: [header] over the whole width, then [rows],
 * [card] and [actions] in one column, at the bottom edge ([atBottom]) or in the middle of the rest together with
 * the [picture] above them. When [homeBesideCard] says so, the [card] with the [actions] under it takes the right half
 * and the [picture] with the [rows] the left one, as high as the card with its actions.
 *
 * There is no scroll: while the blocks are too tall the page gives up the next thing of [HomeFit], then its
 * scale. It never takes anything back before the window changes, so it cannot flip between two states. One layout
 * measures everything, because the places depend on every height at once.
 */
@Composable
private fun HomePageLayout(
    neutral: Color,
    filled: Color,
    flood: () -> Float,
    floodCentre: () -> Offset,
    atBottom: Boolean,
    wide: Boolean,
    header: @Composable () -> Unit,
    picture: @Composable (beside: Boolean) -> Unit,
    rows: @Composable (low: Boolean) -> Unit,
    card: @Composable (HomeCardSqueeze) -> Unit,
    actions: @Composable (bare: Boolean) -> Unit,
) {
    val background = remember(neutral, filled, flood, floodCentre) {
        Modifier.floodedPage(neutral, filled, flood, floodCentre)
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(background)
            // The page pads its own end, so a card beside the blocks can use the height between the system bars.
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            ),
    ) {
        val halves = wide && homeHasTwoHalves(maxWidth)
        val density = LocalDensity.current
        val pageHeight = maxHeight
        val pictureRoom = with(density) { HOME_PICTURE_ROOM.roundToPx() }
        val tightness = homeTightness(maxHeight, density.fontScale)
        // The column can be measured only while it is one, so its height is kept for the time beside the card.
        var columnHeight by remember(constraints, density) { mutableIntStateOf(0) }
        var given by remember(constraints, density) { mutableStateOf(HomeFit()) }
        var shrink by remember(constraints, density) { mutableFloatStateOf(1f) }
        val besideNow = homeBesideCard(halves, columnHeight, pictureRoom, constraints.maxHeight)
        val snackbar = LocalAppSnackbar.current
        DisposableEffect(snackbar, besideNow) {
            snackbar.besideCard = besideNow
            onDispose { snackbar.besideCard = false }
        }
        CompositionLocalProvider(
            LocalHomeTightness provides tightness,
            LocalDensity provides Density(density.density * shrink, density.fontScale),
        ) {
            val blockGap = homeBlockGap()
            val end = homeGap(FrostSpacing.l, FrostSpacing.s)
            val block = @Composable { content: @Composable () -> Unit ->
                Column(verticalArrangement = Arrangement.spacedBy(blockGap)) { content() }
            }
            Layout(
                contents = listOf(
                    header,
                    { picture(besideNow) },
                    { block { rows(given.rowsLow) } },
                    { block { card(given.card) } },
                    { block { actions(given.bareActions) } },
                    { Spacer(Modifier.navigationBarsPadding().padding(bottom = end)) },
                ),
                modifier = Modifier.fillMaxSize(),
            ) { slots, constraints ->
                val viewport = constraints.maxHeight
                val width = constraints.maxWidth
                val gap = blockGap.roundToPx()
                val margin = FrostSpacing.screenH.roundToPx()
                val beside = homeBesideCard(halves, columnHeight, pictureRoom, viewport)
                val blockWidth = if (beside) (width - margin * 2 - gap) / 2
                    else minOf(width, HOME_COLUMN_WIDTH.roundToPx()) - margin * 2
                val column = Constraints.fixedWidth(blockWidth.coerceAtLeast(0))
                // The top bar brings the page margins itself.
                val bar = slots[0].first().measure(Constraints.fixedWidth(width))
                val configuration = listOf(slots[2].first().measure(column)).filter { it.height > 0 }
                val subscription = listOf(slots[3].first().measure(column), slots[4].first().measure(column)).filter { it.height > 0 }
                val bottom = slots[5].first().measure(Constraints()).height
                fun height(blocks: List<Placeable>) = blocks.sumOf { it.height } + gap * (blocks.size - 1).coerceAtLeast(0)
                // The blocks under the picture, and beside them the card with its actions.
                val group = if (beside) configuration else configuration + subscription
                val groupHeight = height(group)
                val cardHeight = if (beside) height(subscription) else groupHeight
                val blocksHeight = maxOf(groupHeight, cardHeight)
                val needed = bar.height + blocksHeight + bottom

                // The next pass has the new arrangement; this one would only flash a cut page.
                if (!beside && given == HomeFit() && shrink == 1f) {
                    columnHeight = needed
                    if (homeBesideCard(halves, needed, pictureRoom, viewport)) return@Layout layout(width, viewport) {}
                }
                if (needed > viewport) {
                    val room = viewport - bar.height - bottom
                    val next = given.next(rowsTight = groupHeight > room, cardTight = cardHeight > room)
                    if (next != null) given = next else shrink = homeShrink(shrink, needed, viewport)
                    return@Layout layout(width, viewport) {}
                }

                // Beside the card the picture ends where the card does, so both halves are one block.
                val spare = viewport - needed
                val free = if (beside) blocksHeight - groupHeight else spare
                val scene = slots[1].firstOrNull()
                val left = if (beside) margin else (width - column.maxWidth) / 2

                // The scale of the page is about its blocks: the picture is measured in real dp.
                val high = with(density) { homePictureHeight(free.toDp(), pageHeight, beside).roundToPx() }
                val drawn = scene?.takeIf { high > 0 }
                    ?.measure(Constraints.fixed(if (beside) column.maxWidth else width, high))
                val air = FrostSpacing.xs.roundToPx()
                val above = if (drawn != null && !beside) high + air else 0
                val below = if (atBottom) 0 else (spare - above).coerceAtLeast(0) / 2
                val blocksBottom = viewport - bottom - below
                val groupTop = blocksBottom - groupHeight

                layout(width, viewport) {
                    drawn?.place(if (beside) left else 0, groupTop - air - high)
                    bar.place(0, 0)
                    fun column(blocks: List<Placeable>, x: Int, top: Int) = blocks.fold(top) { y, block ->
                        block.place(x, y)
                        y + block.height + gap
                    }
                    column(group, left, groupTop)
                    if (beside) column(subscription, left + column.maxWidth + gap, blocksBottom - cardHeight)
                }
            }
        }
    }
}

/** Date in the user's locale, for expiry and "servers from" lines. */
@Composable
internal fun formatHomeDate(millis: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return DateFormat.getDateInstance(DateFormat.LONG, locale).format(Date(millis))
}

/**
 * "Update", "Account", "Support" under the card; missing data hides the button.
 *
 * The button that solves a problem of this card says so itself: the account of an ended subscription takes the
 * colours of the main action, and a failed update turns "Update" into "Retry" with a mark. The update also
 * reports its progress and its result in place, so nothing has to cover the card.
 */
@Composable
private fun HomeActionRow(
    card: HomeCard,
    updateFailed: Boolean,
    progress: UpdateProgress?,
    bare: Boolean,
    accent: Color,
    onAccent: Boolean,
    onUpdate: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val actions = homeActions(card)
    if (actions.isEmpty()) return
    val hot = highlightedActions(card, updateFailed) - HomeAction.UPDATE
    val update = homeUpdateLabelRes(updateFailed, progress)
    // Three labels do not fit one line beside their glyphs on a 360 dp phone.
    val stacked = actions.size > 2
    val fit = rememberHomeTextFit()
    // Every label "Update" can turn into takes part: the row must not change while it updates.
    val labels = (actions.map { actionLabelRes(it) } + UPDATE_LABELS).map { stringResource(it) }
    val full = MaterialTheme.typography.labelMedium
    BoxWithConstraints {
        val cell = (maxWidth - FrostSpacing.s * (actions.size - 1)) / actions.size
        val besides = if (stacked) FrostSpacing.xs * 2 else ACTION_GLYPH + FrostSpacing.xs + FrostSpacing.m * 2
        // All of them or none: one glyph among labelled buttons reads as a different kind of button.
        // Beside its glyph a label takes no height, so dropping it would give nothing back.
        val style = if (bare && stacked) null else remember(fit, labels, full, cell) { fit.shrunk(labels, full, cell - besides) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
            actions.forEach { action ->
                val updates = action == HomeAction.UPDATE
                RowActionButton(
                    label = stringResource(if (updates) update else actionLabelRes(action)),
                    iconRes = when (action) {
                        HomeAction.UPDATE ->
                            if (progress?.done == true) R.drawable.ic_action_done else R.drawable.ic_refresh_24dp
                        HomeAction.CABINET -> R.drawable.ic_account_24dp
                        HomeAction.SUPPORT ->
                            if (SubscriptionInfoParser.isTelegramLink(card.info?.supportUrl)) R.drawable.ic_telegram_24dp
                            else R.drawable.ic_feedback_24dp
                    },
                    onClick = {
                        when (action) {
                            HomeAction.UPDATE -> if (progress == null) onUpdate()
                            HomeAction.CABINET -> card.info?.webPageUrl?.let(onOpenLink)
                            HomeAction.SUPPORT -> card.info?.supportUrl?.let(onOpenLink)
                        }
                    },
                    modifier = Modifier.weight(1f)
                        .then(if (updates) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
                    stacked = stacked,
                    labelStyle = style,
                    turning = updates && progress?.done == false,
                    marked = updates && updateFailed && progress == null,
                    colors = when {
                        action !in hot -> homePlateColors(onAccent, frostRaisedColors())
                        onAccent -> FrostSurfaceColors(ACCENT_ON_PAGE, accent)
                        else -> frostActionColors(enabled = true)
                    },
                )
            }
        }
    }
}

/** What "Update" says; the result of an update is told by the button itself. */
@StringRes
internal fun homeUpdateLabelRes(failed: Boolean, progress: UpdateProgress?): Int = when {
    progress != null -> if (progress.done) R.string.home_action_updated else R.string.home_action_updating
    failed -> R.string.home_import_retry
    else -> R.string.home_action_update
}

private val UPDATE_LABELS = listOf(
    R.string.home_action_updating, R.string.home_action_updated, R.string.home_import_retry,
)

@StringRes
private fun actionLabelRes(action: HomeAction): Int = when (action) {
    HomeAction.UPDATE -> R.string.home_action_update
    HomeAction.CABINET -> R.string.home_action_cabinet
    HomeAction.SUPPORT -> R.string.home_action_support
}

/** The glyph beside or above the label of an action. */
internal val ACTION_GLYPH = 18.dp

/** One turn of the glyph of an update in progress. */
private const val UPDATE_TURN_MS = 800

/**
 * One secondary action of the row; [stacked] puts the glyph above the label, and without a [labelStyle] the
 * glyph is alone and speaks the label. It is the same tile as [FrostSecondaryButton], drawn with an explicit
 * pair so the row can sit on the accent. [marked] adds a dot in the warning tone, [turning] turns the glyph.
 */
@Composable
private fun RowActionButton(
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    stacked: Boolean,
    labelStyle: TextStyle?,
    colors: FrostSurfaceColors,
    modifier: Modifier = Modifier,
    turning: Boolean = false,
    marked: Boolean = false,
) {
    val turn = if (turning) {
        rememberInfiniteTransition(label = "updateTurn")
            .animateFloat(0f, 360f, infiniteRepeatable(tween(UPDATE_TURN_MS, easing = LinearEasing)), label = "updateTurn")
    } else {
        null
    }
    val glyph = @Composable { size: Dp, name: String? ->
        Box {
            Icon(
                painterResource(iconRes),
                contentDescription = name,
                modifier = Modifier.size(size).graphicsLayer { rotationZ = turn?.value ?: 0f },
            )
            if (marked) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = FrostSpacing.xs, y = -FrostSpacing.xs)
                        .size(FrostSpacing.s)
                        .background(LocalStatusColors.current.warning.chip, CircleShape)
                        .border(1.dp, LocalStatusColors.current.warning.onChip, CircleShape),
                )
            }
        }
    }
    FrostSurface(
        colors = colors,
        modifier = modifier.defaultMinSize(minHeight = FrostSpacing.touchTarget),
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = label,
    ) {
        val text = @Composable {
            Text(label, style = labelStyle ?: MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        }
        if (labelStyle == null) {
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = FrostSpacing.touchTarget),
                contentAlignment = Alignment.Center,
            ) { glyph(24.dp, label) }
        } else if (stacked) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = FrostSpacing.xs, vertical = homeGap(FrostSpacing.s, 6.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(homeGap(FrostSpacing.xs, FrostSpacing.xxs)),
            ) {
                glyph(ACTION_GLYPH, null)
                text()
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = FrostSpacing.touchTarget)
                    .padding(horizontal = FrostSpacing.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs, Alignment.CenterHorizontally),
            ) {
                glyph(ACTION_GLYPH, null)
                text()
            }
        }
    }
}

/** What a tap on the card or on the picture does, in words. */
@StringRes
internal fun homeTapLabelRes(status: HomeStatus): Int = when (homeTap(status)) {
    HomeTap.TURN_ON -> R.string.home_power_on
    HomeTap.TURN_OFF -> R.string.home_power_off
    HomeTap.CANCEL -> R.string.home_power_cancel
}

/** Localized name of a connection state; one source for the card, the rail and TalkBack. */
@StringRes
internal fun homeStatusLabelRes(status: HomeStatus): Int = when (status) {
    HomeStatus.DISCONNECTED -> R.string.home_status_disconnected
    HomeStatus.CONNECTING -> R.string.home_status_connecting
    HomeStatus.CHECKING -> R.string.home_status_checking
    HomeStatus.CONNECTED -> R.string.home_status_connected
    HomeStatus.UNREACHABLE -> R.string.home_status_unreachable
    HomeStatus.RECOVERING -> R.string.home_status_recovering
    HomeStatus.SWITCHING -> R.string.home_status_switching
    HomeStatus.FAILED -> R.string.home_status_failed
    HomeStatus.NEEDS_PERMISSION -> R.string.home_status_permission
    HomeStatus.LOST -> R.string.home_status_lost
}
