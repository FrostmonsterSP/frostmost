package pro.depworks.frostmost.ui.subscription

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.extension.toast
import pro.depworks.frostmost.handler.MmkvManager.rememberMmkvBool
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.base.BaseComponentActivity
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.DeleteConfirmDialog
import pro.depworks.frostmost.ui.compose.FrostEmptyNote
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSwitch
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.QRCodeDialog
import pro.depworks.frostmost.ui.compose.ReorderableListItem
import pro.depworks.frostmost.ui.compose.SelectListDialog
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem
import pro.depworks.frostmost.ui.compose.frostCardColors
import pro.depworks.frostmost.ui.compose.frostListBottomPadding
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.util.Utils
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private enum class SubscriptionShareAction(@StringRes val labelRes: Int) {
    QRCode(R.string.share_subscription_qrcode),
    Clipboard(R.string.share_subscription_clipboard)
}

private data class SubscriptionDeleteTarget(val guid: String, val name: String)

class SubSettingActivity : BaseComponentActivity() {
    private val viewModel: SubscriptionsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun ScreenContent() {
        val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
        SubSettingScreen(
            viewModel = viewModel,
            isLoading = isLoading,
            onBackClick = { finish() },
            onAddClick = { startActivity(Intent(this, SubEditActivity::class.java)) },
            onSubUpdate = { viewModel.updateSubscriptions() },
            onEditSub = { subId ->
                startActivity(Intent(this, SubEditActivity::class.java).putExtra("subId", subId))
            },
            onRemoveSub = { subId -> removeSub(subId) },
            onShareQRCode = viewModel::shareQRCode,
            onShareClipboard = { url ->
                Utils.setClipboard(this, url)
                toast(getString(R.string.toast_success))
            }
        )
    }

    override fun onResume() {
        super.onResume()
        viewModel.reload()
    }

    private fun removeSub(subId: String) {
        viewModel.remove(subId)
    }
}

@Composable
fun SubSettingScreen(
    viewModel: SubscriptionsViewModel,
    isLoading: Boolean,
    onBackClick: () -> Unit,
    onAddClick: () -> Unit,
    onSubUpdate: () -> Unit,
    onEditSub: (String) -> Unit,
    onRemoveSub: (String) -> Unit,
    onShareQRCode: (String) -> Unit,
    onShareClipboard: (String) -> Unit
) {
    val subscriptions by viewModel.subsFlow.collectAsStateWithLifecycle()
    var showUpdateDialog by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<SubscriptionDeleteTarget?>(null) }
    val confirmRemove = SettingsManager.confirmsRemoval()

    var shareTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val qrCodeBitmap by viewModel.qrCode.collectAsStateWithLifecycle()

    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        viewModel.move(from.index, to.index)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.title_sub_setting),
                onBackClick = onBackClick,
                isLoading = isLoading,
                actions = {
                    IconButton(onClick = onAddClick) {
                        Icon(painterResource(R.drawable.ic_add_24dp), contentDescription = stringResource(R.string.acc_add_subscription))
                    }
                    IconButton(onClick = { showUpdateDialog = true }) {
                        Icon(painterResource(R.drawable.ic_refresh_24dp), contentDescription = stringResource(R.string.acc_update_subscriptions))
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
            if (subscriptions.isEmpty() && !isLoading) {
                item(key = "empty") { FrostEmptyNote() }
            }
            itemsIndexed(
                items = subscriptions,
                key = { _, item -> item.guid }
            ) { _, subCache ->
                ReorderableItem(reorderableState, key = subCache.guid) { isDragging ->
                    ReorderableListItem(
                        scope = this,
                        isDragging = isDragging
                    ) {
                        SubscriptionRow(
                            item = subCache,
                            onShare = { shareTarget = Pair(subCache.guid, subCache.subscription.url) },
                            onEdit = { onEditSub(subCache.guid) },
                            onRemove = {
                                if (confirmRemove) {
                                    removeTarget = SubscriptionDeleteTarget(
                                        subCache.guid,
                                        subCache.subscription.remarks,
                                    )
                                } else {
                                    onRemoveSub(subCache.guid)
                                }
                            },
                            onEnabledChange = { checked ->
                                val updated = subCache.subscription.copy()
                                updated.enabled = checked
                                viewModel.update(subCache.guid, updated)
                            }
                        )
                    }
                }
            }
        }
    }

    if (shareTarget != null) {
        val (_, url) = shareTarget!!
        SelectListDialog(
            options = SubscriptionShareAction.entries,
            optionText = { stringResource(it.labelRes) },
            onSelected = { action ->
                shareTarget = null
                when (action) {
                    SubscriptionShareAction.QRCode -> onShareQRCode(url)
                    SubscriptionShareAction.Clipboard -> onShareClipboard(url)
                }
            },
            onDismiss = { shareTarget = null }
        )
    }

    // QR Code Dialog
    if (qrCodeBitmap != null) {
        QRCodeDialog(
            bitmap = qrCodeBitmap,
            onDismiss = viewModel::dismissQRCode
        )
    }

    removeTarget?.let { target ->
        DeleteConfirmDialog(
            message = stringResource(R.string.confirm_delete_subscription_group),
            itemName = target.name,
            onConfirm = {
                removeTarget = null
                onRemoveSub(target.guid)
            },
            onDismiss = { removeTarget = null }
        )
    }

    if (showUpdateDialog) {

        var updateSubscription by rememberMmkvBool(AppConfig.PREF_UPDATE_SUBSCRIPTION, false)
        var autoTestAfterUpdateSubscription by rememberMmkvBool(AppConfig.PREF_AUTO_TEST_AFTER_UPDATE_SUBSCRIPTION, false)
        var autoRemoveInvalidAfterTest by rememberMmkvBool(AppConfig.PREF_AUTO_REMOVE_INVALID_AFTER_TEST, false)
        var autoSortAfterTest by rememberMmkvBool(AppConfig.PREF_AUTO_SORT_AFTER_TEST, false)
        var trafficNotificationEnabled by rememberMmkvBool(AppConfig.PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION, false)
        var expiryNotificationEnabled by rememberMmkvBool(AppConfig.PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION, false)

        val card = frostCardColors()
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.title_sub_update),
                    style = MaterialTheme.typography.titleLarge,
                    color = card.content,
                )
            },
            text = {
                // Six rows with explanations are taller than a phone: the rows scroll, the actions stay.
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.title_sub_update),
                        checked = updateSubscription,
                        onCheckedChange = { updateSubscription = it },
                        horizontalInset = 0.dp
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.title_pref_auto_test_after_update_subscription),
                        summary = stringResource(R.string.summary_pref_auto_test_after_update_subscription),
                        checked = autoTestAfterUpdateSubscription,
                        onCheckedChange = { autoTestAfterUpdateSubscription = it },
                        horizontalInset = 0.dp
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.title_pref_auto_remove_invalid_after_test),
                        summary = stringResource(R.string.summary_pref_auto_remove_invalid_after_test),
                        checked = autoRemoveInvalidAfterTest,
                        enabled = autoTestAfterUpdateSubscription,
                        onCheckedChange = { autoRemoveInvalidAfterTest = it },
                        horizontalInset = 0.dp
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.title_pref_auto_sort_after_test),
                        summary = stringResource(R.string.summary_pref_auto_sort_after_test),
                        checked = autoSortAfterTest,
                        enabled = autoTestAfterUpdateSubscription,
                        onCheckedChange = { autoSortAfterTest = it },
                        horizontalInset = 0.dp
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.title_pref_subscription_traffic_notification),
                        summary = stringResource(R.string.summary_pref_subscription_traffic_notification),
                        checked = trafficNotificationEnabled,
                        onCheckedChange = { trafficNotificationEnabled = it },
                        horizontalInset = 0.dp
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.title_pref_subscription_expiry_notification),
                        summary = stringResource(R.string.summary_pref_subscription_expiry_notification),
                        checked = expiryNotificationEnabled,
                        onCheckedChange = { expiryNotificationEnabled = it },
                        horizontalInset = 0.dp
                    )
                }
            },
            confirmButton = {
                FrostTextButton(
                    label = stringResource(R.string.action_ok),
                    onClick = {
                        showUpdateDialog = false
                        onSubUpdate()
                    }
                )
            },
            dismissButton = {
                FrostTextButton(
                    label = stringResource(R.string.action_cancel),
                    onClick = { showUpdateDialog = false }
                )
            },
            containerColor = card.container,
            textContentColor = card.content,
            titleContentColor = card.content,
            shape = FrostRadius.card,
            tonalElevation = 0.dp,
        )
    }
}

/**
 * One subscription: the text opens its editor, the rare actions sit in an overflow menu, the switch
 * turns it on and off. It is the pattern of a server row on the home screen; three icons and a switch
 * in one line left the name about 120 dp on a phone.
 *
 * The line under the name is the host and not the address: a subscription address carries the
 * owner's token, and a list is what people show to others or take a screenshot of.
 */
@Composable
private fun SubscriptionRow(
    item: SubscriptionCache,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    val remarks = item.subscription.remarks
    val url = item.subscription.url
    val host = remember(url) { url.toUri().host.orEmpty() }
    val updated = Utils.formatTimestamp(item.subscription.lastUpdated)
    val editSubscriptionLabel = stringResource(R.string.acc_edit_subscription_named, remarks)
    val actionsLabel = stringResource(R.string.home_server_actions_named, remarks)
    val toggleSubscriptionLabel = stringResource(R.string.acc_toggle_subscription_named, remarks)
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = FrostSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = editSubscriptionLabel, onClick = onEdit)
                .heightIn(min = FrostSpacing.rowHeight)
                .padding(start = FrostSpacing.l, end = FrostSpacing.s, top = FrostSpacing.m, bottom = FrostSpacing.m),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = remarks,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (host.isNotEmpty()) {
                Text(
                    text = host,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (updated.isNotEmpty()) {
                Text(
                    text = updated,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(painterResource(R.drawable.ic_more_vert_24dp), contentDescription = actionsLabel)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit)) },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    },
                )
                if (url.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.acc_share_subscription)) },
                        onClick = {
                            menuOpen = false
                            onShare()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuOpen = false
                        onRemove()
                    },
                )
            }
        }
        FrostSwitch(
            checked = item.subscription.enabled,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.semantics { contentDescription = toggleSubscriptionLabel },
        )
    }
}
