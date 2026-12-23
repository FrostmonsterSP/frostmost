package pro.depworks.frostmost.ui.server

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.EConfigType
import pro.depworks.frostmost.extension.isComplexType
import pro.depworks.frostmost.extension.moveItem
import pro.depworks.frostmost.extension.toast
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FormDropdownField
import pro.depworks.frostmost.ui.compose.FormTextField
import pro.depworks.frostmost.ui.compose.FrostChip
import pro.depworks.frostmost.ui.compose.FrostDeleteConfirmModal
import pro.depworks.frostmost.ui.compose.FrostElevation
import pro.depworks.frostmost.ui.compose.FrostFormSection
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSaveBar
import pro.depworks.frostmost.ui.compose.FrostSecondaryButton
import pro.depworks.frostmost.ui.compose.FrostSectionTitle
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurface
import pro.depworks.frostmost.ui.compose.frostInnerColors
import pro.depworks.frostmost.ui.compose.reorderableDragHandle
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.UUID

class ServerProxyChainActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::ServerProxyChainSection)
}

internal class ServerProxyChainSection(environment: SectionEnvironment) : SectionController(environment) {
    private val editGuid by lazy { intent.getStringExtra("guid").orEmpty() }
    private val isRunning get() = runningProfile(editGuid)
    private val subscriptionId by lazy { intent.getStringExtra("subscriptionId") }

    private lateinit var allRemarks: List<String>
    private lateinit var initialRemarks: String
    private lateinit var initialMembers: List<String>

    override fun loadEditor() {
        allRemarks = SettingsManager.getProfileRemarks(
            excludeConfigTypes = setOf(EConfigType.CUSTOM, EConfigType.POLICYGROUP, EConfigType.PROXYCHAIN)
        )
        val config = MmkvManager.decodeServerConfig(editGuid)
        initialRemarks = config?.remarks ?: ""
        initialMembers = config?.proxyChainProfiles?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: listOf("", "")
    }

    @Composable
    override fun ScreenContent() {
        ProxyChainScreen(
            editGuid = editGuid,
            isRunning = isRunning,
            initialRemarks = initialRemarks,
            initialMembers = initialMembers,
            allRemarks = allRemarks,
            onBackClick = { finish() },
            onSave = { remarks, members -> saveServer(remarks, members) },
            onDelete = { deleteServer() }
        )
    }

    private fun saveServer(
        remarks: String,
        members: List<String>
    ): Boolean {
        if (remarks.isBlank()) {
            return false
        }

        val chainMembers = members
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (chainMembers.size != members.size) {
            toast(R.string.server_proxy_chain_members_unselected)
            return false
        }

        if (chainMembers.size < 2) {
            toast(R.string.server_proxy_chain_members_insufficient)
            return false
        }

        val invalidMembers = chainMembers.filter { member ->
            val profile = SettingsManager.getServerViaRemarks(member)
            profile == null || profile.configType.isComplexType()
        }

        if (invalidMembers.isNotEmpty()) {
            toast(
                getString(
                    R.string.server_proxy_chain_members_invalid,
                    invalidMembers.joinToString(", ")
                )
            )
            return false
        }

        val config =
            MmkvManager.decodeServerConfig(editGuid)
                ?: ProfileItem.create(EConfigType.PROXYCHAIN)

        config.remarks = remarks.trim()
        config.proxyChainProfiles =
            chainMembers.joinToString(",")

        config.description =
            chainMembers.joinToString(" -> ")

        if (
            config.subscriptionId.isEmpty() &&
            !subscriptionId.isNullOrEmpty()
        ) {
            config.subscriptionId = subscriptionId.orEmpty()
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
}

@Composable
fun ProxyChainScreen(
    editGuid: String,
    isRunning: Boolean,
    initialRemarks: String,
    initialMembers: List<String>,
    allRemarks: List<String>,
    onBackClick: () -> Unit,
    onSave: (String, List<String>) -> Boolean,
    onDelete: () -> Unit
) {
    var remarks by rememberSaveable { mutableStateOf(initialRemarks) }
    var isRemarksError by rememberSaveable { mutableStateOf(false) }
    var members by rememberSaveable { mutableStateOf(initialMembers) }
    var memberKeys by rememberSaveable { mutableStateOf(List(initialMembers.size) { UUID.randomUUID().toString() }) }
    var showProfileDeleteConfirm by remember { mutableStateOf(false) }
    var memberToDeleteKey by rememberSaveable { mutableStateOf<String?>(null) }
    val showDelete = editGuid.isNotEmpty() && !isRunning

    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val fromIndex = memberKeys.indexOf(from.key)
        val toIndex = memberKeys.indexOf(to.key)
        if (fromIndex != -1 && toIndex != -1) {
            val reordered = members.toMutableList()
            val reorderedKeys = memberKeys.toMutableList()
            if (reordered.moveItem(fromIndex, toIndex)) {
                reorderedKeys.moveItem(fromIndex, toIndex)
                members = reordered
                memberKeys = reorderedKeys
            }
        }
    }

    val onSaveClick = {
        val remarksErr = remarks.isBlank()
        isRemarksError = remarksErr

        if (!remarksErr) {
            onSave(remarks, members)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.server_title_proxy_chain),
                onBackClick = onBackClick,
                actions = {
                    if (showDelete) {
                        IconButton(onClick = { showProfileDeleteConfirm = true }) {
                            Icon(painterResource(R.drawable.ic_delete_24dp), contentDescription = stringResource(R.string.acc_delete))
                        }
                    }
                }
            )
        },
        bottomBar = { FrostSaveBar(onSave = onSaveClick) }
    ) { innerPadding ->
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScrollbar(lazyListState),
            contentPadding = PaddingValues(
                start = FrostSpacing.screenH,
                end = FrostSpacing.screenH,
                top = FrostSpacing.l,
                bottom = FrostSpacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap),
        ) {
            item(key = "remarks_field") {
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
                }
            }

            item(key = "members_header") {
                FrostSectionTitle(stringResource(R.string.server_section_chain_members))
            }

            itemsIndexed(items = members, key = { index, _ -> memberKeys[index] }) { index, member ->
                val memberKey = memberKeys[index]
                ReorderableItem(reorderableState, key = memberKey) { isDragging ->
                    val elevation by animateDpAsState(
                        if (isDragging) FrostElevation.action else FrostElevation.card
                    )
                    FrostSurface(
                        colors = frostInnerColors(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = FrostRadius.inner,
                        elevation = elevation,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(with(this) { reorderableDragHandle() })
                                .padding(
                                    start = FrostSpacing.m,
                                    end = FrostSpacing.xs,
                                    top = FrostSpacing.xs,
                                    bottom = FrostSpacing.xs,
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // The step number is the chain order, which is the whole meaning of the
                            // number, so it stays visible next to the field rather than inside it.
                            FrostChip(
                                label = "${index + 1}",
                                modifier = Modifier.padding(end = FrostSpacing.s),
                            )
                            FormDropdownField(
                                label = stringResource(R.string.server_lab_remarks),
                                placeholder = stringResource(R.string.server_proxy_chain_member_unselected),
                                value = member,
                                options = allRemarks,
                                onValueChange = { newVal ->
                                    members = members.toMutableList().also { it[index] = newVal }
                                },
                                editable = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                if (member.isBlank()) {
                                    val (remainingMembers, remainingKeys) = withoutProxyChainMember(members, memberKeys, memberKey)
                                    members = remainingMembers
                                    memberKeys = remainingKeys
                                } else {
                                    memberToDeleteKey = memberKey
                                }
                            }) {
                                Icon(
                                    painterResource(R.drawable.ic_delete_24dp),
                                    contentDescription = stringResource(R.string.acc_remove)
                                )
                            }
                        }
                    }
                }
            }
            // Adding a member belongs to the list it extends, not to the bar that saves the form.
            item(key = "add_member") {
                FrostSecondaryButton(
                    label = stringResource(R.string.acc_add_member),
                    icon = painterResource(R.drawable.ic_add_24dp),
                    onClick = {
                        members = members + ""
                        memberKeys = memberKeys + UUID.randomUUID().toString()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showProfileDeleteConfirm) {
        FrostDeleteConfirmModal(
            message = stringResource(R.string.confirm_delete_profile),
            itemName = initialRemarks,
            onConfirm = { showProfileDeleteConfirm = false; onDelete() },
            onDismiss = { showProfileDeleteConfirm = false }
        )
    }
    memberToDeleteKey?.let { memberKey ->
        FrostDeleteConfirmModal(
            message = stringResource(R.string.confirm_delete_proxy_chain_member),
            itemName = members.getOrNull(memberKeys.indexOf(memberKey)).orEmpty(),
            onConfirm = {
                val (remainingMembers, remainingKeys) = withoutProxyChainMember(members, memberKeys, memberKey)
                members = remainingMembers
                memberKeys = remainingKeys
                memberToDeleteKey = null
            },
            onDismiss = { memberToDeleteKey = null }
        )
    }
}
