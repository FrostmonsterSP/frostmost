package pro.depworks.frostmost.ui.server

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.AppConfig.BUILTIN_OUTBOUND_TAGS
import pro.depworks.frostmost.AppConfig.TAG_PROXY
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.BalancerStrategyType
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.extension.toast
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.SubscriptionStore
import pro.depworks.frostmost.handler.subscriptionDisplayName
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FormDropdownField
import pro.depworks.frostmost.ui.compose.FormTextField
import pro.depworks.frostmost.ui.compose.FrostDeleteConfirmModal
import pro.depworks.frostmost.ui.compose.FrostFormSection
import pro.depworks.frostmost.ui.compose.FrostSaveBar
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem

class ServerGroupActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::ServerGroupSection)

    companion object {
        /** Id of the group a new policy group takes its servers from until the user chooses another one. */
        const val EXTRA_MEMBERS_OF = "membersOf"
    }
}

internal class ServerGroupSection(environment: SectionEnvironment) : SectionController(environment) {
    private val editGuid by lazy { intent.getStringExtra("guid").orEmpty() }
    private val isRunning get() = runningProfile(editGuid)
    private val subscriptionId by lazy { intent.getStringExtra("subscriptionId") }
    private val subscriptions = linkedMapOf<String, String>()
    private lateinit var fallbackSuggestions: List<String>

    private lateinit var initialRemarks: String
    private lateinit var initialFilter: String
    private var initialType: Int = 0
    private var initialSubId = ""
    private var initialTestOutbounds: Boolean = false
    private lateinit var initialFallbackTag: String

    override fun loadEditor() {
        val config = MmkvManager.decodeServerConfig(editGuid)
        populateSubscriptionSpinner()
        fallbackSuggestions = (
                BUILTIN_OUTBOUND_TAGS + SettingsManager.getProfileRemarks(
                    excludeConfigTypes = setOf(EConfigType.CUSTOM, EConfigType.POLICYGROUP)
                )
                ).filter { it != TAG_PROXY }

        initialRemarks = config?.remarks ?: ""
        initialFilter = config?.policyGroupFilter ?: ""
        initialType = config?.policyGroupType?.toIntOrNull() ?: 0
        initialTestOutbounds = config == null || config.policyGroupTestOutbounds != false ||
                !BalancerStrategyType.from(config.policyGroupType).supportsObservatory
        initialFallbackTag = config?.policyGroupFallbackTag.orEmpty()
        initialSubId = if (config != null) config.policyGroupSubscriptionId.orEmpty()
        else intent.getStringExtra(ServerGroupActivity.EXTRA_MEMBERS_OF).orEmpty()
    }

    @Composable
    override fun ScreenContent() {
        ServerGroupScreen(
            editGuid = editGuid,
            isRunning = isRunning,
            subscriptions = subscriptions,
            initialRemarks = initialRemarks,
            initialFilter = initialFilter,
            initialType = initialType,
            initialSubId = initialSubId,
            initialTestOutbounds = initialTestOutbounds,
            initialFallbackTag = initialFallbackTag,
            fallbackSuggestions = fallbackSuggestions,
            onBackClick = { finish() },
            onSave = { remarks, filter, typeIdx, subId, testOutbounds, fallbackTag ->
                saveServer(remarks, filter, typeIdx, subId, testOutbounds, fallbackTag)
            },
            onDelete = { deleteServer() }
        )
    }

    private fun saveServer(
        remarks: String,
        filter: String,
        typeIdx: Int,
        subId: String,
        testOutbounds: Boolean,
        fallbackTag: String,
    ): Boolean {
        if (remarks.isBlank()) {
            return false
        }

        val config =
            MmkvManager.decodeServerConfig(editGuid)
                ?: ProfileItem.create(EConfigType.POLICYGROUP)

        config.remarks = remarks.trim()
        config.policyGroupFilter = filter.trim()
        config.policyGroupType = typeIdx.toString()
        config.policyGroupSubscriptionId =
            subId
        config.policyGroupTestOutbounds = testOutbounds
        config.policyGroupFallbackTag = fallbackTag.trim().takeIf { it.isNotEmpty() }

        if (
            config.subscriptionId.isEmpty() &&
            !subscriptionId.isNullOrEmpty()
        ) {
            config.subscriptionId = subscriptionId.orEmpty()
        }

        val typeDisplay =
            stringArrayPolicyGroupType()
                .getOrNull(typeIdx)
                .orEmpty()

        config.description = buildString {
            append(typeDisplay)
            append(" - ")
            append(subscriptions[subId].orEmpty())
            append(" - ")
            append(config.policyGroupFilter)
        }

        val savedGuid = MmkvManager.encodeServerConfig(
            editGuid,
            config
        )

        toastSuccess(R.string.toast_success)

        ProfileEditorResult.run {
            finishSaved(
                guid = savedGuid,
                restartService = isRunning
            )
        }

        return true
    }

    private fun deleteServer(): Boolean {
        if (editGuid.isEmpty()) {
            return false
        }

        if (editGuid == MmkvManager.getSelectServer()) {
            toast(R.string.toast_action_not_allowed)
            return false
        }

        MmkvManager.removeServer(editGuid)

        ProfileEditorResult.run {
            finishDeleted(editGuid)
        }

        return true
    }

    private fun populateSubscriptionSpinner() {
        val subs = SubscriptionStore.decodeSubscriptions()
        subscriptions[""] = getString(R.string.filter_config_all)
        subs.forEach { sub ->
            subscriptions[sub.guid] = subscriptionDisplayName(
                sub.guid,
                sub.subscription.remarks,
                getString(R.string.subscription_default_name),
            ).ifBlank { getString(R.string.title_sub_setting) }
        }
    }

    private fun stringArrayPolicyGroupType(): Array<String> =
        resources.getStringArray(R.array.policy_group_type)
}

@Composable
fun ServerGroupScreen(
    editGuid: String,
    isRunning: Boolean,
    subscriptions: Map<String, String>,
    initialRemarks: String,
    initialFilter: String,
    initialType: Int,
    initialSubId: String,
    initialTestOutbounds: Boolean,
    initialFallbackTag: String,
    fallbackSuggestions: List<String>,
    onBackClick: () -> Unit,
    onSave: (String, String, Int, String, Boolean, String) -> Boolean,
    onDelete: () -> Unit
) {
    val typeEntries = stringArrayResource(R.array.policy_group_type).toList()

    var remarks by rememberSaveable { mutableStateOf(initialRemarks) }
    var isRemarksError by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    var typeValue by rememberSaveable { mutableStateOf(typeEntries.getOrNull(initialType).orEmpty()) }
    var subValue by rememberSaveable { mutableStateOf(initialSubId) }
    var testOutbounds by rememberSaveable { mutableStateOf(initialTestOutbounds) }
    var fallbackTag by rememberSaveable { mutableStateOf(initialFallbackTag) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val showDelete = editGuid.isNotEmpty() && !isRunning
    val selectedType = typeEntries.indexOf(typeValue).coerceAtLeast(0).toString()
    val supportsObservatory = BalancerStrategyType.from(selectedType).supportsObservatory

    val onSaveClick = {
        val remarksErr = remarks.isBlank()
        isRemarksError = remarksErr

        if (!remarksErr) {
            val typeIdx = typeEntries.indexOf(typeValue).coerceAtLeast(0)
            onSave(remarks, filter, typeIdx, subValue, testOutbounds, fallbackTag)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.server_title_policy_group),
                onBackClick = onBackClick,
                actions = {
                    if (showDelete) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(painterResource(R.drawable.ic_delete_24dp), contentDescription = stringResource(R.string.acc_delete))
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
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = FrostSpacing.screenH)
                    .padding(top = FrostSpacing.l, bottom = FrostSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap)
            ) {
                FrostFormSection(title = stringResource(R.string.server_section_main)) {
                    FormTextField(
                        label = stringResource(R.string.server_lab_remarks),
                        value = remarks,
                        onValueChange = { remarks = it },
                        isError = isRemarksError,
                        supportingText = if (isRemarksError) {
                            stringResource(R.string.server_field_required)
                        } else {
                            null
                        }
                    )
                    FormDropdownField(
                        label = stringResource(R.string.title_policy_group_type),
                        value = typeValue,
                        options = typeEntries,
                        onValueChange = { typeValue = it }
                    )
                    FormDropdownField(
                        label = stringResource(R.string.title_policy_group_subscription_id),
                        value = subValue,
                        options = subscriptions.keys.toList(),
                        optionLabel = { subscriptions[it].orEmpty() },
                        onValueChange = { subValue = it }
                    )
                    FormTextField(stringResource(R.string.title_policy_group_subscription_filter), filter, { filter = it })
                }
                if (supportsObservatory) {
                    FrostFormSection(title = stringResource(R.string.title_policy_group_test_outbounds)) {
                        SettingsSwitchItem(
                            inForm = true,
                            title = stringResource(R.string.title_policy_group_test_outbounds),
                            checked = testOutbounds,
                            onCheckedChange = { testOutbounds = it }
                        )
                        if (testOutbounds) {
                            FormDropdownField(
                                label = stringResource(R.string.title_policy_group_fallback),
                                value = fallbackTag,
                                options = fallbackSuggestions,
                                onValueChange = { fallbackTag = it },
                                editable = true
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        FrostDeleteConfirmModal(
            message = stringResource(R.string.confirm_delete_policy_group),
            itemName = initialRemarks,
            onConfirm = onDelete,
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
