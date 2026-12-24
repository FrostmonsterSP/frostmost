package pro.depworks.frostmost.ui.main

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSecondaryButton
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostPrimaryButton
import pro.depworks.frostmost.ui.compose.HomeMotionEmphasisColorSpec
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.LocalStatusColors
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.frostRaisedColors
import pro.depworks.frostmost.ui.compose.frostPrimaryActionColors
import pro.depworks.frostmost.ui.compose.frostSecondaryActionColors
import pro.depworks.frostmost.ui.compose.topBarOnAccentColors

/**
 * Home screen of the fork: which subscription, whether the VPN is on, and how to turn it on.
 * Durable state comes from [MainViewModel]; menus are local.
 *
 * The top bar stays at the top; in an upright window the configuration rows, the card and its actions
 * sit at the bottom edge, within reach of a thumb. The provider's message, the speed and the servers
 * fill the space between them as far as each fits whole. A window on its side centres the blocks
 * instead ([homeLayout]). A page taller than the window scrolls and opens at its end, on the card.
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
    val isTelevision = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    val windowSize = LocalWindowInfo.current.containerSize
    val windowClass = with(LocalDensity.current) { frostWindowClass(windowSize.width.toDp()) }
    val layout = with(LocalDensity.current) { homeLayout(windowSize.width.toDp(), windowSize.height.toDp()) }
    val wide = with(LocalDensity.current) { minOf(windowSize.width.toDp(), HOME_COLUMN_WIDTH) - FrostSpacing.screenH * 2 } >=
        HOME_PAIRED_ROWS_WIDTH * LocalDensity.current.fontScale && layout != HomeLayout.Side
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

    // The configuration column is replaced on resize. Keep its window and draft above both layouts.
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
                        isTelevision = isTelevision,
                        onAction = onAction,
                        onOtherWays = { sheet = HomeSheet.AddWithoutInput },
                    )
                    return@Content
                }

                val displayedRows by remember(displayedGroup) {
                    mainViewModel.serverGroupState(displayedGroup)
                }.collectAsStateWithLifecycle()
                HomePageLayout(
                    page = page,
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
                    extras = if (card == null) {
                        emptyList()
                    } else {
                        homeExtras(displayedGroup, displayedRows.rows, uiState, mainViewModel, onAccent, wide, onAction)
                    },
                    card = {
                        if (card == null) {
                            HomeEmpty(onAdd = { sheet = HomeSheet.Add })
                        } else if (isTelevision) {
                            HomeTelevisionSubscription(
                                cards = cards,
                                card = card,
                                connection = connection,
                                onAccent = onAccent,
                                onSwitch = { id -> onAction(MainAction.SwitchSubscription(id, card.id)) },
                                onToggle = { onAction(MainAction.ToggleService) },
                                onOpenServers = { serversWindowGroup = displayedGroup },
                                messageHidden = !messageFits,
                                onConfigure = { onEditSubscription(card.id) },
                            )
                        } else {
                            HomeSubscriptionPager(
                                cards = cards,
                                shownId = card.id,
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
                    configuration = {
                        HomeConfigurationList(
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
                            // The same flag the blocks above the list read, passed rather than derived again:
                            // the sections are drawn on the accent too, and with the scheme's opaque surface
                            // they read as holes in the page.
                            onAccent = onAccent,
                        )
                    },
                    layout = layout,
                    undo = {
                        val undoName = uiState.undoTargetId?.let { id -> cards.firstOrNull { it.id == id }?.name }
                        if (undoName != null) {
                            HomeUndoBar(
                                targetName = undoName,
                                onUndo = { onAction(MainAction.UndoSwitch) },
                            )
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
        if (onAccent) ACCENT_ON_PAGE_MUTED else foreground.copy(alpha = SECONDARY_ALPHA),
        page.container,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FrostSpacing.touchTarget)
            .padding(start = FrostSpacing.screenH, end = FrostSpacing.screenH, top = FrostSpacing.s, bottom = FrostSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
    ) {
        if (LocalFrostWindowClass.current == FrostWindowClass.Compact) {
            BrandMark(onAccent = onAccent, onClick = onMore)
        }
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                state,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AddButton(onAccent = onAccent, onClick = onAdd)
    }
}

/**
 * Secondary line on a surface: one alpha for every muted label of the screen. It is a property of
 * the foreground the surface pushed down, so it can never be applied to a colour of another block.
 */
internal const val SECONDARY_ALPHA = 0.72f

/**
 * "Add" opens the Add sheet: the one action of the top bar.
 *
 * On the accent page it takes the translucent white plate with the page's white foreground.
 *
 * The neutral page keeps that filled pair, and it is the *scheme's*, never a role of its own
 * theme: the plate is opaque on purpose. It was `frostSecondaryActionColors`, a translucent tonal
 * surface that read as a black slab at the top-left of the accent page — see
 * [frostTopBarActionColors].
 */
@Composable
private fun AddButton(onAccent: Boolean, onClick: () -> Unit) {
    // Enlarged text leaves no room for both the label and the product name beside it.
    val labelled = LocalDensity.current.fontScale < LARGE_FONT_SCALE
    FrostSurface(
        colors = if (onAccent) {
            topBarOnAccentColors()
        } else {
            frostPrimaryActionColors(enabled = true)
        },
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
                modifier = Modifier.size(if (labelled) 18.dp else 24.dp),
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

/** How the blocks of the home screen are arranged; see [homeLayout]. */
internal enum class HomeLayout { Stacked, Side, Centred }

/** A wide window below this height cannot show the centred page whole. */
private val HOME_LOW_WINDOW = 640.dp

/** The widest one column of blocks grows; a wider card would only stretch its rails. */
private val HOME_COLUMN_WIDTH = 760.dp

/**
 * An upright window, phone or tablet, is [HomeLayout.Stacked]: one column at the bottom edge. A window
 * on its side centres its blocks: a tablet as one column ([HomeLayout.Centred]), a low window, a phone
 * or a television, with the card on the left and every button and row on its right ([HomeLayout.Side]).
 */
internal fun homeLayout(width: Dp, height: Dp): HomeLayout = when {
    frostWindowClass(width) == FrostWindowClass.Compact || width <= height -> HomeLayout.Stacked
    height < HOME_LOW_WINDOW -> HomeLayout.Side
    else -> HomeLayout.Centred
}

/**
 * The top bar at the top, the optional blocks as far as they fit ([message] first, reported through
 * [onMessageFits]), then the configuration rows, the card and its actions.
 * The blocks sit at the bottom edge of an upright window and in the middle of one on its side.
 */
@Composable
private fun HomePageLayout(
    page: FrostSurfaceColors,
    layout: HomeLayout,
    header: @Composable () -> Unit,
    message: @Composable () -> Unit,
    onMessageFits: (Boolean) -> Unit,
    extras: List<@Composable () -> Unit>,
    card: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    configuration: @Composable () -> Unit,
    undo: @Composable () -> Unit,
) {
    val insets = if (layout != HomeLayout.Stacked) {
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
    } else {
        // The bottom stays open: the page scrolls behind the navigation bar and pads its own end.
        Modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .imePadding()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(page.container).then(insets)) {
        val tightness = homeTightness(maxHeight, LocalDensity.current.fontScale)
        var headerHeight by remember { mutableIntStateOf(0) }
        val bar = @Composable { Box(Modifier.onSizeChanged { headerHeight = it.height }) { header() } }
        val undoPlace = Modifier.align(Alignment.TopCenter).offset { IntOffset(0, headerHeight) }
        CompositionLocalProvider(LocalHomeTightness provides tightness) {
            val end = homeGap(FrostSpacing.l, FrostSpacing.s)
            when (layout) {
                HomeLayout.Stacked, HomeLayout.Centred -> {
                    val upright = layout == HomeLayout.Stacked
                    HomePage(
                        header = bar,
                        extras = listOf(message) + extras,
                        onMessageFits = onMessageFits,
                        place = if (upright) HomePlace.Bottom else HomePlace.BelowHeader,
                        fromEnd = true,
                    ) {
                        HomeBlocks(
                            (if (upright) Modifier.navigationBarsPadding() else Modifier).padding(bottom = end),
                        ) {
                            configuration()
                            card()
                            actions()
                        }
                    }
                    Box(undoPlace.widthIn(max = HOME_COLUMN_WIDTH)) { undo() }
                }
                // The top bar goes to the right as well: under it the card would not fit a phone's height.
                HomeLayout.Side -> Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState(), reverseScrolling = true)
                            .padding(start = FrostSpacing.screenH, top = FrostSpacing.s, bottom = end),
                        verticalArrangement = Arrangement.Center,
                    ) { HomeBlocks { card() } }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        HomePage(
                            header = bar,
                            extras = listOf(message) + extras,
                            onMessageFits = onMessageFits,
                            // Level with the card, which has no top bar above it.
                            place = HomePlace.WholeWindow,
                            fromEnd = false,
                        ) {
                            HomeBlocks(Modifier.padding(bottom = end)) {
                                configuration()
                                actions()
                            }
                        }
                        Box(undoPlace) { undo() }
                    }
                }
            }
        }
    }
}

/** The blocks of one column, one gap apart in every layout. */
@Composable
private fun HomeBlocks(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(homeBlockGap())) { content() }
}

/** Where the blocks stand: at the bottom edge, or in the middle of the page or of the whole window. */
private enum class HomePlace { Bottom, BelowHeader, WholeWindow }

/**
 * [header] over the whole width, then the [extras] that fit whole and [blocks] as one group. The
 * extras never move or shrink a mandatory block out of the window: they take only what the header
 * and [blocks] leave. The first one is the provider's message: [onMessageFits] tells the card when
 * to offer it behind its "i" instead. An extra that is not placed is neither drawn nor reachable by
 * TalkBack or focus.
 *
 * A page taller than the window scrolls; with [fromEnd] it opens at its end, where the card is. One
 * layout measures everything, because the places depend on every height at once.
 */
@Composable
private fun HomePage(
    header: @Composable () -> Unit,
    extras: List<@Composable () -> Unit>,
    onMessageFits: (Boolean) -> Unit,
    place: HomePlace,
    fromEnd: Boolean,
    blocks: @Composable () -> Unit,
) {
    val blockGap = homeBlockGap()
    Layout(
        contents = listOf(header, blocks) + extras,
        // Counted from the end, position 0 is the end: it holds while the content is still loading.
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState(), reverseScrolling = fromEnd),
    ) { slots, constraints ->
        // The scroll passes the viewport as the minimum height.
        val viewport = constraints.minHeight
        val width = constraints.maxWidth
        val column = Constraints.fixedWidth(
            (minOf(width, HOME_COLUMN_WIDTH.roundToPx()) - FrostSpacing.screenH.roundToPx() * 2).coerceAtLeast(0),
        )
        val bar = slots[0].first().measure(constraints.copy(minHeight = 0))
        val group = slots[1].first().measure(column)
        val plates = slots.drop(2).map { it.firstOrNull()?.measure(column) }
        val gap = blockGap.roundToPx()
        val free = (viewport - bar.height - group.height).coerceAtLeast(0)
        val shown = shownExtras(plates.map { it?.height }, gap, free)
        onMessageFits(plates.first() == null || shown.first())
        val placed = plates.filterIndexed { index, _ -> shown[index] }.filterNotNull()
        val above = placed.sumOf { it.height + gap }
        layout(width, maxOf(viewport, bar.height + group.height)) {
            val left = (width - column.maxWidth) / 2
            var top = when (place) {
                HomePlace.Bottom -> bar.height + free - above
                HomePlace.BelowHeader -> bar.height + (free - above) / 2
                HomePlace.WholeWindow -> ((viewport - group.height - above) / 2).coerceAtLeast(bar.height)
            }
            bar.place(0, 0)
            placed.forEach {
                it.place(left, top)
                top += it.height + gap
            }
            group.place(left, top)
        }
    }
}

/** The plate of the provider's message; the page decides whether there is room for it. */
@Composable
private fun ProviderMessage(message: String, onAccent: Boolean) {
    FrostSurface(
        colors = sectionPlateColors(onAccent),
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
    // Enlarged labels no longer fit side by side, so the glyphs stand alone and carry the names.
    val labelled = LocalDensity.current.fontScale < LARGE_FONT_SCALE
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
    ) {
        actions.forEach { action ->
            val (labelRes, iconRes, onClick) = when (action) {
                HomeAction.UPDATE -> Triple(
                    if (updating) R.string.home_action_updating else R.string.home_action_update,
                    R.drawable.ic_refresh_24dp,
                    onUpdate,
                )
                HomeAction.CABINET -> Triple(
                    R.string.home_action_cabinet,
                    R.drawable.ic_account_24dp,
                    {
                        card.info?.webPageUrl?.let(onOpenLink)
                        Unit
                    },
                )
                HomeAction.SUPPORT -> Triple(
                    R.string.home_action_support,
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
            val label = stringResource(labelRes)
            RowActionButton(
                label = label,
                iconRes = iconRes,
                onClick = onClick,
                modifier = Modifier.weight(1f),
                // Three labels do not fit one line beside their glyphs on a 360 dp phone.
                stacked = actions.size > 2,
                labelled = labelled,
                colors = when {
                    // The action that resolves the issue wears the colour of the strip that explains
                    // it. It is the same button as its neighbours: it used to be a 32 dp chip, so the
                    // one action that mattered was the smallest target of the row.
                    action == hot -> FrostSurfaceColors(warning.chip, warning.onChip)
                    // The translucent white plate every other block below the card uses, with
                    // the page's own white foreground. It was a solid white plate with
                    // `colorScheme.primary` as its glyph, and in the dark theme that primary is
                    // a pale blue: 1.70:1 on white, i.e. the label was nearly invisible while
                    // the plate itself glared out of the accent field.
                    onAccent -> FrostSurfaceColors(
                        Color.White.copy(alpha = HOME_ON_ACCENT_OVERLAY),
                        ACCENT_ON_PAGE,
                    )
                    else -> frostSecondaryActionColors(enabled = true)
                },
            )
        }
    }
}

/** The text size from which side-by-side labels of this screen are ellipsized on a 360 dp wide phone. */
internal const val LARGE_FONT_SCALE = 1.3f

/**
 * One secondary action of the row; [stacked] puts the glyph above the label, and without [labelled]
 * the glyph is alone and speaks the label. It is the same tile as [FrostSecondaryButton], drawn with an
 * explicit pair so the action row can sit on the accent without leaving a scheme colour on a
 * background it was not measured against. The row is the only caller.
 */
@Composable
private fun RowActionButton(
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    stacked: Boolean,
    labelled: Boolean,
    modifier: Modifier = Modifier,
    colors: FrostSurfaceColors,
) {
    FrostSurface(
        colors = colors,
        modifier = modifier.defaultMinSize(minHeight = FrostSpacing.touchTarget),
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = label,
    ) {
        val glyphAndLabel = @Composable {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!labelled) {
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = FrostSpacing.touchTarget),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(iconRes), contentDescription = label, modifier = Modifier.size(24.dp)) }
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
 * A text-only action on a strip. The colour is the strip's own foreground, not a scheme tone: the
 * strip is what knows which background the text was measured against.
 */
@Composable
private fun StripTextButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .defaultMinSize(minHeight = FrostSpacing.touchTarget)
            .clip(FrostRadius.tile)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = label)
            .padding(horizontal = FrostSpacing.m),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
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
        onAccent -> FrostSurfaceColors(Color.White.copy(alpha = HOME_ON_ACCENT_OVERLAY), ACCENT_ON_PAGE)
        else -> frostRaisedColors()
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
                StripTextButton(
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
            StripTextButton(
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
