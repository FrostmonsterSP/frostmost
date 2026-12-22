package pro.depworks.frostmost.ui.main

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import pro.depworks.frostmost.ui.compose.frostCardColors
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.frostRaisedColors
import pro.depworks.frostmost.ui.compose.frostPrimaryActionColors
import pro.depworks.frostmost.ui.compose.frostSecondaryActionColors
import pro.depworks.frostmost.ui.compose.topBarOnAccentColors

/**
 * Home screen of the fork: which subscription, whether the VPN is on, and how to turn it on.
 * Durable state comes from [MainViewModel]; only expansion, menus and the search field are local.
 *
 * The screen follows the FrostMost map: a fixed connection area (top bar, subscription row, hero
 * card, quick actions, message) above a scrollable configuration area (routing and servers, opening
 * in place). On a window too short to keep the connection area usable the whole page becomes one
 * scroll container instead, so nothing is clipped or shrunk away.
 */
@Composable
fun HomeScreen(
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
    val issue = card?.let { resolveHomeIssue(it, uiState.homeIssue) }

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
    //
    // The configuration area is one lazy list so the page has a single vertical scroll owner; the
    // screen falls back to scrolling the page itself when the connection area cannot stay fixed.
    var sectionState by rememberSaveable(stateSaver = homeSectionStateSaver) { mutableStateOf(HomeSectionState()) }
    // This copy is the source of truth for the server search: the ViewModel's filter is cleared by
    // other actions, so the field cannot read it back.
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // A selection made elsewhere (a share dialog, the subscription editor) must still be findable.
    LaunchedEffect(shownId) {
        if (searchQuery.isNotEmpty()) {
            searchQuery = ""
            onAction(MainAction.Search(""))
        }
    }
    val isTelevision = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    val windowSize = LocalWindowInfo.current.containerSize
    val fixedZonePolicy = with(LocalDensity.current) {
        homeZonePolicy(isTelevision, windowSize.width.toDp(), windowSize.height.toDp())
    }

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
    dialogs.Show(confirmRemove = uiState.confirmRemove, qrBitmap = uiState.shareQRCodeBitmap)
    (uiState.importState as? HomeImportState.Confirm)?.let { HomeLinkConfirm(it, onAction) }

    // Downloading replaces the page (never an empty home); first run shows only its form.
    if (uiState.importState is HomeImportState.Downloading) {
        HomeDownloading()
        return
    }
    val serverCount = uiState.serverCount
    if (serverCount != null && shouldShowFirstRun(cards, serverCount)) {
        HomeFirstRun(
            failed = uiState.importState as? HomeImportState.Failed,
            isTelevision = isTelevision,
            onAction = onAction,
            onOtherWays = { sheet = HomeSheet.AddWithoutInput },
        )
        return
    }

    // The server search is the only text input of the page itself. With the keyboard up, the fixed
    // connection area would leave its results no room, so it steps aside until the keyboard closes.
    // A sheet has its own input and its own window: the page behind it must not move.
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val imeVisible by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }

    HomeFixedZoneLayout(
        page = page,
        showConnectionArea = !imeVisible || sheet != null,
        header = {
            HomeTopBar(
                connection = connection,
                page = page,
                onAccent = onAccent,
                onAdd = { sheet = HomeSheet.Add },
                onMore = { sheet = HomeSheet.More },
            )
        },
        connectionArea = {
            if (card == null) {
                HomeEmpty(onAdd = { sheet = HomeSheet.Add })
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap)) {
                    if (isTelevision) {
                        HomeTelevisionSubscription(
                            cards = cards,
                            card = card,
                            connection = connection,
                            onAccent = onAccent,
                            onSwitch = { id -> onAction(MainAction.SwitchSubscription(id, card.id)) },
                            onToggle = { onAction(MainAction.ToggleService) },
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
                            onConfigure = onEditSubscription,
                        )
                    }
                    HomeActionRow(
                        card = card,
                        issue = issue,
                        updating = isLoading,
                        onAccent = onAccent,
                        onUpdate = { onAction(MainAction.UpdateGroupSubscription(card.id)) },
                        onOpenLink = { url -> onAction(MainAction.OpenSubscriptionLink(url)) },
                    )
                    HomeBypassAppsRow(
                        enabled = uiState.appBypassEnabled,
                        onAccent = onAccent,
                        onClick = { onNavigate(MainDestination.PerAppProxy) },
                    )
                    issue?.let {
                        HomeIssueStrip(
                            issue = it,
                            onAccent = onAccent,
                            onOtherServer = { sectionState = sectionState.expand(HomeSection.Servers) },
                            onAllowVpn = { onAction(MainAction.ToggleService) },
                        )
                    }
                    card.announce?.takeIf { it.isNotBlank() }?.let { text ->
                        HomeAnnounceStrip(cardId = card.id, text = text, onAccent = onAccent)
                    }
                }
            }
        },
        configuration = {
            HomeConfigurationList(
                // The card on screen, so the list always matches it; with no card at all the
                // stored selection is the only group there is to show.
                groupId = shownId ?: uiState.selectedGroupId,
                sectionState = sectionState,
                onSectionChange = { next -> sectionState = next },
                // Routing needs a card: with no subscription there is no preset to change.
                routingAvailable = card != null,
                preset = uiState.routingPreset,
                presetLoaded = uiState.routingPresetLoaded,
                selectedServerName = serverName,
                searchQuery = searchQuery,
                onSearchQueryChange = { query ->
                    searchQuery = query
                    onAction(MainAction.Search(query))
                },
                onAction = onAction,
                mainViewModel = mainViewModel,
                uiState = uiState,
                dialogs = dialogs,
                isTesting = uiState.isTesting,
                onAddOwnRules = { sheet = HomeSheet.Add },
                // Tells the list whether it is the scroll owner or the page is: claiming the
                // viewport inside the page's own scroll crashes with infinite height constraints.
                zonePolicy = fixedZonePolicy,
                // The same flag the blocks above the list read, passed rather than derived again:
                // the sections are drawn on the accent too, and with the scheme's opaque surface
                // they read as holes in the page.
                onAccent = onAccent,
            )
        },
        fixedZone = fixedZonePolicy,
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
        BrandMark(onAccent = onAccent, onClick = onMore)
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
 * The brand mark leading the top bar, so the bar opens with the product's own sign rather than with
 * bare text.
 *
 * It opens the system menu, and nothing else on the page does, so it stands on a plate of its own:
 * a bare mark read as decoration. The plate has the size and the corner of the "Add" button at the
 * other end of the bar, in a quieter tone, so "Add" stays the main action. The mark takes the
 * plate's foreground; both vectors carry the same geometry, see `drawable/ic_brand_mark.xml`.
 *
 * Box size: the mark is drawn 14..86 on its 100-unit canvas, so the ink is 72 % of
 * [BRAND_MARK_SIZE]. 32 dp of box gives 23 dp of ink on the 48 dp plate.
 */
@Composable
private fun BrandMark(onAccent: Boolean, onClick: () -> Unit) {
    val openMenu = stringResource(R.string.home_open_menu)
    FrostSurface(
        colors = if (onAccent) {
            topBarOnAccentColors()
        } else {
            FrostSurfaceColors(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        modifier = Modifier
            .size(FrostSpacing.touchTarget)
            .semantics { contentDescription = openMenu },
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = openMenu,
    ) {
        Icon(
            painterResource(
                if (onAccent) R.drawable.ic_brand_mark_on_accent else R.drawable.ic_brand_mark
            ),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.Center)
                .size(BRAND_MARK_SIZE),
        )
    }
}

/**
 * The entry to the app bypass settings. It opens a screen, so it states its value in words and ends
 * with a chevron: it used to draw a switch, which promised a toggle that a tap did not perform.
 */
@Composable
private fun HomeBypassAppsRow(enabled: Boolean, onAccent: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.home_bypass_apps)
    val state = stringResource(if (enabled) R.string.home_bypass_on else R.string.home_bypass_off)
    FrostSurface(
        colors = if (onAccent) topBarOnAccentColors() else frostCardColors(),
        shape = FrostRadius.tile,
        onClick = onClick,
        onClickLabel = stringResource(R.string.home_bypass_settings),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.m, vertical = FrostSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text(state, style = MaterialTheme.typography.bodySmall)
            Icon(
                painterResource(R.drawable.ic_chevron_right_24dp),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Side of the brand mark's box. The mark is drawn 14..86 on its 100-unit canvas, so the ink is
 * 72 % of this value; 32 dp of box gives 23 dp of ink.
 */
private val BRAND_MARK_SIZE = 32.dp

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

internal enum class HomeZonePolicy { Fixed, ScrollAll, TelevisionColumns }

private val MIN_FIXED_ZONE_WINDOW = 480.dp
private val MIN_TELEVISION_COLUMNS_WIDTH = 840.dp
private val MIN_TELEVISION_COLUMNS_HEIGHT = 360.dp

internal fun homeZonePolicy(isTelevision: Boolean, width: Dp, height: Dp): HomeZonePolicy = when {
    isTelevision && width >= MIN_TELEVISION_COLUMNS_WIDTH && height >= MIN_TELEVISION_COLUMNS_HEIGHT ->
        HomeZonePolicy.TelevisionColumns
    height < MIN_FIXED_ZONE_WINDOW -> HomeZonePolicy.ScrollAll
    else -> HomeZonePolicy.Fixed
}

/**
 * Saves the open sections by name, so rotation and process death reopen what the user had open.
 * Names, not ordinals, so a saved state stays readable if the enum gains a member.
 */
private val homeSectionStateSaver = listSaver<HomeSectionState, String>(
    save = { state -> state.expanded.map { it.name } },
    restore = { names -> HomeSectionState(HomeSection.entries.filter { it.name in names }.toSet()) },
)

@Composable
private fun HomeFixedZoneLayout(
    page: FrostSurfaceColors,
    header: @Composable () -> Unit,
    connectionArea: @Composable () -> Unit,
    configuration: @Composable () -> Unit,
    fixedZone: HomeZonePolicy,
    showConnectionArea: Boolean,
    undo: @Composable () -> Unit,
) {
    val televisionColumns = fixedZone == HomeZonePolicy.TelevisionColumns
    val insets = if (televisionColumns) {
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
    } else {
        // The bottom stays open: the list scrolls behind the navigation bar and pads its own end.
        Modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .imePadding()
    }
    Box(Modifier.fillMaxSize().background(page.container).then(insets)) {
        // A stacked page stops growing on a tablet; the accent behind it still fills the window.
        val stackedPage = Modifier
            .align(Alignment.TopCenter)
            .widthIn(max = FrostSpacing.maxContentWidth)
            .fillMaxSize()
        when (fixedZone) {
            HomeZonePolicy.TelevisionColumns -> Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = FrostSpacing.xxl, vertical = FrostSpacing.xl),
            ) {
                header()
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(FrostSpacing.l),
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = FrostSpacing.screenH, top = FrostSpacing.cardGap),
                    ) { connectionArea() }
                    Box(Modifier.weight(1f)) { configuration() }
                }
                undo()
            }
            HomeZonePolicy.Fixed -> Column(stackedPage) {
                header()
                // A fixed area of natural height: the card decides how tall it is, never a constant.
                if (showConnectionArea) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = FrostSpacing.screenH, end = FrostSpacing.screenH, top = FrostSpacing.xs),
                    ) { connectionArea() }
                }
                // Filling what the connection area leaves: the list, not the page, scrolls here.
                Box(Modifier.weight(1f)) { configuration() }
            }
            HomeZonePolicy.ScrollAll -> Column(
                stackedPage.verticalScroll(rememberScrollState()),
            ) {
                header()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = FrostSpacing.screenH, end = FrostSpacing.screenH, top = FrostSpacing.xs),
                ) { connectionArea() }
                // The page already scrolls, so the list wraps its content instead of claiming a
                // viewport of its own; two nested vertical scrollers are what the spec forbids.
                configuration()
            }
        }
        if (!televisionColumns) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
            ) { undo() }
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
    // With enlarged text three labels no longer fit side by side, so the actions take a line each.
    val onePerLine = actions.size > 2 && LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        maxItemsInEachRow = if (onePerLine) 1 else actions.size,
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
                    R.drawable.ic_about_24dp,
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
                stacked = actions.size > 2 && !onePerLine,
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
private const val LARGE_FONT_SCALE = 1.3f

/**
 * One secondary action of the row; [stacked] puts the glyph above the label. It is the same tile as [FrostSecondaryButton], drawn with an
 * explicit pair so the action row can sit on the accent without leaving a scheme colour on a
 * background it was not measured against. The row is the only caller.
 */
@Composable
private fun RowActionButton(
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    stacked: Boolean,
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
        if (stacked) {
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
    onAllowVpn: () -> Unit,
) {
    val text = when (issue) {
        is HomeIssue.UpdateFailed -> updateFailedDate(issue)
            ?.let { stringResource(R.string.home_issue_update_failed_on, formatHomeDate(it)) }
            ?: stringResource(R.string.home_issue_update_failed)
        HomeIssue.ServerUnreachable -> stringResource(R.string.home_issue_server)
        HomeIssue.Expired -> stringResource(R.string.home_issue_expired)
        HomeIssue.TrafficExhausted -> stringResource(R.string.home_issue_traffic)
        HomeIssue.VpnPermissionDenied -> stringResource(R.string.home_issue_permission)
    }
    val action: Pair<String, () -> Unit>? = when (issue) {
        HomeIssue.ServerUnreachable -> stringResource(R.string.home_issue_server_action) to onOtherServer
        HomeIssue.VpnPermissionDenied -> stringResource(R.string.home_issue_permission_action) to onAllowVpn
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
 * Provider message: two lines, expands on tap. Expansion is visual state only, saved per card id.
 * On the accent page it takes the translucent white plate; the card keeps its own pair otherwise.
 */
@Composable
private fun HomeAnnounceStrip(
    cardId: String,
    text: String,
    onAccent: Boolean,
) {
    var expanded by rememberSaveable(cardId) { mutableStateOf(false) }
    val toggleLabel = stringResource(if (expanded) R.string.home_announce_collapse else R.string.home_announce_expand)
    val state = stringResource(if (expanded) R.string.home_announce_expanded else R.string.home_announce_collapsed)
    FrostSurface(
        colors = if (onAccent) {
            FrostSurfaceColors(Color.White.copy(alpha = HOME_ON_ACCENT_OVERLAY), ACCENT_ON_PAGE)
        } else {
            frostCardColors()
        },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { stateDescription = state },
        onClick = { expanded = !expanded },
        onClickLabel = toggleLabel,
    ) {
        Row(
            Modifier.padding(FrostSpacing.m),
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            Icon(
                painterResource(R.drawable.ic_about_24dp),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = LocalContentColor.current,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Shown while a switch made during a connection can still be undone.
 *
 * It floats over the bottom edge, where the page behind it is either the neutral background or the
 * accent, so it always paints an opaque plate of its own instead of taking whatever it covers. With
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
            bottom = FrostSpacing.s,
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
