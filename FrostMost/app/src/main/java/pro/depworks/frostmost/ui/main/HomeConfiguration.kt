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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pro.depworks.frostmost.R
import pro.depworks.frostmost.handler.isManualGroup
import pro.depworks.frostmost.ui.compose.FrostChoiceModal
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.FrostSearchField
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.frostCardColors
import pro.depworks.frostmost.ui.compose.FrostActionModal
import pro.depworks.frostmost.ui.compose.FrostModalGroup
import pro.depworks.frostmost.ui.compose.FrostModalItem
import pro.depworks.frostmost.ui.compose.frostListPlate

/**
 * "Rules" and "Apps": two compact buttons in one line, each with its value. A long value takes a second line, unless
 * the page is too [low] for it.
 */
@Composable
internal fun HomeConfigurationList(
    low: Boolean,
    groupId: String,
    onOpenApps: () -> Unit,
    onOpenRouting: () -> Unit,
    routingAvailable: Boolean,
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
    // The window of one server outlives the servers window that opened it: ⋯ on a row closes the
    // list and leaves this one open, so it is hosted here, beside the rows on the home screen.
    if (dialogs.serverGuid != null) OpenServerWindow(groupId, mainViewModel, dialogs, uiState.confirmRemove)
    val settings = uiState.groupSettings[groupId]
    val listUpdate = uiState.listUpdate?.takeIf { it.groupId == groupId }
    // Held above the arrangements, so the window of the rules survives a change of arrangement.
    var choosingRules by rememberSaveable(routingAvailable) { mutableStateOf(false) }
    if (choosingRules && routingAvailable) {
        RulesWindow(groupId, settings, listUpdate, onAction, onAddOwnRules, onOpenRouting, onDismiss = { choosingRules = false })
    }
    var choosingApps by rememberSaveable { mutableStateOf(false) }
    if (choosingApps) {
        AppsWindow(groupId, settings, listUpdate, onAction, onOpenApps, onDismiss = { choosingApps = false })
    }
    val rulesTitle = stringResource(R.string.home_rules)
    val rulesValue = when {
        !routingAvailable -> stringResource(R.string.home_rules_no_subscription)
        settings == null -> stringResource(R.string.home_rules_choose)
        else -> stringResource(routingPresetLabelRes(settings.preset))
    }
    val appsTitle = stringResource(R.string.home_apps)
    val appsValue = appsValue(settings?.apps ?: HomeApps.All)
    val fit = rememberHomeTextFit()
    val titles = listOf(rulesTitle, appsTitle)
    val values = listOf(rulesValue, appsValue)
    val titleFull = MaterialTheme.typography.labelLarge
    val valueFull = MaterialTheme.typography.labelMedium
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = (maxWidth - FrostSpacing.s) / 2 - FrostSpacing.m * 2
        val titleStyle = remember(fit, titles, titleFull, room) { fit.shrunk(titles, titleFull, room) } ?: titleFull
        val valueStyle = remember(fit, values, valueFull, room, low) {
            fit.shrunk(values, valueFull, room) ?: if (low) null else fit.shrunk(values, valueFull, room, maxLines = 2)
        }
        // Both buttons take the height of the taller one.
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
            CompactButton(
                rulesTitle, rulesValue, titleStyle, valueStyle,
                onOpen = { onAction(MainAction.OpenListWindow); choosingRules = true }, onAccent = onAccent,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                enabled = routingAvailable,
            )
            CompactButton(
                appsTitle, appsValue, titleStyle, valueStyle,
                onOpen = { onAction(MainAction.OpenListWindow); choosingApps = true }, onAccent = onAccent, modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

/** Reads the servers only while the window is open: a check of them changes the rows many times a second. */
@Composable
private fun OpenServerWindow(groupId: String, mainViewModel: MainViewModel, dialogs: HomeDialogs, confirmRemove: Boolean) {
    val servers by mainViewModel.serverGroupState(groupId).collectAsStateWithLifecycle()
    dialogs.ServerWindow(rows = servers.rows, confirmRemove = confirmRemove)
}

/** The value of the "Apps" row. */
@Composable
private fun appsValue(apps: HomeApps): String = when (apps) {
    HomeApps.All -> stringResource(R.string.home_apps_all)
    is HomeApps.Bypass -> stringResource(R.string.home_apps_bypass_count, apps.count)
    is HomeApps.Only -> stringResource(R.string.home_apps_only_count, apps.count)
    is HomeApps.NoneSelected -> stringResource(R.string.home_apps_none)
}

/**
 * One of the two buttons: the name over the value, both in [titleStyle] and [valueStyle] that fit the pair. A value
 * that does not fit at all is only spoken. A button that is not [enabled] is muted and leads nowhere.
 */
@Composable
private fun CompactButton(
    title: String,
    value: String,
    titleStyle: TextStyle,
    valueStyle: TextStyle?,
    onOpen: () -> Unit,
    onAccent: Boolean,
    modifier: Modifier,
    enabled: Boolean = true,
) {
    val muted = sectionMuted(onAccent)
    FrostSurface(
        colors = homePlateColors(onAccent),
        shape = FrostRadius.tile,
        onClick = onOpen,
        enabled = enabled,
        modifier = modifier.semantics { if (valueStyle == null) stateDescription = value },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .heightIn(min = FrostSpacing.touchTarget)
                .padding(horizontal = FrostSpacing.m, vertical = FrostSpacing.xs),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = titleStyle, color = if (enabled) LocalContentColor.current else muted, maxLines = 1)
            if (valueStyle != null) Text(value, style = valueStyle, color = muted, maxLines = 2)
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

/**
 * The rules of one group: a preset, the address they are updated from, and below them the ways to add an own rule and
 * to all of the routing settings.
 */
@Composable
private fun RulesWindow(
    groupId: String,
    /** Null until the settings of the group are read. */
    settings: HomeGroupSettings?,
    update: HomeListUpdate?,
    onAction: (MainAction) -> Unit,
    onAddOwnRules: () -> Unit,
    onOpenRouting: () -> Unit,
    onDismiss: () -> Unit,
) {
    // The presets of other countries concern few users here, so they wait behind one item.
    val preset = settings?.preset
    val source = settings?.rulesSource ?: HomeListSource()
    var allCountries by rememberSaveable { mutableStateOf(isOtherCountry(preset)) }
    var url by rememberSaveable(source.url) { mutableStateOf(source.url) }
    FrostChoiceModal(
        title = stringResource(R.string.home_rules),
        options = routingChoices(preset, settings != null, allCountries),
        optionLabel = { stringResource(routingPresetLabelRes(it.type)) },
        optionNote = { choice -> routingPresetNoteRes(choice.type)?.let { stringResource(it) } },
        selected = if (settings != null) HomeRuleChoice(preset) else null,
        optionEnabled = { it.enabled },
        onSelected = { choice -> choice.type?.let { onAction(MainAction.ApplyRoutingPreset(groupId, it)) } },
        onDismiss = onDismiss,
        hasTextField = true,
        keepsInput = source.isChangedBy(url),
        footer = {
            if (!allCountries) {
                FrostModalGroup(title = null) {
                    FrostModalItem(
                        stringResource(R.string.home_rules_other),
                        onClick = { allCountries = true },
                        iconRes = R.drawable.ic_expand_more_24dp,
                    )
                }
            }
            HomeListSourceFields(
                label = stringResource(R.string.home_rules_url),
                source = source,
                url = url,
                onUrlChange = { url = it },
                update = update?.takeIf { it.list == HomeList.RULES },
                onSave = { onAction(MainAction.SaveListAddress(groupId, HomeList.RULES, url)) },
                onUpdate = { onAction(MainAction.UpdateList(groupId, HomeList.RULES)) },
                onProtect = { onAction(MainAction.ProtectList(groupId, HomeList.RULES, it)) },
            )
            FrostModalGroup(title = null) {
                FrostModalItem(
                    stringResource(R.string.home_rules_add_own),
                    onClick = { onDismiss(); onAddOwnRules() },
                    iconRes = R.drawable.ic_add_24dp,
                )
                FrostModalItem(
                    stringResource(R.string.home_rules_settings),
                    onClick = { onDismiss(); onOpenRouting() },
                    iconRes = R.drawable.ic_routing_24dp,
                )
            }
        },
    )
}

/** Which apps the servers of one group work for: a mode, the address of the list, and the way to the list itself. */
@Composable
private fun AppsWindow(
    groupId: String,
    /** Null until the settings of the group are read. */
    settings: HomeGroupSettings?,
    update: HomeListUpdate?,
    onAction: (MainAction) -> Unit,
    onOpenApps: () -> Unit,
    onDismiss: () -> Unit,
) {
    val source = settings?.appsSource ?: HomeListSource()
    var url by rememberSaveable(source.url) { mutableStateOf(source.url) }
    FrostChoiceModal(
        title = stringResource(R.string.home_apps),
        options = HomeAppsMode.entries,
        optionLabel = {
            stringResource(
                when (it) {
                    HomeAppsMode.ALL -> R.string.home_apps_all
                    HomeAppsMode.BYPASS -> R.string.home_apps_bypass
                    HomeAppsMode.ONLY -> R.string.home_apps_only
                },
            )
        },
        optionNote = {
            stringResource(
                when (it) {
                    HomeAppsMode.ALL -> R.string.home_apps_all_note
                    HomeAppsMode.BYPASS -> R.string.home_apps_bypass_note
                    HomeAppsMode.ONLY -> R.string.home_apps_only_note
                },
            )
        },
        selected = settings?.apps?.mode,
        onSelected = { onAction(MainAction.ApplyAppsMode(groupId, it)) },
        onDismiss = onDismiss,
        hasTextField = true,
        keepsInput = source.isChangedBy(url),
        footer = {
            HomeListSourceFields(
                label = stringResource(R.string.home_apps_url),
                source = source,
                url = url,
                onUrlChange = { url = it },
                update = update?.takeIf { it.list == HomeList.APPS },
                onSave = { onAction(MainAction.SaveListAddress(groupId, HomeList.APPS, url)) },
                onUpdate = { onAction(MainAction.UpdateList(groupId, HomeList.APPS)) },
                onProtect = { onAction(MainAction.ProtectList(groupId, HomeList.APPS, it)) },
            )
            FrostModalGroup(title = null) {
                FrostModalItem(
                    stringResource(R.string.home_apps_choose),
                    onClick = { onDismiss(); onOpenApps() },
                    iconRes = R.drawable.ic_per_apps_24dp,
                )
            }
        },
    )
}

/**
 * The servers window: the search and the check on top, then the servers of [groupId]. The other commands, the
 * destructive ones among them, are behind "⋯". A query replaces the list with its matches. Choosing a server closes the window,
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
    /** The last update of this group failed, so the list is an older one. */
    staleSince: UpdateFailed?,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable(groupId) { mutableStateOf("") }
    val group by mainViewModel.serverGroupState(groupId).collectAsStateWithLifecycle()
    FrostModal(
        title = stringResource(R.string.home_servers),
        onDismiss = onDismiss,
        keepsInput = query.isNotEmpty(),
        hasTextField = true,
    ) {
        var commands by rememberSaveable { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FrostSpacing.xs)) {
            FrostSearchField(query, { query = it }, stringResource(R.string.home_search_servers), Modifier.weight(1f))
            IconButton(onClick = { commands = true }) {
                Icon(
                    painterResource(R.drawable.ic_more_vert_24dp),
                    contentDescription = stringResource(R.string.home_servers_menu),
                )
            }
        }
        if (commands) {
            FrostActionModal(
                title = stringResource(R.string.home_servers_menu),
                actions = serversCommands(isTesting, isRunning, isManualGroup(groupId)),
                labelRes = { it.labelRes },
                danger = { it.isDanger },
                onSelected = { action ->
                    onDismiss()
                    dialogs.onMenu(action, groupId)
                },
                onDismiss = { commands = false },
            )
        }
        if (query.isBlank()) {
            if (staleSince != null) {
                Text(
                    updateFailedDate(staleSince)?.let { stringResource(R.string.home_servers_stale_on, formatHomeDate(it)) }
                        ?: stringResource(R.string.home_servers_stale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (group.rows.isEmpty()) {
                Text(
                    stringResource(R.string.home_servers_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val check = if (isTesting) MainMoreMenuAction.StopTesting else MainMoreMenuAction.TestAllRealPing
                FrostTextButton(
                    label = stringResource(if (isTesting) R.string.home_check_stop else R.string.home_check_all),
                    onClick = { dialogs.onMenu(check, groupId) },
                )
                ServerList(groupId, group.rows, selectedGuid, dialogs, onAction, onDismiss)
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
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).frostListPlate(),
    ) {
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
