package pro.depworks.frostmost.ui.routing

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import pro.depworks.frostmost.ui.base.EXTRA_GROUP_ID
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.enums.RoutingType
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.GroupSettings
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FrostActionModal
import pro.depworks.frostmost.ui.compose.FrostEmptyNote
import pro.depworks.frostmost.ui.compose.FrostListGroup
import pro.depworks.frostmost.ui.compose.FrostSectionTitle
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSwitch
import pro.depworks.frostmost.ui.compose.LocalDarkTheme
import pro.depworks.frostmost.ui.compose.ReorderableListItem
import pro.depworks.frostmost.ui.compose.frostListBottomPadding
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.SettingsListItem
import pro.depworks.frostmost.ui.compose.SettingsMenuItem
import pro.depworks.frostmost.ui.compose.colorConfigTypeDark
import pro.depworks.frostmost.ui.compose.colorConfigTypeLight
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.ui.userasset.UserAssetActivity
import pro.depworks.frostmost.util.JsonUtil
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private enum class RoutingMenuAction(@StringRes val labelRes: Int) {
    ImportPredefined(R.string.routing_settings_import_predefined_rulesets),
    ImportClipboard(R.string.routing_settings_import_rulesets_from_clipboard),
    ImportQRCode(R.string.routing_settings_import_rulesets_from_qrcode),
    ExportClipboard(R.string.routing_settings_export_rulesets_to_clipboard)
}

private enum class RoutingPreset(val type: RoutingType, @StringRes val labelRes: Int) {
    ChinaWhitelist(RoutingType.WHITE, R.string.routing_preset_china_whitelist),
    ChinaBlacklist(RoutingType.BLACK, R.string.routing_preset_china_blacklist),
    Global(RoutingType.GLOBAL, R.string.routing_preset_global),
    IranWhitelist(RoutingType.WHITE_IRAN, R.string.routing_preset_iran_whitelist),
    RussiaWhitelist(RoutingType.WHITE_RUSSIA, R.string.routing_preset_russia_whitelist)
}

class RoutingSettingActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::RoutingSettingSection)
}

internal class RoutingSettingSection(environment: SectionEnvironment) : SectionController(environment) {
    private val viewModel: RoutingSettingsViewModel by sectionViewModel()
    private val domainStrategyState = MutableStateFlow("")

    override fun initialize() {
        domainStrategyState.value = getDomainStrategy()
        viewModel.open(groupId)
    }

    @Composable
    override fun ScreenContent() {
        RoutingSettingScreen(
            viewModel = viewModel,
            domainStrategyState = domainStrategyState,
            onBackClick = { finish() },
            onOpenAssets = { startActivity(Intent(this, UserAssetActivity::class.java)) },
            onAddRule = { startActivity(editor()) },
            onEditRule = { ruleId ->
                startActivity(editor().putExtra("ruleId", ruleId))
            },
            onDomainStrategySelected = { value ->
                MmkvManager.encodeSettings(AppConfig.PREF_ROUTING_DOMAIN_STRATEGY, value)
                domainStrategyState.value = value
            },
            onImportPredefined = { type -> importPredefined(type) },
            onImportClipboard = { importFromClipboard() },
            onImportQRcode = { importQRcode() },
            onExportClipboard = { export2Clipboard() }
        )
    }

    private fun editor() = Intent(this, RoutingEditActivity::class.java).putExtra(EXTRA_GROUP_ID, groupId)

    override fun onResume() {
        viewModel.reload()
    }

    private fun getDomainStrategy(): String {
        val strategies = resources.getStringArray(R.array.routing_domain_strategy)
        return MmkvManager.decodeSettingsString(AppConfig.PREF_ROUTING_DOMAIN_STRATEGY) ?: strategies.first()
    }

    private fun importPredefined(type: RoutingType) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                SettingsManager.resetRoutingRulesetsFromPresets(this@RoutingSettingSection, groupId, type)
                GroupSettings.restartIfActive(groupId)
                launch(Dispatchers.Main) {
                    viewModel.reload()
                    toastSuccess(R.string.toast_success)
                }
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to import predefined ruleset", e)
            }
        }
    }

    private fun importFromClipboard() {
        val clipboard = try {
            Utils.getClipboard(this)
        } catch (e: Exception) {
            toastError(R.string.toast_failure)
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val result = SettingsManager.resetRoutingRulesets(groupId, clipboard)
            GroupSettings.restartIfActive(groupId)
            withContext(Dispatchers.Main) {
                if (result) {
                    viewModel.reload()
                    toastSuccess(R.string.toast_success)
                } else {
                    toastError(R.string.toast_failure)
                }
            }
        }
    }

    private fun importQRcode() {
        launchQRCodeScanner { scanResult ->
            if (scanResult != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    val result = SettingsManager.resetRoutingRulesets(groupId, scanResult)
                    GroupSettings.restartIfActive(groupId)
                    withContext(Dispatchers.Main) {
                        if (result) {
                            viewModel.reload()
                            toastSuccess(R.string.toast_success)
                        } else {
                            toastError(R.string.toast_failure)
                        }
                    }
                }
            }
        }
    }

    private fun export2Clipboard() {
        val rulesetList = GroupSettings.rules(groupId).rules
        if (rulesetList.isEmpty()) {
            toastError(R.string.toast_failure)
        } else {
            Utils.setClipboard(this, JsonUtil.toJson(rulesetList))
            toastSuccess(R.string.toast_success)
        }
    }
}

@Composable
fun RoutingSettingScreen(
    viewModel: RoutingSettingsViewModel,
    domainStrategyState: MutableStateFlow<String>,
    onBackClick: () -> Unit,
    onOpenAssets: () -> Unit,
    onAddRule: () -> Unit,
    onEditRule: (String) -> Unit,
    onDomainStrategySelected: (String) -> Unit,
    onImportPredefined: (RoutingType) -> Unit,
    onImportClipboard: () -> Unit,
    onImportQRcode: () -> Unit,
    onExportClipboard: () -> Unit
) {
    val rulesets by viewModel.rulesetsFlow.collectAsStateWithLifecycle()
    val domainStrategy by domainStrategyState.collectAsStateWithLifecycle()
    var showMenu by remember { mutableStateOf(false) }
    var showPresetDialog by remember { mutableStateOf(false) }

    val domainStrategies = stringArrayResource(R.array.routing_domain_strategy).toList()
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val fromId = from.key as? String
        val toId = to.key as? String
        if (fromId != null && toId != null) viewModel.move(fromId, toId)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.routing_settings_title),
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = onAddRule) {
                        Icon(
                            painterResource(R.drawable.ic_add_24dp),
                            contentDescription = stringResource(R.string.acc_add_rule)
                        )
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
                                title = stringResource(R.string.routing_settings_title),
                                actions = RoutingMenuAction.entries,
                                labelRes = { it.labelRes },
                                onDismiss = { showMenu = false },
                                onSelected = { action ->
                                    when (action) {
                                        RoutingMenuAction.ImportPredefined -> showPresetDialog = true
                                        RoutingMenuAction.ImportClipboard -> onImportClipboard()
                                        RoutingMenuAction.ImportQRCode -> onImportQRcode()
                                        RoutingMenuAction.ExportClipboard -> onExportClipboard()
                                    }
                                },
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScrollbar(lazyListState),
            contentPadding = PaddingValues(
                start = FrostSpacing.screenH,
                end = FrostSpacing.screenH,
                top = FrostSpacing.s,
                bottom = frostListBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            item(key = "domain_strategy") {
                FrostListGroup {
                    SettingsListItem(
                        title = stringResource(R.string.routing_settings_domain_strategy),
                        entries = domainStrategies,
                        values = domainStrategies,
                        selectedValue = domainStrategy,
                        onSelected = { onDomainStrategySelected(it) }
                    )
                    SettingsMenuItem(
                        title = stringResource(R.string.title_user_asset_setting),
                        subtitle = stringResource(R.string.summary_user_asset_setting),
                        onClick = onOpenAssets,
                    )
                }
            }
            item(key = "rule_title") {
                FrostSectionTitle(
                    text = stringResource(R.string.routing_settings_rule_title),
                    modifier = Modifier.padding(top = FrostSpacing.m),
                )
            }

            if (rulesets.isEmpty()) {
                item(key = "empty") { FrostEmptyNote() }
            }
            items(
                items = rulesets,
                key = { ruleset -> ruleset.id }
            ) { ruleset ->
                ReorderableItem(reorderableState, key = ruleset.id) { isDragging ->
                    // One card per rule, so a row that is dragged reads as the card it was and the
                    // list itself has no background that would move with the row.
                    ReorderableListItem(
                        scope = this,
                        isDragging = isDragging
                    ) {
                        RoutingRulesetItem(
                            ruleset = ruleset,
                            onEdit = { onEditRule(ruleset.id) },
                            onEnabledChange = { checked ->
                                viewModel.update(ruleset.id, checked)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showPresetDialog) {
        FrostActionModal(
            title = stringResource(R.string.routing_settings_import_predefined_rulesets),
            actions = RoutingPreset.entries,
            labelRes = { it.labelRes },
            onSelected = { preset -> onImportPredefined(preset.type) },
            onDismiss = { showPresetDialog = false },
        )
    }
}

/**
 * One rule of the list.
 *
 * The row carries two independent actions besides the drag handle: "edit" and the enable switch.
 * Each of the three is its own focusable node with its own localized name; the two text lines are
 * one node, so TalkBack reads a rule in one sentence instead of four fragments.
 */
@Composable
private fun RoutingRulesetItem(
    ruleset: RulesetItem,
    onEdit: () -> Unit,
    onEnabledChange: (Boolean) -> Unit
) {
    val remarks = ruleset.remarks ?: ""
    val domainIpInfo = (ruleset.domain ?: ruleset.ip ?: ruleset.process ?: ruleset.port)?.toString() ?: ""
    val editLabel = stringResource(R.string.acc_edit_rule_named, remarks)
    // One fixed name: the switch already says on or off, and "Disable…, on" says it twice, backwards.
    val toggleLabel = stringResource(R.string.acc_enable_rule_named, remarks)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = FrostSpacing.l, end = FrostSpacing.s, top = FrostSpacing.s, bottom = FrostSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = remarks,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (ruleset.locked == true) {
                    Spacer(modifier = Modifier.width(FrostSpacing.xs))
                    Icon(
                        painter = painterResource(R.drawable.ic_lock_24dp),
                        contentDescription = stringResource(R.string.acc_locked),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (domainIpInfo.isNotEmpty()) {
                Text(
                    text = domainIpInfo,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!ruleset.outboundTag.isNullOrEmpty()) {
                Text(
                    text = ruleset.outboundTag,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (LocalDarkTheme.current) colorConfigTypeDark else colorConfigTypeLight
                )
            }
        }

        IconButton(onClick = onEdit, modifier = Modifier.semantics {
            contentDescription = editLabel
        }) {
            Icon(
                painter = painterResource(R.drawable.ic_edit_24dp),
                contentDescription = null
            )
        }
        FrostSwitch(
            checked = ruleset.enabled,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.semantics { contentDescription = toggleLabel },
        )
    }
}
