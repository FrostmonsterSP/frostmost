package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pro.depworks.frostmost.R
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.ui.compose.FrostChoiceModal
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostModalGroup
import pro.depworks.frostmost.ui.compose.FrostModalItem
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.frostCardColors
import pro.depworks.frostmost.ui.compose.frostInnerColors

@Composable
internal fun HomeConfigurationList(
    groupId: String,
    focusServers: Boolean,
    onServersFocused: () -> Unit,
    routingAvailable: Boolean,
    preset: RoutingType?,
    presetLoaded: Boolean,
    selectedServerName: String?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onAction: (MainAction) -> Unit,
    mainViewModel: MainViewModel,
    uiState: MainUiState,
    dialogs: HomeDialogs,
    isTesting: Boolean,
    onAddOwnRules: () -> Unit,
    /**
     * Whether this list owns the vertical scroll of the page ([HomeZonePolicy.Fixed]) or the page
     * itself scrolls ([HomeZonePolicy.ScrollAll]). Only the owner may claim the viewport: a lazy
     * list measured with an infinite maximum height throws, which is exactly what happens when the
     * page scrolls and the list still asks for `fillMaxSize` inside it.
     */
    zonePolicy: HomeZonePolicy,
    /**
     * The screen's one "the page is painted with the subscription accent" flag, passed down rather
     * than derived again: a connected VPN fills the page with the accent, and the sections would
     * otherwise keep drawing the scheme's opaque dark `surface` and read as holes punched in it.
     * When it is false the sections keep exactly the tone they had.
     */
    onAccent: Boolean,
) {
    val serverRows by mainViewModel.serverGroupState(groupId).collectAsStateWithLifecycle()
    // The server window lives beside the list, not inside a lazy item: a scrolled-away row must not
    // take its open window with it.
    dialogs.ServerWindow(rows = serverRows.rows, confirmRemove = uiState.confirmRemove)
    val bottomBar = if (zonePolicy == HomeZonePolicy.Columns) {
        0.dp // The two-column layout consumes the safe drawing insets around both columns.
    } else {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    }
    val listState = rememberLazyListState()
    val headingFocus = remember { FocusRequester() }
    val headingView = remember { BringIntoViewRequester() }
    LaunchedEffect(focusServers, zonePolicy) {
        if (!focusServers) return@LaunchedEffect
        if (zonePolicy == HomeZonePolicy.ScrollAll) {
            headingView.bringIntoView()
        } else {
            // The first item is the rules row. Compose the heading before requesting focus.
            listState.scrollToItem(1)
        }
        headingFocus.requestFocus()
        onServersFocused()
    }

    val rules: @Composable () -> Unit = {
        RulesRow(preset, presetLoaded, routingAvailable, onAction, onAddOwnRules, onAccent)
    }
    val header: @Composable () -> Unit = {
        FrostSurface(colors = sectionPlateColors(onAccent), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = FrostSpacing.xs)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // Preserve space for the heading on narrow screens and at large font sizes.
                    val showLabel = maxWidth >= 300.dp * LocalDensity.current.fontScale
                    Row(
                        Modifier.fillMaxWidth().padding(start = FrostSpacing.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f)
                                .bringIntoViewRequester(headingView)
                                .focusRequester(headingFocus)
                                .focusable()
                                .semantics(mergeDescendants = true) { heading() },
                        ) {
                            Text(stringResource(R.string.home_servers), style = MaterialTheme.typography.titleMedium)
                            Text(
                                selectedServerName ?: stringResource(R.string.home_server_none),
                                style = MaterialTheme.typography.bodySmall,
                                color = sectionMuted(onAccent),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        CheckTestButton(groupId, isTesting, onAction, onAccent, showLabel)
                        ServersListMenuButton(onMenu = dialogs::onMenu, onAccent = onAccent)
                    }
                }
                ServerSearchField(searchQuery, onSearchQueryChange, onAccent)
                if (serverRows.rows.isEmpty()) {
                    Text(
                        if (searchQuery.isBlank()) stringResource(R.string.home_servers_empty)
                        else stringResource(R.string.home_search_nothing, searchQuery.trim()),
                        modifier = Modifier.padding(horizontal = FrostSpacing.cardPadding, vertical = FrostSpacing.m),
                        style = MaterialTheme.typography.bodyMedium,
                        color = sectionMuted(onAccent),
                    )
                }
            }
        }
    }
    val rowContent: @Composable (ServerRowUiModel) -> Unit = { row ->
        FrostSurface(colors = sectionPlateColors(onAccent), modifier = Modifier.fillMaxWidth()) {
            ServerRow(row, row.guid == uiState.selectedGuid, dialogs, onAction, onAccent)
        }
    }
    val padding = PaddingValues(
        start = FrostSpacing.screenH,
        end = FrostSpacing.screenH,
        top = FrostSpacing.cardGap,
        bottom = bottomBar + FrostSpacing.l,
    )
    if (zonePolicy == HomeZonePolicy.ScrollAll) {
        // The parent scrolls the page and gives this column unbounded height.
        Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
            rules()
            header()
            serverRows.rows.forEach { row ->
                key(row.guid) { rowContent(row) }
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            item(key = "routing") { rules() }
            item(key = "servers") { header() }
            items(serverRows.rows, key = { "server-${it.guid}" }) { row -> rowContent(row) }
        }
    }
}

@Composable
private fun sectionPlateColors(onAccent: Boolean): FrostSurfaceColors =
    if (onAccent) FrostSurfaceColors(Color.White.copy(alpha = HOME_ON_ACCENT_OVERLAY), ACCENT_ON_PAGE)
    else frostCardColors()

/**
 * The foreground of a section's text: `on-accent` / `on-accent-muted` on the accent page, the
 * scheme's own pair otherwise. Every label inside a section goes through one of these two, so no
 * text can fall back to an `onSurface` picked for a background the section is not drawn on.
 */
@Composable
private fun sectionContent(onAccent: Boolean): Color =
    if (onAccent) ACCENT_ON_PAGE else MaterialTheme.colorScheme.onSurface

/**
 * The second line of a section: the summary, the field placeholder and the action glyphs. On the
 * accent page it is `on-accent-muted`, the only secondary tone measured against both the accent and
 * the section's plate.
 */
@Composable
private fun sectionMuted(onAccent: Boolean): Color =
    if (onAccent) ACCENT_ON_PAGE_MUTED else MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun RulesRow(
    preset: RoutingType?,
    presetLoaded: Boolean,
    available: Boolean,
    onAction: (MainAction) -> Unit,
    onAddOwnRules: () -> Unit,
    onAccent: Boolean,
) {
    var choosing by rememberSaveable(available) { mutableStateOf(false) }
    val title = stringResource(R.string.home_rules)
    val summary = when {
        !available -> stringResource(R.string.home_rules_no_subscription)
        !presetLoaded -> stringResource(R.string.home_rules_choose)
        else -> stringResource(routingPresetLabelRes(preset))
    }
    FrostSurface(
        colors = sectionPlateColors(onAccent),
        onClick = { choosing = true },
        enabled = available,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = FrostSpacing.rowHeight).padding(horizontal = FrostSpacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (available) sectionContent(onAccent) else sectionMuted(onAccent),
            )
            Text(
                summary,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyMedium,
                color = sectionMuted(onAccent),
            )
            if (available) Icon(painterResource(R.drawable.ic_chevron_right_24dp), contentDescription = null)
        }
    }
    if (choosing && available) {
        FrostChoiceModal(
            title = title,
            options = routingChoices(preset, presetLoaded),
            optionLabel = { stringResource(routingPresetLabelRes(it.type)) },
            selected = if (presetLoaded) HomeRuleChoice(preset) else null,
            optionEnabled = { it.enabled },
            onSelected = { choice -> choice.type?.let { onAction(MainAction.ApplyRoutingPreset(it)) } },
            onDismiss = { choosing = false },
            footer = {
                FrostTextButton(label = stringResource(R.string.home_rules_add_own), onClick = {
                    choosing = false
                    onAddOwnRules()
                })
            },
        )
    }
}

/**
 * "Check" / "Stop" of the servers section, at the end of the section
 * header: an icon button whose state is the label too, so it is never an unlabelled glyph.
 * The group travels with the action, so a tap measures the list on screen.
 */
@Composable
private fun CheckTestButton(
    groupId: String,
    isTesting: Boolean,
    onAction: (MainAction) -> Unit,
    onAccent: Boolean,
    showLabel: Boolean,
) {
    val label = stringResource(if (isTesting) R.string.home_check_stop else R.string.home_check)
    Row(
        Modifier
            .heightIn(min = FrostSpacing.touchTarget)
            .clip(FrostRadius.chip)
            .clickable(onClickLabel = label, role = Role.Button) {
                onAction(if (isTesting) MainAction.CancelTesting else MainAction.TestGroupServers(groupId))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (isTesting) R.drawable.ic_stop_24dp else R.drawable.ic_speed_24dp),
            contentDescription = if (showLabel) null else label,
            tint = sectionMuted(onAccent),
            modifier = Modifier.padding(horizontal = if (showLabel) FrostSpacing.xs else FrostSpacing.m).size(24.dp),
        )
        if (showLabel) Text(label, style = MaterialTheme.typography.labelLarge, color = sectionContent(onAccent))
    }
}

/** The list menu of the servers section: delete-all, sorting, bulk test and the subscription refresh. */
@Composable
private fun ServersListMenuButton(onMenu: (MainMoreMenuAction) -> Unit, onAccent: Boolean) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { menuOpen = true }) {
        Icon(
            painterResource(R.drawable.ic_more_vert_24dp),
            contentDescription = stringResource(R.string.home_servers_menu),
            tint = sectionMuted(onAccent),
        )
    }
    if (menuOpen) {
        FrostModal(title = stringResource(R.string.home_servers_menu), onDismiss = { menuOpen = false }) {
            serversModalGroups().forEach { group ->
                FrostModalGroup(stringResource(group.titleRes)) {
                    group.items.forEach { action ->
                        FrostModalItem(
                            stringResource(action.labelRes),
                            danger = action.isDanger,
                            onClick = {
                                menuOpen = false
                                onMenu(action)
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The search field of the servers section. It shows the list the ViewModel already filters, so it
 * sends every keystroke through [MainAction.Search] and keeps its own copy for the field's text.
 */
@Composable
private fun ServerSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onAccent: Boolean,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = FrostSpacing.cardPadding,
                end = FrostSpacing.cardPadding,
                top = FrostSpacing.xs,
                bottom = FrostSpacing.s,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
    ) {
        SearchTextField(
            query = query,
            onQueryChange = onQueryChange,
            modifier = Modifier.weight(1f),
            onAccent = onAccent,
        )
    }
}

/**
 * A single-line search input on the section's inner surface. It carries a visible leading glyph and
 * a clear action, so it is discoverable without knowing the icon.
 */
@Composable
private fun SearchTextField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onAccent: Boolean = false,
) {
    val label = stringResource(R.string.home_search_servers)
    FrostSurface(
        // A field is told apart from the card by its own fill (surfaceContainerLow on surface), the
        // same rule every other block of the app follows now that decorative outlines are gone.
        // On the accent page the section's plate is the field's background — a second, lighter
        // plate inside it would be the only double-toned block on a page that now has one tone.
        colors = if (onAccent) FrostSurfaceColors(Color.Transparent, ACCENT_ON_PAGE) else frostInnerColors(),
        modifier = modifier,
        shape = FrostRadius.chip,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            Icon(
                painterResource(R.drawable.ic_search_24dp),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = sectionMuted(onAccent),
            )
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = sectionContent(onAccent),
                ),
                // The section's own foreground: the scheme's primary is a blue cursor on a blue accent.
                cursorBrush = androidx.compose.ui.graphics.SolidColor(sectionContent(onAccent)),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            label,
                            modifier = Modifier.clearAndSetSemantics {},
                            style = MaterialTheme.typography.bodyMedium,
                            color = sectionMuted(onAccent),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        // A cross, not a bin: above a list of servers a bin reads as "delete them".
                        painterResource(R.drawable.ic_close_24dp),
                        contentDescription = stringResource(R.string.home_search_clear),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
