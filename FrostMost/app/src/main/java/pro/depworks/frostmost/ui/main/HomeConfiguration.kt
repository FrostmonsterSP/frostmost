package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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

/** The rows of [HomeConfigurationList]: the fixed layout must leave room for all of them. */
internal const val HOME_CONFIGURATION_ROWS = 3

@Composable
internal fun HomeConfigurationList(
    groupId: String,
    onOpenServers: () -> Unit,
    onOpenBypassApps: () -> Unit,
    routingAvailable: Boolean,
    preset: RoutingType?,
    presetLoaded: Boolean,
    onAction: (MainAction) -> Unit,
    mainViewModel: MainViewModel,
    uiState: MainUiState,
    dialogs: HomeDialogs,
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
    // The window of one server outlives the servers window that opened it: ⋯ on a row closes the
    // list and leaves this one open, so it is hosted here, beside the rows on the home screen.
    dialogs.ServerWindow(rows = serverRows.rows, confirmRemove = uiState.confirmRemove)
    val bottomBar = if (zonePolicy == HomeZonePolicy.Columns) {
        0.dp // The two-column layout consumes the safe drawing insets around both columns.
    } else {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    }
    val rules: @Composable () -> Unit = {
        RulesRow(preset, presetLoaded, routingAvailable, onAction, onAddOwnRules, onAccent)
    }
    // "Servers" opens a window that holds the list, its search and its commands ([ServersWindow]).
    val servers: @Composable () -> Unit = {
        SectionLinkRow(title = stringResource(R.string.home_servers), onOpen = onOpenServers, onAccent = onAccent)
    }
    // It opens a screen, so it states its value in words: a switch would promise a toggle.
    val bypassApps: @Composable () -> Unit = {
        SectionLinkRow(
            title = stringResource(R.string.home_bypass_apps),
            value = stringResource(if (uiState.appBypassEnabled) R.string.home_bypass_on else R.string.home_bypass_off),
            openLabel = stringResource(R.string.home_bypass_settings),
            onOpen = onOpenBypassApps,
            onAccent = onAccent,
        )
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
            servers()
            bypassApps()
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            item(key = "routing") { rules() }
            item(key = "servers") { servers() }
            item(key = "bypassApps") { bypassApps() }
        }
    }
}

/** A section that only leads somewhere: the same shape as "Rules", with an optional short [value]. */
@Composable
private fun SectionLinkRow(
    title: String,
    onOpen: () -> Unit,
    onAccent: Boolean,
    value: String? = null,
    openLabel: String? = null,
) {
    FrostSurface(
        colors = sectionPlateColors(onAccent),
        onClick = onOpen,
        onClickLabel = openLabel,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = FrostSpacing.rowHeight).padding(horizontal = FrostSpacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = sectionContent(onAccent),
            )
            if (value != null) {
                Text(value, style = MaterialTheme.typography.bodyMedium, color = sectionMuted(onAccent))
            }
            Icon(painterResource(R.drawable.ic_chevron_right_24dp), contentDescription = null)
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
 * The servers window: the search on top, then the servers of [groupId], then the list commands.
 * A query replaces the list and the commands with its matches. Choosing a server closes the window,
 * like choosing a preset closes "Rules".
 */
@Composable
internal fun ServersWindow(
    groupId: String,
    mainViewModel: MainViewModel,
    selectedGuid: String?,
    isTesting: Boolean,
    isRunning: Boolean,
    dialogs: HomeDialogs,
    onAction: (MainAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable(groupId) { mutableStateOf("") }
    val group by mainViewModel.serverGroupState(groupId).collectAsStateWithLifecycle()
    FrostModal(
        title = stringResource(R.string.home_servers),
        onDismiss = onDismiss,
        keepsInput = query.isNotEmpty(),
    ) {
        SearchTextField(query, { query = it }, Modifier.fillMaxWidth())
        if (query.isBlank()) {
            if (group.rows.isEmpty()) {
                Text(
                    stringResource(R.string.home_servers_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ServerList(groupId, group.rows, selectedGuid, dialogs, onAction, onDismiss)
            }
            serversModalGroups(isTesting).forEach { commands ->
                FrostModalGroup(stringResource(commands.titleRes)) {
                    commands.items.forEach { action ->
                        val enabled = isServersActionEnabled(action, isRunning)
                        FrostModalItem(
                            stringResource(action.labelRes),
                            danger = action.isDanger,
                            enabled = enabled,
                            note = if (enabled) null else stringResource(R.string.home_restart_off),
                            onClick = {
                                onDismiss()
                                dialogs.onMenu(action, groupId)
                            },
                        )
                    }
                }
            }
        } else {
            // A new query must never briefly offer a result from the preceding one.
            key(groupId, query) {
                val matches = remember { mainViewModel.serverMatches(groupId, query) }
                val results by matches.collectAsStateWithLifecycle(initialValue = null)
                results?.let { rows ->
                    if (rows.isEmpty()) {
                        Text(stringResource(R.string.home_search_nothing, query.trim()))
                    } else {
                        ServerList(groupId, rows, selectedGuid, dialogs, onAction, onDismiss, locateSelected = false)
                    }
                }
            }
        }
    }
}

/**
 * The rows of the servers window, in a viewport bounded inside the modal's scrollable body so a
 * large subscription does not push the commands out of reach. With [locateSelected] the list opens
 * on the selected server: the position is looked up by GUID once the rows are there and only moves
 * the scroll, it never names a server.
 */
@Composable
private fun ServerList(
    groupId: String,
    rows: List<ServerRowUiModel>,
    selectedGuid: String?,
    dialogs: HomeDialogs,
    onAction: (MainAction) -> Unit,
    onDismiss: () -> Unit,
    locateSelected: Boolean = true,
) {
    val listState = rememberLazyListState()
    var located by rememberSaveable(groupId) { mutableStateOf(!locateSelected) }
    LaunchedEffect(rows, located) {
        if (located || rows.isEmpty()) return@LaunchedEffect
        val position = rows.indexOfFirst { it.guid == selectedGuid }
        if (position > 0) listState.scrollToItem(position)
        located = true
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
        items(rows, key = { it.guid }) { row ->
            ServerRow(
                row, row.guid == selectedGuid, dialogs,
                onAction = { action ->
                    onDismiss()
                    onAction(action)
                },
                onAccent = false,
                onOpenMenu = onDismiss,
            )
        }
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
    modifier: Modifier,
) {
    val label = stringResource(R.string.home_search_servers)
    FrostSurface(
        colors = frostInnerColors(),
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
                tint = sectionMuted(false),
            )
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = sectionContent(false),
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(sectionContent(false)),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            label,
                            modifier = Modifier.clearAndSetSemantics {},
                            style = MaterialTheme.typography.bodyMedium,
                            color = sectionMuted(false),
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
