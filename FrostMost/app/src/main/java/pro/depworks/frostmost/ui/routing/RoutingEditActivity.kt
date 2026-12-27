package pro.depworks.frostmost.ui.routing

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.AppConfig.BUILTIN_OUTBOUND_TAGS
import pro.depworks.frostmost.AppConfig.TAG_PROXY
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.extension.nullIfBlank
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.GroupSettings
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.apppicker.AppPickerActivity
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FormDropdownField
import pro.depworks.frostmost.ui.compose.FormTextField
import pro.depworks.frostmost.ui.compose.FrostDeleteConfirmModal
import pro.depworks.frostmost.ui.compose.FrostFormSection
import pro.depworks.frostmost.ui.compose.FrostSaveBar
import pro.depworks.frostmost.ui.compose.FrostSecondaryButton
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private val ROUTING_NETWORK_OPTIONS = listOf("tcp", "udp", "tcp,udp")

class RoutingEditActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::RoutingEditSection)
}

internal class RoutingEditSection(environment: SectionEnvironment) : SectionController(environment) {
    private val editor: RoutingEditViewModel by sectionViewModel()

    @Composable
    override fun ScreenContent() {
        val state by editor.state.collectAsStateWithLifecycle()
        when (val current = state) {
            RoutingEditState.Loading -> LaunchedEffect(editor) {
                editor.load(groupId, intent.getStringExtra("ruleId"))
            }
            RoutingEditState.Missing -> LaunchedEffect(editor) {
                toastError(R.string.routing_rule_missing)
                finish()
            }
            RoutingEditState.Saved, RoutingEditState.Deleted -> LaunchedEffect(editor) {
                if (current == RoutingEditState.Saved) toastSuccess(R.string.toast_success)
                finish()
            }
            is RoutingEditState.Ready -> RoutingEditScreen(
                initial = current.rule,
                outboundSuggestions = current.suggestions,
                canUseProcess = current.canUseProcess,
                onBackClick = { finish() },
                onSave = editor::save,
                onDelete = editor::delete
            )
        }
    }
}

internal sealed interface RoutingEditState {
    data object Loading : RoutingEditState
    data object Missing : RoutingEditState
    data object Saved : RoutingEditState
    data object Deleted : RoutingEditState
    data class Ready(
        val rule: RulesetItem?,
        val suggestions: List<String>,
        val canUseProcess: Boolean
    ) : RoutingEditState
}

// The editor outlives recreation independently of the routing list.
internal class RoutingEditViewModel : ViewModel() {
    private val _state = MutableStateFlow<RoutingEditState>(RoutingEditState.Loading)
    val state = _state.asStateFlow()
    private var groupId = AppConfig.DEFAULT_SUBSCRIPTION_ID
    private var started = false
    private var submitting = false

    /** Opens the rule [id] of [groupId], or a new one. */
    fun load(groupId: String, id: String?) {
        if (started) return
        started = true
        this.groupId = groupId
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                val rule = id?.let { SettingsManager.getRoutingRuleset(groupId, it) }
                if (id != null && rule == null) return@withContext RoutingEditState.Missing
                RoutingEditState.Ready(
                    rule,
                    (BUILTIN_OUTBOUND_TAGS.toList() + SettingsManager.getProfileRemarks()).distinct(),
                    SettingsManager.canUseProcessRouting()
                )
            }
        }
    }

    fun save(item: RulesetItem) {
        val ready = state.value as? RoutingEditState.Ready ?: return
        if (item.remarks.isNullOrBlank()) return
        submit(RoutingEditState.Saved) { SettingsManager.saveRoutingRuleset(groupId, ready.rule?.id, item) }
    }

    fun delete() {
        val id = (state.value as? RoutingEditState.Ready)?.rule?.id ?: return
        submit(RoutingEditState.Deleted) { SettingsManager.removeRoutingRuleset(groupId, id) }
    }

    private fun submit(success: RoutingEditState, write: () -> Boolean) {
        if (submitting) return
        submitting = true
        viewModelScope.launch {
            val written = withContext(Dispatchers.IO) { write().also { if (it) GroupSettings.restartIfActive(groupId) } }
            _state.value = if (written) success else RoutingEditState.Missing
        }
    }
}

@Composable
fun RoutingEditScreen(
    initial: RulesetItem?,
    outboundSuggestions: List<String>,
    canUseProcess: Boolean,
    onBackClick: () -> Unit,
    onSave: (RulesetItem) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val processSelectTitle = stringResource(R.string.routing_settings_process_select)
    val scrollState = rememberScrollState()

    var remarks by rememberSaveable { mutableStateOf(initial?.remarks ?: "") }
    var isRemarksError by rememberSaveable { mutableStateOf(false) }
    var locked by rememberSaveable { mutableStateOf(initial?.locked == true) }
    var domain by rememberSaveable { mutableStateOf(initial?.domain?.joinToString(",") ?: "") }
    var ip by rememberSaveable { mutableStateOf(initial?.ip?.joinToString(",") ?: "") }
    var processText by rememberSaveable { mutableStateOf(initial?.process?.joinToString(",") ?: "") }
    var protocol by rememberSaveable { mutableStateOf(initial?.protocol?.joinToString(",") ?: "") }
    var network by rememberSaveable { mutableStateOf(initial?.network ?: "") }
    var port by rememberSaveable { mutableStateOf(initial?.port ?: "") }
    var outboundTag by rememberSaveable {
        mutableStateOf(initial?.outboundTag ?: BUILTIN_OUTBOUND_TAGS.first())
    }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    val selectedNetwork = network.ifBlank { "tcp,udp" }

    val navigator = pro.depworks.frostmost.ui.main.LocalNavigator.current
    LaunchedEffect(navigator?.pickerResult) {
        navigator?.pickerResult?.let {
            processText = AppPickerActivity.getSelectedPackages(it).joinToString(",")
            navigator.pickerResult = null
        }
    }
    val processPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val selectedPackages = AppPickerActivity.getSelectedPackages(result.data)
            processText = selectedPackages.joinToString(",")
        }
    }

    fun buildRuleset(): RulesetItem {
        val rulesetItem = initial?.copy() ?: RulesetItem()
        rulesetItem.apply {
            this.remarks = remarks
            this.locked = locked
            this.domain = domain.nullIfBlank()
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
            this.ip = ip.nullIfBlank()
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
            this.process = processText.nullIfBlank()
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
            this.protocol = protocol.nullIfBlank()
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
            this.port = port.nullIfBlank()
            this.network = network.nullIfBlank()
            this.outboundTag = outboundTag.trim().ifEmpty { TAG_PROXY }
        }
        return rulesetItem
    }

    val onSaveClick = {
        isRemarksError = remarks.isBlank()
        if (!isRemarksError) {
            onSave(buildRuleset())
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.routing_rule_title),
                onBackClick = onBackClick,
                actions = {
                    if (initial != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                painterResource(R.drawable.ic_delete_24dp),
                                contentDescription = stringResource(R.string.acc_delete)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = { FrostSaveBar(onSave = onSaveClick) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .verticalScrollbar(scrollState)
                .padding(horizontal = FrostSpacing.screenH)
                .padding(top = FrostSpacing.l, bottom = FrostSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap),
        ) {
            FrostFormSection(title = stringResource(R.string.server_section_main)) {
                FormTextField(
                    label = stringResource(R.string.sub_setting_remarks),
                    value = remarks,
                    onValueChange = {
                        remarks = it
                        isRemarksError = false
                    },
                    isError = isRemarksError,
                    supportingText = if (isRemarksError) stringResource(R.string.server_field_required) else null
                )
                FormDropdownField(
                    label = stringResource(R.string.routing_settings_outbound_tag),
                    placeholder = stringResource(
                        R.string.routing_settings_outbound_tag_hint,
                        stringResource(R.string.server_lab_remarks)
                    ),
                    value = outboundTag,
                    options = outboundSuggestions,
                    onValueChange = { outboundTag = it },
                    editable = true
                )
                SettingsSwitchItem(
                    title = stringResource(R.string.routing_settings_locked),
                    checked = locked,
                    onCheckedChange = { locked = it },
                    inForm = true,
                )
            }
            FrostFormSection(title = stringResource(R.string.routing_section_conditions)) {
                Text(
                    text = stringResource(R.string.routing_settings_tips),
                    modifier = Modifier.padding(horizontal = FrostSpacing.xs, vertical = FrostSpacing.xs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FormTextField(
                    label = stringResource(R.string.routing_settings_domain),
                    placeholder = stringResource(R.string.routing_settings_comma_tip),
                    value = domain,
                    onValueChange = { domain = it }
                )
                FormTextField(
                    label = stringResource(R.string.routing_settings_ip),
                    placeholder = stringResource(R.string.routing_settings_comma_tip),
                    value = ip,
                    onValueChange = { ip = it }
                )
                FormTextField(
                    label = stringResource(R.string.routing_settings_process),
                    placeholder = stringResource(R.string.routing_settings_comma_tip),
                    value = processText,
                    onValueChange = { processText = it },
                    enabled = canUseProcess
                )
                if (canUseProcess) {
                    FrostSecondaryButton(
                        label = processSelectTitle,
                        icon = painterResource(R.drawable.ic_per_apps_24dp),
                        // The label already names the action; the glyph beside it is decorative.
                        onClick = {
                            val current = processText
                                .split(",")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .distinct()
                            val launchPicker: (android.content.Intent) -> Unit = {
                                if (navigator == null) processPickerLauncher.launch(it) else navigator.open(it)
                            }
                            launchPicker(
                                AppPickerActivity.createIntent(
                                    context = context,
                                    selectedPackages = current,
                                    title = processSelectTitle
                                )
                            )
                        },
                    )
                }
                FormTextField(
                    label = stringResource(R.string.routing_settings_port),
                    value = port,
                    onValueChange = { port = it }
                )
                FormTextField(
                    label = stringResource(R.string.routing_settings_protocol),
                    placeholder = stringResource(R.string.routing_settings_protocol_tip),
                    value = protocol,
                    onValueChange = { protocol = it }
                )
                FormDropdownField(
                    label = stringResource(R.string.routing_settings_network),
                    value = selectedNetwork,
                    options = ROUTING_NETWORK_OPTIONS,
                    onValueChange = { network = it }
                )
            }
        }

        if (showDeleteConfirm) {
            FrostDeleteConfirmModal(
                message = stringResource(R.string.confirm_delete_routing_rule),
                itemName = initial?.remarks.orEmpty(),
                onConfirm = onDelete,
                onDismiss = { showDeleteConfirm = false }
            )
        }
    }
}
