package pro.depworks.frostmost.ui.backup

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.WebDavConfig
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.extension.toastSuccess
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FrostActionModal
import pro.depworks.frostmost.ui.compose.FrostCardGroup
import pro.depworks.frostmost.ui.compose.FrostDeleteConfirmModal
import pro.depworks.frostmost.ui.compose.FrostInputModal
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.InputField
import pro.depworks.frostmost.ui.compose.NavigationBarsSpacer
import pro.depworks.frostmost.ui.compose.SettingsMenuItem
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

enum class BackupLocation(@StringRes val labelRes: Int) {
    Local(R.string.backup_location_local),
    WebDav(R.string.backup_location_webdav)
}

class BackupActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::BackupSection)
}

internal class BackupSection(environment: SectionEnvironment) : SectionController(environment) {
    private val viewModel: BackupViewModel by sectionViewModel()

    override fun initialize() {
        observeViewModel()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.viewModelEvent.collect { event ->
                    when (event) {
                        is BackupViewModel.BackupViewModelEvent.ShareFile -> {
                            handleShareFile(event.filePath)
                        }

                        is BackupViewModel.BackupViewModelEvent.ExportLocal -> {
                            handleExportLocal(event.cachePath, event.targetUri)
                        }

                        is BackupViewModel.BackupViewModelEvent.RestoreSuccess -> {
                            SettingsManager.initApp(this@BackupSection)
                        }

                        else -> {}
                    }
                }
            }
        }
    }

    @Composable
    override fun ScreenContent() {
        BackupScreen(
            isLoadingState = viewModel.isLoading,
            webDavConfigState = viewModel.webDavConfig,
            onBackupOptionSelected = { location ->
                when (location) {
                    BackupLocation.Local -> backupViaLocal()
                    BackupLocation.WebDav -> viewModel.backupViaWebDav(cacheDir, getString(R.string.app_name))
                }
            },
            onShareClick = { viewModel.shareBackup(cacheDir, getString(R.string.app_name)) },
            onRestoreOptionSelected = { location ->
                when (location) {
                    BackupLocation.Local -> restoreViaLocal()
                    BackupLocation.WebDav -> viewModel.restoreViaWebDav(cacheDir)
                }
            },
            onCleanupProfiles = viewModel::cleanupProfileStorage,
            onWebDavSave = { config -> viewModel.saveWebDavConfig(config) },
            onBackClick = { finish() }
        )
    }

    private fun handleShareFile(filePath: String) {
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("application/zip")
                    .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putExtra(
                        Intent.EXTRA_STREAM,
                        FileProvider.getUriForFile(
                            this,
                            BuildConfig.APPLICATION_ID + ".cache",
                            File(filePath)
                        )
                    ),
                getString(R.string.title_configuration_share)
            )
        )
    }

    private fun handleExportLocal(cachePath: String, targetUri: Uri) {
        try {
            contentResolver.openOutputStream(targetUri)?.use { output ->
                File(cachePath).inputStream().use { input ->
                    input.copyTo(output)
                }
            }
            File(cachePath).delete()
            toastSuccess(R.string.toast_success)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to copy backup to Uri", e)
            toastError(R.string.toast_failure)
        }
    }

    private fun backupViaLocal() {
        val dateFormatted = SimpleDateFormat(
            "yyyy-MM-dd-HH-mm-ss",
            Locale.getDefault()
        ).format(System.currentTimeMillis())
        val defaultFileName = "${getString(R.string.app_name)}_${dateFormatted}.zip"

        launchCreateDocument(defaultFileName) { uri ->
            if (uri != null) {
                viewModel.prepareBackupForUri(cacheDir, getString(R.string.app_name), uri)
            }
        }
    }

    private fun restoreViaLocal() {
        launchFileChooser { uri ->
            if (uri == null) {
                return@launchFileChooser
            }
            try {
                val targetFile =
                    File(cacheDir.absolutePath, "${System.currentTimeMillis()}.zip")
                contentResolver.openInputStream(uri).use { input ->
                    targetFile.outputStream().use { fileOut ->
                        input?.copyTo(fileOut)
                    }
                }
                viewModel.restoreConfiguration(cacheDir, targetFile)
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Error during file restore", e)
                toastError(R.string.toast_failure)
            }
        }
    }
}

@Composable
fun BackupScreen(
    isLoadingState: StateFlow<Boolean>,
    webDavConfigState: StateFlow<WebDavConfig?>,
    onBackupOptionSelected: (BackupLocation) -> Unit,
    onShareClick: () -> Unit,
    onRestoreOptionSelected: (BackupLocation) -> Unit,
    onCleanupProfiles: () -> Unit,
    onWebDavSave: (WebDavConfig) -> Unit,
    onBackClick: () -> Unit
) {
    val isLoading by isLoadingState.collectAsStateWithLifecycle()
    val currentWebDavConfig by webDavConfigState.collectAsStateWithLifecycle()
    var showBackupDialog by rememberSaveable { mutableStateOf(false) }
    var showRestoreDialog by rememberSaveable { mutableStateOf(false) }
    var showCleanupDialog by rememberSaveable { mutableStateOf(false) }
    var showWebDavDialog by rememberSaveable { mutableStateOf(false) }

    val webDavSummary = currentWebDavConfig?.baseUrl

    // The page draws its own surface: backup and restore touch real files, and a screen that only
    // relied on the window background had no card, no page tone and no content padding of its own.
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.title_configuration_backup_restore),
                onBackClick = onBackClick,
                isLoading = isLoading
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(
                    top = FrostSpacing.s,
                    bottom = innerPadding.calculateBottomPadding() + FrostSpacing.xl,
                ),
            verticalArrangement = Arrangement.spacedBy(FrostSpacing.cardGap),
        ) {
            FrostCardGroup(Modifier.padding(horizontal = FrostSpacing.screenH)) {
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_backup_24dp),
                    title = stringResource(R.string.title_configuration_backup),
                    onClick = { showBackupDialog = true }
                )
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_share_24dp),
                    title = stringResource(R.string.title_configuration_share),
                    onClick = onShareClick
                )
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_restore_24dp),
                    title = stringResource(R.string.title_configuration_restore),
                    onClick = { showRestoreDialog = true }
                )
            }
            FrostCardGroup(Modifier.padding(horizontal = FrostSpacing.screenH)) {
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_delete_24dp),
                    title = stringResource(R.string.title_profile_storage_cleanup),
                    subtitle = stringResource(R.string.summary_profile_storage_cleanup),
                    onClick = { showCleanupDialog = true }
                )
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_settings_24dp),
                    title = stringResource(R.string.title_webdav_config_setting),
                    subtitle = webDavSummary,
                    onClick = { showWebDavDialog = true }
                )
            }
            NavigationBarsSpacer()
        }
    }

    if (showBackupDialog) {
        FrostActionModal(
            title = stringResource(R.string.title_configuration_backup),
            actions = BackupLocation.entries,
            labelRes = { it.labelRes },
            onSelected = { location -> onBackupOptionSelected(location) },
            onDismiss = { showBackupDialog = false },
        )
    }
    if (showRestoreDialog) {
        FrostActionModal(
            title = stringResource(R.string.title_configuration_restore),
            actions = BackupLocation.entries,
            labelRes = { it.labelRes },
            onSelected = { location -> onRestoreOptionSelected(location) },
            onDismiss = { showRestoreDialog = false },
        )
    }
    if (showCleanupDialog) {
        FrostDeleteConfirmModal(
            message = stringResource(R.string.message_profile_storage_cleanup),
            onConfirm = onCleanupProfiles,
            onDismiss = { showCleanupDialog = false }
        )
    }
    if (showWebDavDialog) {
        WebDavInputModal(
            initialConfig = currentWebDavConfig,
            onSave = {
                showWebDavDialog = false
                onWebDavSave(it)
            },
            onDismiss = { showWebDavDialog = false }
        )
    }
}

@Composable
private fun WebDavInputModal(
    initialConfig: WebDavConfig?,
    onSave: (WebDavConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var url by rememberSaveable { mutableStateOf(initialConfig?.baseUrl ?: "") }
    var username by rememberSaveable { mutableStateOf(initialConfig?.username ?: "") }
    // The password is the one field not saved into the instance state: a secret stays in memory only.
    var password by remember { mutableStateOf(initialConfig?.password ?: "") }
    var remotePath by rememberSaveable { mutableStateOf(initialConfig?.remoteBasePath ?: "/") }

    val fields = listOf(
        InputField(
            label = stringResource(R.string.title_webdav_url),
            value = url,
            keyboardType = KeyboardType.Uri
        ),
        InputField(
            label = stringResource(R.string.title_webdav_user),
            value = username
        ),
        InputField(
            label = stringResource(R.string.title_webdav_pass),
            value = password,
            isSecret = true
        ),
        InputField(
            label = stringResource(R.string.title_webdav_remote_path),
            value = remotePath
        )
    )

    FrostInputModal(
        title = stringResource(R.string.title_webdav_config_setting),
        fields = fields,
        onFieldChange = { index, value ->
            when (index) {
                0 -> url = value
                1 -> username = value
                2 -> password = value
                3 -> remotePath = value
            }
        },
        confirmLabel = stringResource(R.string.acc_save),
        onConfirm = {
            onSave(
                WebDavConfig(
                    baseUrl = url.trim(),
                    username = username.trim().ifEmpty { null },
                    password = password,
                    remoteBasePath = remotePath.trim().ifEmpty { AppConfig.WEBDAV_BACKUP_DIR }
                )
            )
        },
        onDismiss = onDismiss
    )
}
