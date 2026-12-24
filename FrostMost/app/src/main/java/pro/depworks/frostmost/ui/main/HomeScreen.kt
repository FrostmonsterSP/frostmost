package pro.depworks.frostmost.ui.main

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.CompositionLocalProvider
import pro.depworks.frostmost.ui.compose.FrostWindowClass
import pro.depworks.frostmost.ui.compose.LocalFrostWindowClass
import pro.depworks.frostmost.ui.compose.frostWindowClass
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostPrimaryButton
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.HomeMotionEmphasisColorSpec
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.compose.frostActionColors
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.frostRaisedColors
import pro.depworks.frostmost.ui.compose.muted

/**
 * Home screen of the fork: which subscription, whether the VPN is on, and how to turn it on.
 * Durable state comes from [MainViewModel]; menus are local.
 *
 * One page for every window: the top bar, the provider's message right below it when it fits whole, then
 * the configuration rows, the card and its actions in one column. Only the place of that column differs
 * ([homeBlocksAtBottom]): the bottom edge of a phone held upright, the middle of any other window. In a wide
 * window too low for the column, everything but the card moves to its side ([homeBesideCard]). A page still too
 * low turns the rows into two small buttons ([homeRowsCompact]). The page never
 * scrolls: one that is taller than the window even then is drawn smaller as a whole ([homeShrink]).
 */
@Composable
internal fun HomeScreen(
    navigator: FrostNavigator,
    mainViewModel: MainViewModel,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
    onEditSubscription: (String) -> Unit,
) {
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val isLoading by mainViewModel.isLoading.collectAsStateWithLifecycle()
    val cards = remember(uiState.groups, uiState.subscriptionUrls) {
        buildHomeCards(uiState.groups, uiState.subscriptionUrls, System.currentTimeMillis())
    }
    val shownId = displayedCardId(cards, uiState.selectedGroupId)
    val card = cards.firstOrNull { it.id == shownId }
    // The "VPN did not start" strip is switched off for now; the status chip still reports the failure.
    // To bring it back, restore this line instead of the one below:
    // val issue = card?.let { resolveHomeIssue(it, uiState.homeIssue) }
    val issue = card?.let { resolveHomeIssue(it, uiState.homeIssue.takeUnless { it == HomeIssue.StartFailed }) }

    val selectedRows by remember(uiState.selectedGroupId) {
        mainViewModel.serverGroupState(uiState.selectedGroupId)
    }.collectAsStateWithLifecycle()
    val serverName = selectedRows.rows.firstOrNull { it.guid == uiState.selectedGuid }?.remarks
    // The ping of the chosen server as last measured, so the card shows a value without waiting for
    // a test run from this screen. A fresh test of the current server replaces it.
    val storedDelay = selectedRows.rows.firstOrNull { it.guid == uiState.selectedGuid }?.testDelayMillis
    val delay = (uiState.status as? MainStatus.ConnectionTest)?.result?.delayMillis
        ?: storedDelay?.takeIf { it > 0L }
    val connection = HomeConnection(
        status = homeStatus(uiState.isRunning, uiState.isConnecting, uiState.undoTargetId != null, uiState.homeIssue),
        serverName = serverName,
        delayMillis = delay,
        isRunning = uiState.isRunning,
        powerEnabled = uiState.isRunning || !uiState.isConnecting,
        isConnecting = uiState.isConnecting,
    )

    val accent = card?.let { Color(accentColor(it.accent, LocalDarkTheme.current)) }
        ?: MaterialTheme.colorScheme.primary
    val neutralPage = frostPageColors()
    val targetPage = homeAccentPage(
        accent = accent,
        connected = uiState.isRunning || uiState.isConnecting || uiState.undoTargetId != null,
    )
    val background by animateColorAsState(
        targetValue = targetPage.accent ?: neutralPage.container,
        animationSpec = HomeMotionEmphasisColorSpec,
        label = "homePageColor",
    )
    // Apply accent styling once muted text is readable on the actual frame, including the plates.
    val onAccent = (targetPage.onAccent || background != neutralPage.container) &&
        supportsHomeAccentColors(background)
    val page = FrostSurfaceColors(
        background,
        readableHomeText(if (onAccent) ACCENT_ON_PAGE else neutralPage.content, background),
    )
    SystemBarIcons(darkIcons = page.content.luminance() < 0.5f)

    // Every rememberSaveable of the screen lives above the early returns below: the downloading and
    // first-run branches skip the rest of the composable, and a slot created on only one side of
    // that branch would be a different slot each time the state flipped.
    val windowSize = LocalWindowInfo.current.containerSize
    val windowClass = with(LocalDensity.current) { frostWindowClass(windowSize.width.toDp()) }
    val wide = windowSize.width > windowSize.height
    val atBottom = with(LocalDensity.current) { homeBlocksAtBottom(windowSize.width.toDp(), windowSize.height.toDp()) }
    // Written by the measured page: the card offers the message only while the page has no room for it.
    var messageFits by remember(shownId, card?.announce) { mutableStateOf(true) }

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

    val dialogs = rememberHomeDialogs(onAction)
    dialogs.Show(qrBitmap = uiState.shareQRCodeBitmap)

    // Hosted here, not in the rows: the window and its search text outlive the page that opened them.
    val displayedGroup = shownId ?: uiState.selectedGroupId
    var serversWindowGroup by rememberSaveable { mutableStateOf<String?>(null) }
    serversWindowGroup?.let { groupId ->
        if (groupId == displayedGroup) {
            ServersWindow(
                groupId, mainViewModel, uiState.selectedGuid, uiState.isTesting, uiState.isRunning, dialogs, onAction,
                onDismiss = { serversWindowGroup = null },
            )
        } else if (uiState.groups.isNotEmpty()) {
            LaunchedEffect(groupId, displayedGroup) { serversWindowGroup = null }
        }
    }
    (uiState.importState as? HomeImportState.Confirm)?.let { HomeLinkConfirm(it, onAction) }

    // Nobody asked for this window, so it waits for the home screen and for the windows the user opened.
    uiState.appUpdate?.let { offer ->
        val free = navigator.selected == null && sheet == null && serversWindowGroup == null && !dialogs.isOpen &&
            uiState.shareQRCodeBitmap == null && uiState.pendingRules == null &&
            uiState.importState is HomeImportState.Idle
        if (free) AppUpdateWindow(offer, onAction)
    }

    CompositionLocalProvider(LocalFrostWindowClass provides windowClass) {
        FrostRailHost(
            wide = windowClass != FrostWindowClass.Compact,
            selected = navigator.selected,
            connection = connection,
            page = page,
            accent = accent,
            onAccent = onAccent,
            onAction = onAction,
            onNavigate = { if (it == null) navigator.home() else onNavigate(it) },
        ) {
            navigator.Content(uiState.selectedGuid.takeIf { uiState.isRunning }) {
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

                HomePageLayout(
                    page = page,
                    atBottom = atBottom,
                    wide = wide,
                    contentKey = listOf(shownId, issue),
                    header = {
                        HomeTopBar(
                            connection = connection,
                            page = page,
                            onAccent = onAccent,
                            onAdd = { sheet = HomeSheet.Add },
                            onMore = { sheet = HomeSheet.More },
                        )
                    },
                    message = {
                        card?.announce?.takeIf { it.isNotBlank() }?.let { text ->
                            ProviderMessage(text, onAccent)
                        }
                    },
                    onMessageFits = { messageFits = it },
                    undo = {
                        val undoName = uiState.undoTargetId?.let { id -> cards.firstOrNull { it.id == id }?.name }
                        if (undoName != null) {
                            HomeUndoBar(
                                targetName = undoName,
                                onUndo = { onAction(MainAction.UndoSwitch) },
                            )
                        }
                    },
                    rows = { compact ->
                        HomeConfigurationList(
                            compact = compact,
                            // The card on screen, so the list always matches it; with no card at all the
                            // stored selection is the only group there is to show.
                            groupId = displayedGroup,
                            onOpenBypassApps = { onNavigate(MainDestination.PerAppProxy) },
                            // Routing needs a card: with no subscription there is no preset to change.
                            routingAvailable = card != null,
                            preset = uiState.routingPreset,
                            presetLoaded = uiState.routingPresetLoaded,
                            onAction = onAction,
                            mainViewModel = mainViewModel,
                            uiState = uiState,
                            dialogs = dialogs,
                            onAddOwnRules = { sheet = HomeSheet.Add },
                            // The same flag every other block reads, passed rather than derived again:
                            // with the scheme's opaque surface the rows read as holes in the accent.
                            onAccent = onAccent,
                        )
                    },
                    card = {
                        if (card == null) {
                            HomeEmpty(onAdd = { sheet = HomeSheet.Add })
                        } else {
                            HomeSubscription(
                                cards = cards,
                                card = card,
                                connection = connection,
                                onAccent = onAccent,
                                onSwitch = { id -> onAction(MainAction.SwitchSubscription(id, card.id)) },
                                onToggle = { onAction(MainAction.ToggleService) },
                                onOpenServers = { serversWindowGroup = displayedGroup },
                                messageHidden = !messageFits,
                                onConfigure = onEditSubscription,
                            )
                        }
                    },
                    actions = {
                        if (card != null) {
                            HomeActionRow(
                                card = card,
                                issue = issue,
                                updating = isLoading,
                                onAccent = onAccent,
                                onUpdate = { onAction(MainAction.UpdateGroupSubscription(card.id)) },
                                onOpenLink = { url -> onAction(MainAction.OpenSubscriptionLink(url)) },
                            )
                            issue?.let {
                                HomeIssueStrip(
                                    issue = it,
                                    onAccent = onAccent,
                                    onOtherServer = { serversWindowGroup = displayedGroup },
                                    onStartVpn = { onAction(MainAction.ToggleService) },
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

/**
 * Keep the system icons readable against the current frame of the page. Both bars: the accent fills
 * the page behind the navigation buttons as well as behind the clock.
 */
@Composable
private fun SystemBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    val latestDark by rememberUpdatedState(LocalDarkTheme.current)
    // SideEffect, not an effect keyed once: AppTheme resets the icons in its own SideEffect, and a
    // child's SideEffect runs after the parent's in the same frame, so this one wins.
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkIcons
            isAppearanceLightNavigationBars = darkIcons
        }
    }
    DisposableEffect(view) {
        onDispose {
            val window = (view.context as? android.app.Activity)?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !latestDark
                isAppearanceLightNavigationBars = !latestDark
            }
        }
    }
}

/**
 * Brand and the global actions. The brand line always reads the connection state, so the most
 * important fact of the screen is also the first thing TalkBack reaches.
 *
 * It sits straight on the page, so [onAccent] switches both texts to the page's
 * own foreground. The "Add" action keeps its own surfaces: it is a filled button, and a filled
 * button on any background carries its own pair.
 */
@Composable
private fun HomeTopBar(
    connection: HomeConnection,
    page: FrostSurfaceColors,
    onAccent: Boolean,
    onAdd: () -> Unit,
    onMore: () -> Unit,
) {
    val state = stringResource(homeStatusLabelRes(connection.status))
    val foreground = page.content
    val muted = readableHomeText(
        if (onAccent) ACCENT_ON_PAGE_MUTED else page.muted(),
        page.container,
    )
    val name = stringResource(R.string.app_name)
    val nameStyle = MaterialTheme.typography.titleLarge
    val fit = rememberHomeTextFit()
    val nameWidth = fit.width(name, nameStyle)
    val addLabel = fit.width(stringResource(R.string.home_add), MaterialTheme.typography.labelMedium)
    val branded = LocalFrostWindowClass.current == FrostWindowClass.Compact
    BoxWithConstraints {
        // What the name may take beside a glyph-only "Add". The label of "Add" gives way first, then the name:
        // the card states the connection as well.
        val room = maxWidth - FrostSpacing.screenH * 2 - FrostSpacing.touchTarget - FrostSpacing.m -
            if (branded) BRAND_MARK_WIDTH + FrostSpacing.m else 0.dp
        val named = nameWidth <= room
        val addGrowth = ADD_GLYPH + FrostSpacing.xs + addLabel + FrostSpacing.m * 2 - FrostSpacing.touchTarget
        val labelled = homeLabelsFit() && nameWidth + addGrowth <= room
        // The longest state, a failure, may not fit under the name; it is then only spoken here.
        val stated = fit.width(state, MaterialTheme.typography.bodySmall) <= room - if (labelled) addGrowth else 0.dp
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(start = FrostSpacing.screenH, end = FrostSpacing.screenH, top = FrostSpacing.s, bottom = FrostSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
        ) {
            if (branded) {
                BrandMark(onAccent = onAccent, onClick = onMore)
            }
            if (named) {
                Column(
                    Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {
                            liveRegion = LiveRegionMode.Polite
                            if (!stated) stateDescription = state
                        },
                ) {
                    Text(
                        name,
                        style = nameStyle,
                        color = foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (stated) {
                        Text(
                            state,
                            style = MaterialTheme.typography.bodySmall,
                            color = muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            AddButton(onAccent = onAccent, labelled = labelled, onClick = onAdd)
        }
    }
}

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
        FrostPrimaryButton(
            label = stringResource(R.string.home_add),
            icon = painterResource(R.drawable.ic_add_24dp),
            onClick = onAdd,
        )
    }
}

/** The widest one column of blocks grows; a wider card would only stretch its rails. */
private val HOME_COLUMN_WIDTH = 760.dp

/**
 * A phone held upright keeps the blocks at the bottom edge, within reach of a thumb. Every other window,
 * a tablet either way up, a television or a phone on its side, has them in the middle.
 */
internal fun homeBlocksAtBottom(width: Dp, height: Dp): Boolean =
    frostWindowClass(width) == FrostWindowClass.Compact && height >= width

/** Whether a message of [messageHeight] and the [gap] below it fit whole in the [freeHeight] left by the other blocks. */
internal fun providerMessageFits(messageHeight: Int, gap: Int, freeHeight: Int): Boolean =
    messageHeight + gap <= freeHeight

/** The narrowest card and the narrowest blocks that can stand beside each other without breaking a name. */
private val HOME_BESIDE_WIDTH = 200.dp

/** Whether a page of [width] has room for the card and the other blocks beside each other. */
internal fun homeHasTwoHalves(width: Dp): Boolean =
    (width - FrostSpacing.screenH * 2 - FrostSpacing.cardGap) / 2 >= HOME_BESIDE_WIDTH

/**
 * Whether the top bar, the rows and the actions stand beside the card instead of around it: only in a [wide]
 * window, and only when the one column ([columnHeight]) would have to scroll in a page of [pageHeight].
 */
internal fun homeBesideCard(wide: Boolean, columnHeight: Int, pageHeight: Int): Boolean =
    wide && columnHeight > pageHeight

/**
 * Whether the rows give way to two small buttons: the page, [neededHeight] tall with its full rows and already
 * arranged by [homeBesideCard], would have to scroll in a page of [pageHeight].
 */
internal fun homeRowsCompact(neededHeight: Int, pageHeight: Int): Boolean = neededHeight > pageHeight

/** Every step shrinks by at least this much, so the steps reach the end. */
private const val HOME_SHRINK_STEP = 0.99f

/**
 * The next scale to try for a page of [neededHeight], now drawn at [current], in a page of [pageHeight]; unchanged
 * when it fits. A step goes half of the way: a smaller page wraps fewer lines, so the whole way would shrink too much.
 */
internal fun homeShrink(current: Float, neededHeight: Int, pageHeight: Int): Float =
    if (neededHeight <= pageHeight || pageHeight <= 0) current else current * HOME_SHRINK_STEP * sqrt(pageHeight.toFloat() / neededHeight)

/**
 * The one page of the home screen: [header] over the whole width, [message] right below it, then [rows],
 * [card] and [actions] in one column, at the bottom edge or in the middle of the rest ([atBottom]). When
 * [homeBesideCard] says so, the card takes the left half and everything else, in the same order, the right.
 *
 * The message is shown whole or not at all, because a cut one would hide the part that matters, and never
 * pushes a mandatory block out of the window. [onMessageFits] tells the card when to offer it behind
 * its "i" instead; a plate that is not placed is neither drawn nor reachable by TalkBack.
 *
 * [rows] is told to be compact when [homeRowsCompact] says so. There is no scroll: a page still
 * taller than the window lowers its density until it fits, starting over when the window or [contentKey], what
 * the blocks are about, changes. One layout measures everything, because the places depend on every height at once, and moving a block to the side keeps its
 * state. [undo] floats below the top bar.
 */
@Composable
private fun HomePageLayout(
    page: FrostSurfaceColors,
    atBottom: Boolean,
    wide: Boolean,
    contentKey: Any?,
    header: @Composable () -> Unit,
    message: @Composable () -> Unit,
    onMessageFits: (Boolean) -> Unit,
    undo: @Composable () -> Unit,
    rows: @Composable (compact: Boolean) -> Unit,
    card: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(page.container)
            // The page pads its own end, so a card beside the blocks can be centred between the system bars.
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            ),
    ) {
        val halves = wide && homeHasTwoHalves(maxWidth)
        val fontScale = LocalDensity.current.fontScale
        val tightness = homeTightness(maxHeight, fontScale)
        var headerHeight by remember { mutableIntStateOf(0) }
        // A block can be measured once per pass, so the height of the column is kept from the last pass that
        // had one. It is not measured again beside the card: the page cannot flip back and forth.
        var columnHeight by remember(constraints.maxWidth, fontScale) { mutableIntStateOf(0) }
        // The height of the full rows, kept for the same reason: compact rows are judged by what they replaced.
        var fullRowsHeight by remember(constraints.maxWidth, fontScale) { mutableIntStateOf(0) }
        var compactRows by remember(constraints.maxWidth, fontScale) { mutableStateOf(false) }
        val pageHeight = constraints.maxHeight
        val density = LocalDensity.current
        var shrink by remember(constraints, density, contentKey) { mutableFloatStateOf(1f) }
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
                    { Box(Modifier.onSizeChanged { headerHeight = it.height }) { header() } },
                    message,
                    { block { rows(compactRows) } },
                    { block(card) },
                    { block(actions) },
                    { Spacer(Modifier.navigationBarsPadding().padding(bottom = end)) },
                ),
                modifier = Modifier.fillMaxSize(),
            ) { slots, constraints ->
                val (headers, messages, rowBlocks, cardBlocks, actionBlocks) = slots
                val viewport = constraints.maxHeight
                val width = constraints.maxWidth
                val gap = blockGap.roundToPx()
                val margin = FrostSpacing.screenH.roundToPx()
                val beside = homeBesideCard(halves, columnHeight, viewport)
                val blockWidth = if (beside) (width - margin * 2 - gap) / 2
                    else minOf(width, HOME_COLUMN_WIDTH.roundToPx()) - margin * 2
                val column = Constraints.fixedWidth(blockWidth.coerceAtLeast(0))
                // The top bar brings the page margins itself.
                val bar = headers.first().measure(
                    Constraints.fixedWidth(if (beside) column.maxWidth + margin * 2 else width),
                )
                val bottom = slots.last().first().measure(Constraints()).height
                val hero = cardBlocks.first().measure(column)
                val rest = listOf(rowBlocks.first().measure(column), actionBlocks.first().measure(column))
                val group = (if (beside) rest else listOf(rest[0], hero, rest[1])).filter { it.height > 0 }
                val groupHeight = group.sumOf { it.height } + gap * (group.size - 1).coerceAtLeast(0)
                // No message, no plate.
                val plate = messages.firstOrNull()?.measure(column)
                val needed = bar.height + groupHeight + bottom
                // The card stands between the system bars and needs no gap of its own.
                val heroSpace = if (beside) hero.height + bottom - end.roundToPx() else 0
                if (!compactRows) fullRowsHeight = rest[0].height
                val neededInFull = needed - rest[0].height + fullRowsHeight
                // The next pass has the new arrangement; this one would only flash a cut page. A shrunk page has
                // used up the other arrangements, and its smaller heights must not bring them back.
                if (shrink == 1f) {
                    if (!beside) {
                        columnHeight = neededInFull
                        if (homeBesideCard(halves, neededInFull, viewport)) return@Layout layout(width, viewport) {}
                    }
                    val compact = homeRowsCompact(neededInFull, viewport)
                    if (compact != compactRows) {
                        compactRows = compact
                        return@Layout layout(width, viewport) {}
                    }
                }
                val fitting = homeShrink(shrink, maxOf(needed, heroSpace), viewport)
                if (fitting != shrink) {
                    shrink = fitting
                    return@Layout layout(width, viewport) {}
                }
                val free = (viewport - needed).coerceAtLeast(0)
                val fits = plate == null || providerMessageFits(plate.height, gap, free)
                onMessageFits(fits)
                val shown = plate?.takeIf { fits }
                val taken = shown?.let { it.height + gap } ?: 0
                layout(width, viewport) {
                    val left = if (beside) margin + column.maxWidth + gap else (width - column.maxWidth) / 2
                    if (beside) hero.place(margin, (viewport - heroSpace) / 2)
                    bar.place(if (beside) left - margin else 0, 0)
                    shown?.place(left, bar.height)
                    var y = bar.height + if (atBottom) free else taken + (free - taken) / 2
                    group.forEach {
                        it.place(left, y)
                        y += it.height + gap
                    }
                }
            }
        }
        val undoPlace = if (homeBesideCard(halves, columnHeight, pageHeight)) {
            Modifier.align(Alignment.TopEnd).fillMaxWidth(0.5f)
        } else {
            Modifier.align(Alignment.TopCenter).widthIn(max = HOME_COLUMN_WIDTH)
        }
        Box(undoPlace.offset { IntOffset(0, headerHeight) }) { undo() }
    }
}

/** The plate of the provider's message; the page decides whether there is room for it. */
@Composable
private fun ProviderMessage(message: String, onAccent: Boolean) {
    FrostSurface(
        colors = homePlateColors(onAccent),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(FrostSpacing.l),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
        ) {
            Text(stringResource(R.string.home_announce_title), style = MaterialTheme.typography.labelMedium)
            SelectionContainer { Text(message, style = MaterialTheme.typography.bodyMedium) }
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
 * These are controls, so they keep their own backgrounds on the accent page: a white-filled action
 * with the scheme's primary as its glyph, which reads on any accent, and the highlighted one takes
 * the warning chip pair of the strip that explains it. Neither can end up as dark text on a saturated background.
 */
@Composable
private fun HomeActionRow(
    card: HomeCard,
    issue: HomeIssue?,
    updating: Boolean,
    onAccent: Boolean,
    onUpdate: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val actions = homeActions(card)
    if (actions.isEmpty()) return
    val hot = visibleHighlight(card, issue)
    val warning = LocalStatusColors.current.warning
    // Three labels do not fit one line beside their glyphs on a 360 dp phone.
    val stacked = actions.size > 2
    val fit = rememberHomeTextFit()
    // The longest label the row can show, "Updating" included: the row must not change while it updates.
    val longest = (actions.map { actionLabelRes(it, updating = false) } + actionLabelRes(HomeAction.UPDATE, updating = true))
        .maxOf { fit.width(stringResource(it), MaterialTheme.typography.labelMedium) }
    BoxWithConstraints {
        val cell = (maxWidth - FrostSpacing.s * (actions.size - 1)) / actions.size
        val beside = if (stacked) FrostSpacing.xs * 2 else ACTION_GLYPH + FrostSpacing.xs + FrostSpacing.m * 2
        // All of them or none: one glyph among labelled buttons reads as a different kind of button.
        val labelled = homeLabelsFit() && longest + beside <= cell
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            actions.forEach { action ->
                val (iconRes, onClick) = when (action) {
                    HomeAction.UPDATE -> R.drawable.ic_refresh_24dp to onUpdate
                    HomeAction.CABINET -> Pair(
                        R.drawable.ic_account_24dp,
                        {
                            card.info?.webPageUrl?.let(onOpenLink)
                            Unit
                        },
                    )
                    HomeAction.SUPPORT -> Pair(
                        if (pro.depworks.frostmost.handler.SubscriptionInfoParser.isTelegramLink(card.info?.supportUrl)) {
                            R.drawable.ic_telegram_24dp
                        } else {
                            R.drawable.ic_feedback_24dp
                        },
                        {
                            card.info?.supportUrl?.let(onOpenLink)
                            Unit
                        },
                    )
                }
                val label = stringResource(actionLabelRes(action, updating))
                RowActionButton(
                    label = label,
                    iconRes = iconRes,
                    onClick = onClick,
                    modifier = Modifier.weight(1f),
                    stacked = stacked,
                    labelled = labelled,
                    colors = when {
                        // The action that resolves the issue wears the colour of the strip that explains
                        // it. It is the same button as its neighbours: it used to be a 32 dp chip, so the
                        // one action that mattered was the smallest target of the row.
                        action == hot -> FrostSurfaceColors(warning.chip, warning.onChip)
                        else -> homePlateColors(onAccent, frostRaisedColors())
                    },
                )
            }
        }
    }
}

@StringRes
private fun actionLabelRes(action: HomeAction, updating: Boolean): Int = when (action) {
    HomeAction.UPDATE -> if (updating) R.string.home_action_updating else R.string.home_action_update
    HomeAction.CABINET -> R.string.home_action_cabinet
    HomeAction.SUPPORT -> R.string.home_action_support
}

/** The glyph beside or above the label of an action. */
internal val ACTION_GLYPH = 18.dp

/** The text size from which side-by-side labels of this screen are ellipsized on a 360 dp wide phone. */
private const val LARGE_FONT_SCALE = 1.3f

/** Enlarged labels do not fit beside their neighbours: the glyphs then stand alone and carry the names. */
@Composable
internal fun homeLabelsFit(): Boolean = LocalDensity.current.fontScale < LARGE_FONT_SCALE

/**
 * One secondary action of the row; [stacked] puts the glyph above the label, and without [labelled]
 * the glyph is alone and speaks the label. It is the same tile as [FrostSecondaryButton], drawn with an
 * explicit pair so the action row can sit on the accent without leaving a scheme colour on a
 * background it was not measured against. The compact rows of the page are the same tile. A shortened
 * [label] speaks its full [name].
 */
@Composable
internal fun RowActionButton(
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    stacked: Boolean,
    labelled: Boolean,
    modifier: Modifier = Modifier,
    colors: FrostSurfaceColors,
    name: String = label,
    onClickLabel: String = name,
    enabled: Boolean = true,
) {
    FrostSurface(
        colors = colors,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = FrostSpacing.touchTarget),
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = onClickLabel,
    ) {
        val glyphAndLabel = @Composable {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(ACTION_GLYPH))
            Text(
                label,
                modifier = if (name == label) Modifier else Modifier.semantics { contentDescription = name },
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!labelled) {
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = FrostSpacing.touchTarget),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(iconRes), contentDescription = name, modifier = Modifier.size(24.dp)) }
        } else if (stacked) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FrostSpacing.xs, vertical = FrostSpacing.s),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FrostSpacing.xs),
            ) { glyphAndLabel() }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = FrostSpacing.touchTarget)
                    .padding(horizontal = FrostSpacing.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs, Alignment.CenterHorizontally),
            ) { glyphAndLabel() }
        }
    }
}

/**
 * Explains the current issue. When the action already sits in the action row, the row highlights it
 * and the strip only explains; otherwise the strip carries its own button.
 *
 * On the accent page a calm strip becomes the translucent white plate with white text, which is the
 * scheme's 6.00:1 worst case; the warning strip keeps its own chip pair, which was measured against
 * all six accents in both themes.
 */
@Composable
private fun HomeIssueStrip(
    issue: HomeIssue,
    onAccent: Boolean,
    onOtherServer: () -> Unit,
    onStartVpn: () -> Unit,
) {
    val text = when (issue) {
        is HomeIssue.UpdateFailed -> updateFailedDate(issue)
            ?.let { stringResource(R.string.home_issue_update_failed_on, formatHomeDate(it)) }
            ?: stringResource(R.string.home_issue_update_failed)
        HomeIssue.StartFailed -> stringResource(R.string.home_issue_start)
        HomeIssue.ServerUnreachable -> stringResource(R.string.home_issue_server)
        HomeIssue.Expired -> stringResource(R.string.home_issue_expired)
        HomeIssue.TrafficExhausted -> stringResource(R.string.home_issue_traffic)
        HomeIssue.VpnPermissionDenied -> stringResource(R.string.home_issue_permission)
    }
    val action: Pair<String, () -> Unit>? = when (issue) {
        HomeIssue.StartFailed -> stringResource(R.string.home_import_retry) to onStartVpn
        HomeIssue.ServerUnreachable -> stringResource(R.string.home_issue_server_action) to onOtherServer
        HomeIssue.VpnPermissionDenied -> stringResource(R.string.home_issue_permission_action) to onStartVpn
        else -> null
    }
    // A failed update is calm; every other issue takes the warning chip, which brings its own
    // measured background and keeps the tone readable on either theme.
    val warning = LocalStatusColors.current.warning
    val colors = when {
        issue !is HomeIssue.UpdateFailed -> FrostSurfaceColors(warning.chip, warning.onChip)
        else -> homePlateColors(onAccent, frostRaisedColors())
    }
    FrostSurface(colors = colors, shape = FrostRadius.tile) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = FrostSpacing.m, end = FrostSpacing.xs, top = FrostSpacing.xs, bottom = FrostSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = FrostSpacing.s)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
            action?.let { (label, onClick) ->
                // The strip's own pair decides the button's colour, so it never falls back to a
                // scheme tone picked for a surface this strip is not.
                FrostTextButton(
                    label = label,
                    color = LocalContentColor.current,
                    onClick = onClick,
                )
            }
        }
    }
}

/**
 * Shown while a switch made during a connection can still be undone.
 *
 * It floats below the top bar, clear of the card's power control. The page behind it is either the
 * neutral background or the accent, so it always paints an opaque plate of its own instead of taking whatever it covers. With
 * the VPN connected that pair is the inverse surface, which is opaque and reads in both themes.
 */
@Composable
private fun HomeUndoBar(
    targetName: String,
    onUndo: () -> Unit,
) {
    FrostSurface(
        colors = FrostSurfaceColors(
            MaterialTheme.colorScheme.inverseSurface,
            MaterialTheme.colorScheme.inverseOnSurface,
        ),
        shape = FrostRadius.tile,
        elevation = pro.depworks.frostmost.ui.compose.FrostElevation.overlay,
        modifier = Modifier.padding(
            start = FrostSpacing.screenH,
            end = FrostSpacing.screenH,
        ),
    ) {
        Row(
            Modifier.padding(start = FrostSpacing.l, end = FrostSpacing.xs, top = FrostSpacing.xs, bottom = FrostSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_switching_to, targetName),
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
            FrostTextButton(
                label = stringResource(R.string.home_undo),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                onClick = onUndo,
            )
        }
    }
}

/** Localized name of a connection state; one source for the top bar, the hero card and TalkBack. */
@StringRes
internal fun homeStatusLabelRes(status: HomeStatus): Int = when (status) {
    HomeStatus.DISCONNECTED -> R.string.home_status_disconnected
    HomeStatus.CONNECTING -> R.string.home_status_connecting
    HomeStatus.SWITCHING -> R.string.home_status_switching
    HomeStatus.CONNECTED -> R.string.home_status_connected
    HomeStatus.FAILED -> R.string.home_status_failed
}
