package pro.depworks.frostmost.ui.perappproxy

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.AppInfo
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FormTextField
import pro.depworks.frostmost.ui.compose.FrostActionModal
import pro.depworks.frostmost.ui.compose.FrostCardGroup
import pro.depworks.frostmost.ui.compose.FrostConfirmModal
import pro.depworks.frostmost.ui.compose.FrostEmptyNote
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.FrostSwitch
import pro.depworks.frostmost.ui.compose.NavigationBarsBottomPadding
import pro.depworks.frostmost.ui.compose.SettingsCard
import pro.depworks.frostmost.ui.compose.SettingsDivider
import pro.depworks.frostmost.ui.compose.frostActionColors
import pro.depworks.frostmost.ui.compose.frostCardColors
import pro.depworks.frostmost.ui.compose.frostInnerColors
import pro.depworks.frostmost.ui.compose.muted
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.util.AppIconFetcher
import pro.depworks.frostmost.util.Utils

private enum class PerAppMenuAction(@StringRes val labelRes: Int) {
    SelectAll(R.string.menu_item_select_all),
    InvertSelection(R.string.menu_item_invert_selection),
    ImportSelection(R.string.menu_item_import_proxy_app),
    ExportSelection(R.string.menu_item_export_proxy_app)
}

private enum class PerAppImportAction(@StringRes val labelRes: Int) {
    Add(R.string.per_app_import_add),
    Replace(R.string.per_app_import_replace)
}

class PerAppProxyActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::PerAppProxySection)
}

internal class PerAppProxySection(environment: SectionEnvironment) : SectionController(environment) {
    private val viewModel: PerAppProxyViewModel by sectionViewModel()

    override fun initialize() {
        viewModel.loadApps(this)
    }

    @Composable
    override fun ScreenContent() {
        val apps by viewModel.displayedApps.collectAsStateWithLifecycle()
        val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
        val blacklist by viewModel.blacklist.collectAsStateWithLifecycle()
        val perAppProxyEnabled by viewModel.perAppProxyEnabled.collectAsStateWithLifecycle()
        val bypassApps by viewModel.bypassApps.collectAsStateWithLifecycle()
        val subscriptionUrl by viewModel.subscriptionUrl.collectAsStateWithLifecycle()
        val subscriptionError by viewModel.subscriptionError.collectAsStateWithLifecycle()
        val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
        val context = LocalContext.current

        PerAppProxyScreen(
            apps = apps,
            isLoading = isLoading,
            blacklist = blacklist,
            perAppProxyEnabled = perAppProxyEnabled,
            bypassApps = bypassApps,
            subscriptionUrl = subscriptionUrl,
            subscriptionError = subscriptionError,
            onSubscriptionUrlChange = viewModel::setSubscriptionUrl,
            onUpdateSubscription = viewModel::updateSplitSubscription,
            onBackClick = { finish() },
            onPerAppProxyChanged = { viewModel.setPerAppProxyEnabled(it) },
            onBypassAppsChanged = { viewModel.setBypassAppsEnabled(it) },
            onToggleApp = { viewModel.toggle(it) },
            onSearch = { viewModel.filterApps(it) },
            onSelectAll = { viewModel.selectAll() },
            onInvertSelection = { viewModel.invertSelection() },
            onImportProxyApp = {
                viewModel.importSelection(Utils.getClipboard(context.applicationContext))
            },
            onExportProxyApp = {
                val export = viewModel.exportSelection()
                if (export.isEmpty()) {
                    context.toastError(R.string.toast_none_data)
                } else {
                    Utils.setClipboard(context.applicationContext, export)
                    context.toastSuccess(R.string.toast_success)
                }
            }
        )

        pendingImport?.let { packages ->
            FrostActionModal(
                title = stringResource(R.string.menu_item_import_proxy_app),
                actions = PerAppImportAction.entries,
                labelRes = { it.labelRes },
                // Closing comes before the action, so the action gets the list before it is dropped.
                onSelected = { viewModel.applyImport(packages, replace = it == PerAppImportAction.Replace) },
                onDismiss = viewModel::dismissImport,
                note = stringResource(R.string.per_app_import_note, packages.size),
            )
        }
    }
}

@Composable
fun PerAppProxyScreen(
    apps: List<AppInfo>,
    isLoading: Boolean,
    blacklist: Set<String>,
    perAppProxyEnabled: Boolean,
    bypassApps: Boolean,
    subscriptionUrl: String,
    subscriptionError: Boolean,
    onSubscriptionUrlChange: (String) -> Unit,
    onUpdateSubscription: () -> Unit,
    onBackClick: () -> Unit,
    onPerAppProxyChanged: (Boolean) -> Unit,
    onBypassAppsChanged: (Boolean) -> Unit,
    onToggleApp: (String) -> Unit,
    onSearch: (String) -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onImportProxyApp: () -> Unit,
    onExportProxyApp: () -> Unit
) {
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showInfoDialog by rememberSaveable { mutableStateOf(false) }
    val onInfoClick = { showInfoDialog = true }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        onSearch(searchQuery)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.per_app_proxy_settings),
                onBackClick = onBackClick,
                isLoading = isLoading,
                isSearchActive = showSearch,
                searchQuery = searchQuery,
                onSearchQueryChange = { query ->
                    searchQuery = query
                    onSearch(query)
                },
                onSearchClose = {
                    searchQuery = ""
                    onSearch("")
                    showSearch = false
                },
                searchPlaceholder = stringResource(R.string.menu_item_search),
                actions = {
                    if (!showSearch) {
                        IconButton(onClick = { showSearch = true }) {
                            Icon(
                                painterResource(R.drawable.ic_search_24dp),
                                contentDescription = stringResource(R.string.acc_search)
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                painterResource(R.drawable.ic_more_vert_24dp),
                                contentDescription = stringResource(R.string.acc_more)
                            )
                        }
                        if (showMenu) {
                            FrostActionModal(
                                title = stringResource(R.string.per_app_proxy_settings),
                                actions = PerAppMenuAction.entries,
                                labelRes = { it.labelRes },
                                onDismiss = { showMenu = false },
                                onSelected = { action ->
                                    when (action) {
                                        PerAppMenuAction.SelectAll -> onSelectAll()
                                        PerAppMenuAction.InvertSelection -> onInvertSelection()
                                        PerAppMenuAction.ImportSelection -> onImportProxyApp()
                                        PerAppMenuAction.ExportSelection -> onExportProxyApp()
                                    }
                                },
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        // The mode card scrolls with the list rather than sitting in a frozen strip above it: on a
        // 360 dp phone the two controls plus the info button did not fit one row, which is what made
        // the old header crowd and truncate.
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScrollbar(listState),
            contentPadding = NavigationBarsBottomPadding(),
        ) {
            // While searching, the list is the answer: the settings above it would push it off the screen.
            if (!showSearch) {
                item(key = "mode") {
                    Column(Modifier.padding(horizontal = FrostSpacing.screenH, vertical = FrostSpacing.l)) {
                        SettingsCard {
                            PerAppSwitchRow(
                                title = stringResource(R.string.per_app_proxy_settings_enable),
                                checked = perAppProxyEnabled,
                                onCheckedChange = onPerAppProxyChanged,
                            )
                            SettingsDivider()
                            PerAppSwitchRow(
                                title = stringResource(R.string.switch_bypass_apps_mode),
                                checked = bypassApps,
                                onCheckedChange = onBypassAppsChanged,
                            )
                            SettingsDivider()
                            PerAppInfoRow(onClick = onInfoClick)
                        }
                    }
                }
                item(key = "subscription") {
                    FrostCardGroup(Modifier.padding(horizontal = FrostSpacing.screenH)) {
                        Column(Modifier.padding(FrostSpacing.l)) {
                            FormTextField(
                                label = stringResource(R.string.split_subscription_url),
                                value = subscriptionUrl,
                                onValueChange = onSubscriptionUrlChange,
                                keyboardType = KeyboardType.Uri,
                                isError = subscriptionError,
                                supportingText = if (subscriptionError) {
                                    stringResource(R.string.split_subscription_error)
                                } else {
                                    null
                                },
                            )
                            FrostTextButton(
                                label = stringResource(R.string.split_subscription_update),
                                onClick = onUpdateSubscription,
                            )
                        }
                    }
                }
            }
            if (apps.isEmpty() && !isLoading) {
                item(key = "empty") { FrostEmptyNote() }
            }
            itemsIndexed(items = apps, key = { _, app -> app.packageName }) { index, app ->
                val colors = frostInnerColors()
                FrostSurface(
                    colors = colors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = FrostSpacing.screenH,
                            end = FrostSpacing.screenH,
                            top = if (index == 0) FrostSpacing.l else 0.dp,
                            bottom = FrostSpacing.xs,
                        ),
                    shape = FrostRadius.tile,
                ) {
                    PerAppRow(
                        app = app,
                        checked = blacklist.contains(app.packageName),
                        onToggle = { onToggleApp(app.packageName) },
                    )
                }
            }
            item(key = "listBottomGap") {
                Spacer(Modifier.size(FrostSpacing.xl))
            }
        }
    }

    if (showInfoDialog) {
        FrostConfirmModal(
            message = stringResource(R.string.summary_pref_per_app_proxy),
            dismissLabel = null,
            onConfirm = {},
            onDismiss = { showInfoDialog = false },
        )
    }
}

/**
 * One mode switch.
 *
 * The row is the single activation: it carries the label and the switch state, and the switch is
 * drawn with `onCheckedChange = null` so it cannot become a second focus target. The old screen put
 * a `Switch` next to a `Text` with no shared node, so TalkBack reached the label and the control as
 * two unrelated stops.
 */
@Composable
private fun PerAppSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = frostCardColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FrostSpacing.rowHeight)
            .clickable(
                role = Role.Switch,
                onClickLabel = title,
                onClick = { onCheckedChange(!checked) },
            )
            .semantics(mergeDescendants = true) {
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .padding(horizontal = FrostSpacing.cardPadding, vertical = FrostSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.content,
            modifier = Modifier.weight(1f),
        )
        FrostSwitch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

/** The explanation row: the same weight as a toggle row, but it only opens the description. */
@Composable
private fun PerAppInfoRow(onClick: () -> Unit) {
    val colors = frostCardColors()
    val label = stringResource(R.string.acc_per_app_proxy_information)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FrostSpacing.rowHeight)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = FrostSpacing.cardPadding, vertical = FrostSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FrostSpacing.m),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.content,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_about_24dp),
            contentDescription = null,
            tint = colors.muted(),
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * One application: icon, name, package name, selection mark.
 *
 * The row is one activation with `Role.Checkbox` and the merged descendants carry its checked
 * state, so TalkBack reads "app name, checked" as one item instead of walking three
 * stops. The icon and the mark are decorative inside it.
 */
@Composable
private fun PerAppRow(
    app: AppInfo,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val colors = frostInnerColors()
    val model = remember(app.packageName) {
        ImageRequest.Builder(context)
            .data("appicon:${app.packageName}")
            .fetcherFactory(AppIconFetcher.Factory(context))
            .build()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FrostSpacing.rowHeight)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .padding(horizontal = FrostSpacing.m, vertical = FrostSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            modifier = Modifier.size(36.dp),
            error = painterResource(R.drawable.ic_image_24dp),
            fallback = painterResource(R.drawable.ic_image_24dp),
        )
        Spacer(Modifier.width(FrostSpacing.m))
        Column(Modifier.weight(1f)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // A package ID is for the eye; read aloud it only buries the app's name.
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Spacer(Modifier.width(FrostSpacing.m))
        AppSelectionMark(checked = checked, icon = painterResource(R.drawable.ic_fab_check))
    }
}

/**
 * The selection state of a row, drawn as a filled badge with a check when on and an outlined empty
 * circle when off.
 *
 * Shape, fill and glyph all change with the state, so the selection survives a colour-blind viewer
 * and a screenshot in either theme; colour alone is never the only channel.
 */
@Composable
private fun AppSelectionMark(checked: Boolean, icon: Painter) {
    if (checked) {
        val colors = frostActionColors(true)
        FrostSurface(colors = colors, shape = FrostRadius.pill) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    tint = colors.content,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .size(24.dp)
                .border(1.5.dp, MaterialTheme.colorScheme.outline, FrostRadius.pill),
            contentAlignment = Alignment.Center,
        ) {}
    }
}
