package pro.depworks.frostmost.ui.userasset

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.AssetUrlCache
import pro.depworks.frostmost.dto.entities.AssetUrlItem
import pro.depworks.frostmost.extension.toast
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.base.HelperBaseComponentActivity
import pro.depworks.frostmost.ui.compose.AppDropdownMenuItems
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.DeleteConfirmDialog
import pro.depworks.frostmost.ui.compose.FrostCardGroup
import pro.depworks.frostmost.ui.compose.FrostEmptyNote
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSectionTitle
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.SettingsListItem
import pro.depworks.frostmost.ui.compose.frostListBottomPadding
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

private enum class AddAssetMenuAction(@StringRes val labelRes: Int) {
    File(R.string.menu_item_add_file),
    Url(R.string.menu_item_add_url),
    QRCode(R.string.menu_item_scan_qrcode)
}

private data class AssetDeleteTarget(val guid: String, val name: String)

class UserAssetActivity : HelperBaseComponentActivity() {

    private val viewModel: UserAssetViewModel by viewModels()
    private val extDir by lazy { File(Utils.userAssetPath(this)) }
    private val isLoadingState = MutableStateFlow(false)
    private val geoFilesSourceState = MutableStateFlow("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        geoFilesSourceState.value = getGeoFilesSources()
    }

    @Composable
    override fun ScreenContent() {
        val isLoading by isLoadingState.collectAsStateWithLifecycle()
        val geoFilesSource by geoFilesSourceState.collectAsStateWithLifecycle()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        UserAssetScreen(
            uiState = uiState,
            isLoading = isLoading,
            geoFilesSource = geoFilesSource,
            geoFilesSourcesList = AppConfig.GEO_FILES_SOURCES.toList(),
            onBackClick = { finish() },
            onGeoSourceSelected = { value ->
                MmkvManager.encodeSettings(AppConfig.PREF_GEO_FILES_SOURCES, value)
                geoFilesSourceState.value = value
                refreshData()
            },
            onAddFileClick = { showFileChooser() },
            onAddUrlClick = { startActivity(Intent(this, UserAssetUrlActivity::class.java)) },
            onAddQrcodeClick = { importAssetFromQRcode() },
            onDownloadClick = { downloadGeoFiles() },
            onEditAsset = { guid ->
                startActivity(Intent(this, UserAssetUrlActivity::class.java).putExtra("assetId", guid))
            },
            onRemoveAsset = { guid, name ->
                extDir.listFiles()?.find { it.name == name }?.delete()
                MmkvManager.removeAssetUrl(guid)
                initAssets()
            }
        )
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    private fun getGeoFilesSources(): String {
        return MmkvManager.decodeSettingsString(AppConfig.PREF_GEO_FILES_SOURCES) ?: AppConfig.GEO_FILES_SOURCES.first()
    }

    private fun showFileChooser() {
        launchFileChooser { uri ->
            if (uri == null) {
                return@launchFileChooser
            }

            val assetId = Utils.getUuid()
            runCatching {
                val assetItem = AssetUrlItem(
                    getCursorName(uri) ?: uri.toString(),
                    "file"
                )

                val assetList = MmkvManager.decodeAssetUrls()
                if (assetList.any { it.assetUrl.remarks == assetItem.remarks && it.guid != assetId }) {
                    toast(R.string.msg_remark_is_duplicate)
                } else {
                    MmkvManager.encodeAsset(assetId, assetItem)
                    copyFile(uri)
                }
            }.onFailure {
                toastError(R.string.toast_asset_copy_failed)
                MmkvManager.removeAssetUrl(assetId)
            }
        }
    }

    private fun copyFile(uri: Uri): String {
        val targetFile = File(extDir, getCursorName(uri) ?: uri.toString())
        contentResolver.openInputStream(uri).use { inputStream ->
            targetFile.outputStream().use { fileOut ->
                inputStream?.copyTo(fileOut)
                toastSuccess(R.string.toast_success)
                refreshData()
            }
        }
        return targetFile.path
    }

    private fun getCursorName(uri: Uri): String? = try {
        contentResolver.query(uri, null, null, null, null)?.let { cursor ->
            cursor.run {
                if (moveToFirst()) getString(getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                else null
            }.also { cursor.close() }
        }
    } catch (e: Exception) {
        LogUtil.e(AppConfig.TAG, "Failed to get cursor name", e)
        null
    }

    private fun importAssetFromQRcode(): Boolean {
        launchQRCodeScanner { scanResult ->
            if (scanResult != null) {
                importAsset(scanResult)
            }
        }
        return true
    }

    private fun importAsset(url: String?): Boolean {
        try {
            if (!Utils.isValidUrl(url)) {
                toast(R.string.toast_invalid_url)
                return false
            }
            startActivity(
                Intent(this, UserAssetUrlActivity::class.java)
                    .putExtra(UserAssetUrlActivity.ASSET_URL_QRCODE, url)
            )
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to import asset from URL", e)
            return false
        }
        return true
    }

    private fun downloadGeoFiles() {
        isLoadingState.value = true
        toast(R.string.msg_downloading_content)

        val proxyUsername = SettingsManager.getSocksUsername()
        val proxyPassword = SettingsManager.getSocksPassword()
        val httpPort = SettingsManager.getHttpPort()
        lifecycleScope.launch {
            refreshData().join()
            val result = withContext(Dispatchers.IO) {
                viewModel.downloadGeoFiles(extDir, httpPort, proxyUsername, proxyPassword)
            }
            if (result.successCount > 0) {
                toast(
                    resources.getQuantityString(
                        R.plurals.title_update_asset_count,
                        result.successCount,
                        result.successCount,
                    )
                )
            } else {
                toast(getString(R.string.toast_failure))
            }
            refreshData().join()
            isLoadingState.value = false
        }
    }

    private fun initAssets() {
        lifecycleScope.launch(Dispatchers.Default) {
            SettingsManager.initAssets(this@UserAssetActivity, assets)
            withContext(Dispatchers.Main) {
                refreshData()
            }
        }
    }

    private fun refreshData() = viewModel.reload(getGeoFilesSources(), extDir)
}

@Composable
internal fun UserAssetScreen(
    uiState: UserAssetUiState,
    isLoading: Boolean,
    geoFilesSource: String,
    geoFilesSourcesList: List<String>,
    onBackClick: () -> Unit,
    onGeoSourceSelected: (String) -> Unit,
    onAddFileClick: () -> Unit,
    onAddUrlClick: () -> Unit,
    onAddQrcodeClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onEditAsset: (String) -> Unit,
    onRemoveAsset: (String, String) -> Unit
) {
    var showAddMenu by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<AssetDeleteTarget?>(null) }
    val listState = rememberLazyListState()

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.title_user_asset_setting),
                onBackClick = onBackClick,
                isLoading = isLoading,
                actions = {
                    Box(modifier = Modifier.wrapContentSize(Alignment.TopEnd)) {
                        IconButton(onClick = { showAddMenu = true }) {
                            Icon(painterResource(R.drawable.ic_add_24dp), contentDescription = stringResource(R.string.acc_add_asset))
                        }
                        DropdownMenu(
                            expanded = showAddMenu,
                            onDismissRequest = { showAddMenu = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                            shape = FrostRadius.card,
                            tonalElevation = 0.dp,
                            offset = DpOffset(x = 0.dp, y = 0.dp),
                            modifier = Modifier.wrapContentWidth(Alignment.End)
                        ) {
                            AppDropdownMenuItems(AddAssetMenuAction.entries, { it.labelRes }) { action ->
                                showAddMenu = false
                                when (action) {
                                    AddAssetMenuAction.File -> onAddFileClick()
                                    AddAssetMenuAction.Url -> onAddUrlClick()
                                    AddAssetMenuAction.QRCode -> onAddQrcodeClick()
                                }
                            }
                        }
                    }
                    IconButton(onClick = onDownloadClick) {
                        Icon(painterResource(R.drawable.ic_cloud_download_24dp), contentDescription = stringResource(R.string.acc_download_file))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScrollbar(listState),
            contentPadding = PaddingValues(
                start = FrostSpacing.screenH,
                end = FrostSpacing.screenH,
                top = FrostSpacing.s,
                bottom = frostListBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.s),
        ) {
            item(key = "geo_source") {
                FrostCardGroup {
                    SettingsListItem(
                        title = stringResource(R.string.asset_geo_files_sources),
                        entries = geoFilesSourcesList,
                        values = geoFilesSourcesList,
                        selectedValue = geoFilesSource,
                        onSelected = { onGeoSourceSelected(it) }
                    )
                }
            }
            item(key = "assets_title") {
                FrostSectionTitle(
                    text = stringResource(R.string.title_user_asset_setting),
                    modifier = Modifier.padding(top = FrostSpacing.m),
                )
            }
            if (uiState.assets.isEmpty()) {
                item(key = "empty") {
                    FrostEmptyNote()
                }
            }
            itemsIndexed(items = uiState.assets, key = { _, item -> item.guid }) { _, item ->
                UserAssetItem(
                    item = item,
                    fileMetadata = uiState.fileMetadata[item.guid],
                    onEdit = { onEditAsset(item.guid) },
                    onDeleteClick = {
                        deleteTarget = AssetDeleteTarget(item.guid, item.assetUrl.remarks)
                    }
                )
            }
        }
    }

    deleteTarget?.let { asset ->
        DeleteConfirmDialog(
            message = stringResource(R.string.confirm_delete_asset_file),
            itemName = asset.name,
            onConfirm = {
                deleteTarget = null
                onRemoveAsset(asset.guid, asset.name)
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

/**
 * One asset file: name, size and date, plus edit and delete.
 *
 * The two icons are separate focus targets with their own names, since they do different things; the
 * text block is merged, so the file reads as one line rather than as three fragments.
 */
@Composable
private fun UserAssetItem(
    item: AssetUrlCache,
    fileMetadata: AssetFileMetadata?,
    onEdit: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val propertiesText = if (fileMetadata != null) {
        val fileSize = Formatter.formatFileSize(context, fileMetadata.length)
        val skeleton = if (DateFormat.is24HourFormat(context)) "yMMMdHm" else "yMMMdhm"
        val formattedDate = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .format(Date(fileMetadata.lastModified))
        "$fileSize  •  $formattedDate"
    } else {
        stringResource(R.string.msg_file_not_found)
    }
    val showEditButton = item.assetUrl.locked != true && item.assetUrl.url != "file"
    val remarks = item.assetUrl.remarks
    val editLabel = stringResource(R.string.acc_edit_asset_named, remarks)
    val deleteLabel = stringResource(R.string.acc_delete_asset_named, remarks)

    FrostCardGroup {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = FrostSpacing.l, end = FrostSpacing.s, top = FrostSpacing.m, bottom = FrostSpacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {},
            ) {
                Text(
                    text = remarks,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = propertiesText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showEditButton) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.semantics { contentDescription = editLabel }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit_24dp),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.semantics { contentDescription = deleteLabel }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_24dp),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
