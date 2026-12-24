package pro.depworks.frostmost.ui.subscription

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import android.text.TextUtils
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
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.lifecycleScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.extension.toLongEx
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsChangeManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.subscriptionDisplayName
import pro.depworks.frostmost.handler.subscriptionStoredName
import pro.depworks.frostmost.handler.SubscriptionUpdater
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FormDropdownField
import pro.depworks.frostmost.ui.compose.FormTextField
import pro.depworks.frostmost.ui.compose.FrostDeleteConfirmModal
import pro.depworks.frostmost.ui.compose.FrostFormSection
import pro.depworks.frostmost.ui.compose.FrostSaveBar
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SubEditActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::SubEditSection)
}

internal class SubEditSection(environment: SectionEnvironment) : SectionController(environment) {
    private val editSubId by lazy { intent.getStringExtra("subId").orEmpty() }
    private lateinit var suggestions: List<String>
    private lateinit var subItem: SubscriptionItem

    override fun loadEditor() {
        suggestions = SettingsManager.getProfileRemarks(
            excludeConfigTypes = setOf(
                EConfigType.CUSTOM,
                EConfigType.POLICYGROUP,
                EConfigType.PROXYCHAIN,
            )
        )
        subItem = MmkvManager.decodeSubscription(editSubId) ?: SubscriptionItem()
        subItem.remarks = subscriptionDisplayName(
            editSubId,
            subItem.remarks,
            getString(R.string.subscription_default_name),
        )
    }

    @Composable
    override fun ScreenContent() {
        SubEditScreen(
            editSubId = editSubId,
            initial = subItem,
            profileSuggestions = suggestions,
            onBackClick = { finish() },
            onSave = { saveServer(it) },
            onDelete = { deleteServer() }
        )
    }

    private fun saveServer(subItem: SubscriptionItem): Boolean {
        if (TextUtils.isEmpty(subItem.remarks)) {
            return false
        }
        if (subItem.url.isNotEmpty()) {
            if (!Utils.isValidUrl(subItem.url)) {
                return false
            }
            if (!Utils.isValidSubUrl(subItem.url) && !subItem.allowInsecureUrl) {
                return false
            }
        }

        if (subItem.autoUpdate && subItem.updateInterval < AppConfig.SUBSCRIPTION_MIN_INTERVAL_MINUTES) {
            return false
        }

        subItem.remarks = subscriptionStoredName(
            editSubId,
            subItem.remarks,
            getString(R.string.subscription_default_name),
        )
        MmkvManager.encodeSubscription(editSubId, subItem)
        SubscriptionUpdater.syncOne(subId = editSubId)
        SettingsChangeManager.makeSetupGroupTab()
        toastSuccess(R.string.toast_success)
        finish()
        return true
    }

    private fun deleteServer(): Boolean {
        if (editSubId.isNotEmpty()) {
            lifecycleScope.launch(Dispatchers.IO) {
                SettingsManager.removeSubscriptionWithDefault(editSubId)
                SettingsChangeManager.makeSetupGroupTab()
                launch(Dispatchers.Main) { finish() }
            }
        }
        return true
    }
}

@Composable
fun SubEditScreen(
    editSubId: String,
    initial: SubscriptionItem,
    profileSuggestions: List<String>,
    onBackClick: () -> Unit,
    onSave: (SubscriptionItem) -> Boolean,
    onDelete: () -> Unit
) {
    //val context = LocalContext.current
    var remarks by rememberSaveable { mutableStateOf(initial.remarks.orEmpty()) }
    var isRemarksError by rememberSaveable { mutableStateOf(false) }
    var url by rememberSaveable { mutableStateOf(initial.url.orEmpty()) }
    var isUrlError by rememberSaveable { mutableStateOf(false) }
    var userAgent by rememberSaveable { mutableStateOf(initial.userAgent.orEmpty()) }
    var requestHeaders by rememberSaveable { mutableStateOf(initial.requestHeaders.orEmpty()) }
    var filter by rememberSaveable { mutableStateOf(initial.filter ?: "") }
    var enabled by rememberSaveable { mutableStateOf(initial.enabled) }
    var autoUpdate by rememberSaveable { mutableStateOf(initial.autoUpdate) }
    var updateInterval by rememberSaveable { mutableStateOf(initial.updateInterval.toString()) }
    var isUpdateIntervalError by rememberSaveable { mutableStateOf(false) }
    var allowInsecureUrl by rememberSaveable { mutableStateOf(initial.allowInsecureUrl) }
    var prevProfile by rememberSaveable { mutableStateOf(initial.prevProfile ?: "") }
    var nextProfile by rememberSaveable { mutableStateOf(initial.nextProfile ?: "") }

    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    val confirmRemove = SettingsManager.confirmsRemoval()
    val scrollState = rememberScrollState()

    fun buildSubItem(): SubscriptionItem {
        val subItem = MmkvManager.decodeSubscription(editSubId) ?: SubscriptionItem()
        subItem.remarks = remarks
        subItem.url = url
        subItem.userAgent = userAgent
        subItem.requestHeaders = requestHeaders
        subItem.filter = filter
        subItem.enabled = enabled
        subItem.autoUpdate = autoUpdate
        subItem.updateInterval = updateInterval.toLongEx()
        subItem.prevProfile = prevProfile
        subItem.nextProfile = nextProfile
        subItem.allowInsecureUrl = allowInsecureUrl
        return subItem
    }

    val onSaveClick = {
        isRemarksError = remarks.isBlank()
        isUrlError = url.isNotEmpty() && (
            !Utils.isValidUrl(url) || (!Utils.isValidSubUrl(url) && !allowInsecureUrl)
        )
        isUpdateIntervalError = autoUpdate &&
            updateInterval.toLongEx() < AppConfig.SUBSCRIPTION_MIN_INTERVAL_MINUTES

        if (!isRemarksError && !isUrlError && !isUpdateIntervalError) {
            onSave(buildSubItem())
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.title_sub_setting),
                onBackClick = onBackClick,
                actions = {
                    if (editSubId.isNotEmpty()) {
                        IconButton(onClick = {
                            if (confirmRemove) showDeleteConfirm = true else onDelete()
                        }) {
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
                FormTextField(
                    label = stringResource(R.string.sub_setting_url),
                    value = url,
                    onValueChange = {
                        url = it
                        isUrlError = false
                    },
                    keyboardType = KeyboardType.Uri,
                    isError = isUrlError,
                    supportingText = if (isUrlError) stringResource(R.string.toast_invalid_url) else null
                )
                SettingsSwitchItem(
                    title = stringResource(R.string.sub_allow_insecure_url),
                    checked = allowInsecureUrl,
                    onCheckedChange = {
                        allowInsecureUrl = it
                        isUrlError = false
                    },
                    horizontalInset = FrostSpacing.xs,
                )
            }
            FrostFormSection(title = stringResource(R.string.sub_section_update)) {
                SettingsSwitchItem(
                    title = stringResource(R.string.sub_setting_enable),
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    horizontalInset = FrostSpacing.xs,
                )
                SettingsSwitchItem(
                    title = stringResource(R.string.sub_auto_update),
                    checked = autoUpdate,
                    onCheckedChange = {
                        autoUpdate = it
                        isUpdateIntervalError = false
                    },
                    horizontalInset = FrostSpacing.xs,
                )
                FormTextField(
                    label = stringResource(R.string.title_pref_auto_update_interval),
                    value = updateInterval,
                    onValueChange = {
                        updateInterval = it
                        isUpdateIntervalError = false
                    },
                    enabled = autoUpdate,
                    keyboardType = KeyboardType.Number,
                    isError = isUpdateIntervalError,
                    supportingText = if (isUpdateIntervalError) stringResource(R.string.toast_invalid_update_interval) else null
                )
            }
            FrostFormSection(title = stringResource(R.string.server_title_proxy_chain)) {
                FormDropdownField(
                    label = stringResource(R.string.sub_setting_pre_profile),
                    placeholder = stringResource(R.string.sub_setting_pre_profile_tip),
                    value = prevProfile,
                    options = profileSuggestions,
                    onValueChange = { prevProfile = it },
                    editable = true,
                    supportingText = stringResource(R.string.sub_setting_entry_proxy_tip)
                )
                FormDropdownField(
                    label = stringResource(R.string.sub_setting_next_profile),
                    placeholder = stringResource(R.string.sub_setting_pre_profile_tip),
                    value = nextProfile,
                    options = profileSuggestions,
                    onValueChange = { nextProfile = it },
                    editable = true,
                    supportingText = stringResource(R.string.sub_setting_exit_proxy_tip)
                )
            }
            FrostFormSection(title = stringResource(R.string.server_section_extra)) {
                FormTextField(stringResource(R.string.sub_setting_filter), filter, { filter = it })
                FormTextField(stringResource(R.string.sub_setting_user_agent), userAgent, { userAgent = it })
                FormTextField(stringResource(R.string.sub_setting_request_headers), requestHeaders, { requestHeaders = it })
            }
        }
    }

    if (showDeleteConfirm) {
        FrostDeleteConfirmModal(
            message = stringResource(R.string.confirm_delete_subscription_group),
            itemName = initial.remarks,
            onConfirm = onDelete,
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
