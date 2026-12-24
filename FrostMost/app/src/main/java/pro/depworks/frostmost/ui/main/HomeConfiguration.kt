package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

/** The width from which the two rows stand side by side without wrapping, at the normal text size. */
private val HOME_PAIRED_ROWS_WIDTH = 640.dp

/**
 * "Rules" and "Apps with bypass", side by side where the width allows it. The page never scrolls, so
 * the rows are plain eager content. In a page too low for them they are [compact]: two small buttons in one line.
 */
@Composable
internal fun HomeConfigurationList(
    compact: Boolean,
    groupId: String,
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
    // Held above the arrangements, so the window of the rules survives a change of arrangement.
    var choosingRules by rememberSaveable(routingAvailable) { mutableStateOf(false) }
    if (choosingRules && routingAvailable) {
        RulesWindow(preset, presetLoaded, onAction, onAddOwnRules, onDismiss = { choosingRules = false })
    }
    val rulesTitle = stringResource(R.string.home_rules)
    val rulesValue = when {
        !routingAvailable -> stringResource(R.string.home_rules_no_subscription)
        !presetLoaded -> stringResource(R.string.home_rules_choose)
        else -> stringResource(routingPresetLabelRes(preset))
    }
    val bypassTitle = stringResource(R.string.home_bypass_apps)
    val bypassValue = stringResource(if (uiState.appBypassEnabled) R.string.home_bypass_on else R.string.home_bypass_off)
    val bypassOpen = stringResource(R.string.home_bypass_settings)
    if (compact) {
        val bypassShort = stringResource(R.string.home_bypass_short)
        val fit = rememberHomeTextFit()
        val style = MaterialTheme.typography.labelMedium
        val longest = maxOf(fit.width(rulesTitle, style), fit.width(bypassShort, style))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cell = (maxWidth - FrostSpacing.s) / 2
            val labelled = homeLabelsFit() && longest + ACTION_GLYPH + FrostSpacing.xs + FrostSpacing.m * 2 <= cell
            val plate = homePlateColors(onAccent)
            Row(horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
                // The values have no room here and are only spoken.
                RowActionButton(
                    label = rulesTitle,
                    iconRes = R.drawable.ic_routing_24dp,
                    onClick = { choosingRules = true },
                    stacked = false,
                    labelled = labelled,
                    modifier = Modifier.weight(1f).semantics { stateDescription = rulesValue },
                    colors = if (routingAvailable) plate else plate.copy(content = sectionMuted(onAccent)),
                    enabled = routingAvailable,
                )
                RowActionButton(
                    label = bypassShort,
                    iconRes = R.drawable.ic_per_apps_24dp,
                    onClick = onOpenBypassApps,
                    stacked = false,
                    labelled = labelled,
                    modifier = Modifier.weight(1f).semantics { stateDescription = bypassValue },
                    colors = plate,
                    name = bypassTitle,
                    onClickLabel = bypassOpen,
                )
            }
        }
        return
    }
    val rules = @Composable { modifier: Modifier, width: Dp ->
        SectionRow(
            title = rulesTitle,
            value = rulesValue,
            onOpen = { choosingRules = true },
            onAccent = onAccent,
            modifier = modifier,
            width = width,
            enabled = routingAvailable,
        )
    }
    val bypass = @Composable { modifier: Modifier, width: Dp ->
        // It opens a screen, so it states its value in words: a switch would promise a toggle.
        SectionRow(
            title = bypassTitle,
            value = bypassValue,
            openLabel = bypassOpen,
            onOpen = onOpenBypassApps,
            onAccent = onAccent,
            modifier = modifier,
            width = width,
        )
    }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= HOME_PAIRED_ROWS_WIDTH * fontScale) {
            Row(
                // Both plates take the height of the taller one.
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
            ) {
                val half = (this@BoxWithConstraints.maxWidth - FrostSpacing.s) / 2
                rules(Modifier.weight(1f).fillMaxHeight(), half)
                bypass(Modifier.weight(1f).fillMaxHeight(), half)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(homeGap(FrostSpacing.s, FrostSpacing.xs))) {
                rules(Modifier.fillMaxWidth(), this@BoxWithConstraints.maxWidth)
                bypass(Modifier.fillMaxWidth(), this@BoxWithConstraints.maxWidth)
            }
        }
    }
}

/** The chevron at the end of a row. */
private val ROW_CHEVRON = 24.dp

/**
 * One row of the home screen: a name, its current [value] and a chevron. A row that is not [enabled] is
 * muted and leads nowhere. The value stands at the end of the line, or under the name when a row of [width]
 * has no room for both. The width is passed in: rows side by side share a height through intrinsics, which
 * a row that measures its own width does not support.
 */
@Composable
private fun SectionRow(
    title: String,
    value: String,
    onOpen: () -> Unit,
    onAccent: Boolean,
    modifier: Modifier,
    width: Dp,
    openLabel: String? = null,
    enabled: Boolean = true,
) {
    val muted = sectionMuted(onAccent)
    val titleStyle = MaterialTheme.typography.titleMedium
    val valueStyle = MaterialTheme.typography.bodyMedium
    val fit = rememberHomeTextFit()
    val chevron = if (enabled) ROW_CHEVRON + FrostSpacing.s else 0.dp
    val oneLine = fit.width(title, titleStyle) + FrostSpacing.s + fit.width(value, valueStyle) + chevron <=
        width - FrostSpacing.l * 2
    FrostSurface(
        colors = homePlateColors(onAccent),
        onClick = onOpen,
        onClickLabel = openLabel,
        enabled = enabled,
        modifier = modifier,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .heightIn(min = homeGap(FrostSpacing.rowHeight, FrostSpacing.touchTarget))
                .padding(horizontal = FrostSpacing.l, vertical = FrostSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            val name = @Composable { textModifier: Modifier ->
                Text(title, textModifier, style = titleStyle, color = if (enabled) LocalContentColor.current else muted)
            }
            if (oneLine) {
                name(Modifier.weight(1f))
                Text(value, style = valueStyle, color = muted)
            } else {
                Column(Modifier.weight(1f)) {
                    name(Modifier)
                    Text(value, style = valueStyle, color = muted)
                }
            }
            if (enabled) {
                Icon(
                    painterResource(R.drawable.ic_chevron_right_24dp),
                    contentDescription = null,
                    modifier = Modifier.size(ROW_CHEVRON),
                )
            }
        }
    }
}

/**
 * The plate of a block or a control that sits on the page itself: one translucent white tone with the
 * page's own foreground on the accent, [neutral] otherwise. A scheme colour drawn over the accent reads
 * as a hole in it, and one alpha ([HOME_ON_ACCENT_OVERLAY]) is what the contrast tests measure.
 */
@Composable
internal fun homePlateColors(onAccent: Boolean, neutral: FrostSurfaceColors = frostCardColors()): FrostSurfaceColors =
    if (onAccent) FrostSurfaceColors(Color.White.copy(alpha = HOME_ON_ACCENT_OVERLAY), ACCENT_ON_PAGE) else neutral

/**
 * The second line of a section. On the accent page it is `on-accent-muted`, the only secondary tone
 * measured against both the accent and the section's plate.
 */
@Composable
private fun sectionMuted(onAccent: Boolean): Color =
    if (onAccent) ACCENT_ON_PAGE_MUTED else MaterialTheme.colorScheme.onSurfaceVariant

/** The choice of a routing preset, with the way to add own rules below it. */
@Composable
private fun RulesWindow(
    preset: RoutingType?,
    presetLoaded: Boolean,
    onAction: (MainAction) -> Unit,
    onAddOwnRules: () -> Unit,
    onDismiss: () -> Unit,
) {
    FrostChoiceModal(
        title = stringResource(R.string.home_rules),
        options = routingChoices(preset, presetLoaded),
        optionLabel = { stringResource(routingPresetLabelRes(it.type)) },
        selected = if (presetLoaded) HomeRuleChoice(preset) else null,
        optionEnabled = { it.enabled },
        onSelected = { choice -> choice.type?.let { onAction(MainAction.ApplyRoutingPreset(it)) } },
        onDismiss = onDismiss,
        footer = {
            FrostTextButton(label = stringResource(R.string.home_rules_add_own), onClick = {
                onDismiss()
                onAddOwnRules()
            })
        },
    )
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
                    color = LocalContentColor.current,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(LocalContentColor.current),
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
