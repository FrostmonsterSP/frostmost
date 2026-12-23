package pro.depworks.frostmost.ui.userasset

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import android.text.TextUtils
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
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.AssetUrlItem
import pro.depworks.frostmost.extension.toast
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FormTextField
import pro.depworks.frostmost.ui.compose.FrostDeleteConfirmModal
import pro.depworks.frostmost.ui.compose.FrostFormSection
import pro.depworks.frostmost.ui.compose.FrostSaveBar
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import java.io.File

class UserAssetUrlActivity : SectionActivity() {
    companion object {
        const val ASSET_URL_QRCODE = "ASSET_URL_QRCODE"
    }
    @Composable
    override fun ScreenContent() = StandaloneSection(::UserAssetUrlSection)
}

internal class UserAssetUrlSection(environment: SectionEnvironment) : SectionController(environment) {
    private val extDir by lazy { File(Utils.userAssetPath(this)) }
    private val editAssetId by lazy { intent.getStringExtra("assetId").orEmpty() }
    private lateinit var initialRemarks: String
    private lateinit var initialUrl: String

    override fun loadEditor() {
        val assetItem = MmkvManager.decodeAsset(editAssetId)
        val assetUrlQrcode = intent.getStringExtra(UserAssetUrlActivity.ASSET_URL_QRCODE)
        val assetNameQrcode = File(assetUrlQrcode.toString()).name

        when {
            assetItem != null -> {
                initialRemarks = assetItem.remarks
                initialUrl = assetItem.url
            }

            assetUrlQrcode != null -> {
                initialRemarks = assetNameQrcode
                initialUrl = assetUrlQrcode
            }

            else -> {
                initialRemarks = ""
                initialUrl = ""
            }
        }
    }

    @Composable
    override fun ScreenContent() {
        UserAssetUrlScreen(
            editAssetId = editAssetId,
            initialRemarks = initialRemarks,
            initialUrl = initialUrl,
            onBackClick = { finish() },
            onSave = { r, u -> saveServer(r, u) },
            onDelete = { deleteServer() }
        )
    }

    private fun saveServer(remarks: String, url: String): Boolean {
        val assetList = MmkvManager.decodeAssetUrls()
        if (assetList.any { it.assetUrl.remarks == remarks && it.guid != editAssetId }) {
            toast(R.string.msg_remark_is_duplicate)
            return false
        }
        if (TextUtils.isEmpty(remarks) || TextUtils.isEmpty(url)) {
            return false
        }

        var assetItem = MmkvManager.decodeAsset(editAssetId)
        var assetId = editAssetId
        if (assetItem != null) {
            val file = extDir.resolve(assetItem.remarks)
            if (file.exists()) {
                try {
                    file.delete()
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Failed to delete asset file: ${file.path}", e)
                }
            }
        } else {
            assetId = Utils.getUuid()
            assetItem = AssetUrlItem()
        }

        assetItem.remarks = remarks
        assetItem.url = url

        MmkvManager.encodeAsset(assetId, assetItem)
        toastSuccess(R.string.toast_success)
        finish()
        return true
    }

    private fun deleteServer(): Boolean {
        if (editAssetId.isNotEmpty()) {
            MmkvManager.removeAssetUrl(editAssetId)
            finish()
        }
        return true
    }
}

@Composable
fun UserAssetUrlScreen(
    editAssetId: String,
    initialRemarks: String,
    initialUrl: String,
    onBackClick: () -> Unit,
    onSave: (String, String) -> Boolean,
    onDelete: () -> Unit
) {
    var remarks by rememberSaveable(editAssetId, initialRemarks) { mutableStateOf(initialRemarks) }
    var isRemarksError by rememberSaveable(editAssetId) { mutableStateOf(false) }
    var url by rememberSaveable(editAssetId, initialUrl) { mutableStateOf(initialUrl) }
    var isUrlError by rememberSaveable(editAssetId) { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable(editAssetId) { mutableStateOf(false) }

    val onSaveClick = {
        isRemarksError = remarks.isBlank()
        isUrlError = url.isBlank()
        if (!isRemarksError && !isUrlError) {
            onSave(remarks, url)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.title_user_asset_add_url),
                onBackClick = onBackClick,
                actions = {
                    if (editAssetId.isNotEmpty()) {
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FrostSpacing.screenH)
                .padding(top = FrostSpacing.l, bottom = FrostSpacing.xl)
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
                    label = stringResource(R.string.title_url),
                    value = url,
                    onValueChange = {
                        url = it
                        isUrlError = false
                    },
                    keyboardType = KeyboardType.Uri,
                    isError = isUrlError,
                    supportingText = if (isUrlError) stringResource(R.string.server_field_required) else null
                )
            }
        }
    }

    if (showDeleteConfirm) {
        FrostDeleteConfirmModal(
            message = stringResource(R.string.confirm_delete_asset_source),
            itemName = initialRemarks,
            onConfirm = onDelete,
            onDismiss = { showDeleteConfirm = false }
        )
    }
}
