package pro.depworks.frostmost.ui.checkupdate

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.base.BaseComponentActivity
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FrostCardGroup
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.NavigationBarsSpacer
import pro.depworks.frostmost.ui.compose.SettingsMenuItem
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem
import pro.depworks.frostmost.ui.compose.VersionInfoBlock
import pro.depworks.frostmost.ui.compose.frostCardColors
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.muted
import pro.depworks.frostmost.ui.compose.verticalScrollbar
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.launch

class CheckUpdateActivity : BaseComponentActivity() {

    private val viewModel: CheckUpdateViewModel by viewModels()

    private val installSourceSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.installUpdate(returnedFromSettings = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.installRequest.collect(::openInstallRequest)
            }
        }
    }

    private fun openInstallRequest(request: InstallRequest) {
        try {
            when (request) {
                InstallRequest.AllowSource -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    installSourceSettings.launch(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", packageName, null))
                    )
                }
                is InstallRequest.OpenInstaller -> startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(request.uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }
        } catch (e: ActivityNotFoundException) {
            LogUtil.e(AppConfig.TAG, "System update installer unavailable", e)
            viewModel.toastError(R.string.update_installer_unavailable)
        } catch (e: SecurityException) {
            LogUtil.e(AppConfig.TAG, "System update installer blocked", e)
            viewModel.toastError(R.string.update_installer_unavailable)
        }
    }

    @Composable
    override fun ScreenContent() {
        CheckUpdateScreen(viewModel = viewModel, onBackClick = { finish() })
    }
}

@Composable
fun CheckUpdateScreen(
    viewModel: CheckUpdateViewModel,
    onBackClick: () -> Unit
) {
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val checkPreRelease by viewModel.checkPreRelease.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val updateResult by viewModel.updateResult.collectAsStateWithLifecycle()

    val isDownloading by viewModel.isDownloading.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val readyToInstall by viewModel.readyToInstall.collectAsStateWithLifecycle()
    val libVersion by viewModel.coreVersion.collectAsStateWithLifecycle()

    val versionText = libVersion?.let { "v${BuildConfig.VERSION_NAME} ($it)" } ?: "v${BuildConfig.VERSION_NAME}"

    // The check-update screen had no surface of its own: it drew its rows straight onto the window
    // background, which is why it looked like settings without settings' page tone.
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = frostPageColors().container,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.update_check_for_update),
                onBackClick = onBackClick,
                isLoading = isLoading || isDownloading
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
                SettingsSwitchItem(
                    icon = painterResource(R.drawable.ic_source_code_24dp),
                    title = stringResource(R.string.update_check_pre_release),
                    checked = checkPreRelease,
                    onCheckedChange = { viewModel.toggleCheckPreRelease(it) }
                )
                SettingsMenuItem(
                    icon = painterResource(R.drawable.ic_check_update_24dp),
                    title = stringResource(R.string.update_check_for_update),
                    onClick = { viewModel.checkForUpdates() }
                )
            }
            VersionInfoBlock(versionText = versionText)
            NavigationBarsSpacer()
        }
    }

    if (showUpdateDialog && updateResult != null) {
        val result = updateResult!!
        val card = frostCardColors()
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog() },
            title = {
                Text(
                    text = stringResource(R.string.update_new_version_found, result.latestVersion ?: ""),
                    style = MaterialTheme.typography.titleLarge,
                    color = card.content,
                )
            },
            text = {
                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.m)) {
                        val percent = downloadProgress
                        if (percent == null) {
                            CircularProgressIndicator()
                            Text(stringResource(R.string.update_downloading))
                        } else {
                            CircularProgressIndicator(progress = { percent / 100f })
                            Text(stringResource(R.string.update_downloading_progress, percent))
                        }
                    }
                } else {
                    val scrollState = rememberScrollState()
                    Text(
                        text = if (result.canInstallOver) {
                            result.releaseNotes.orEmpty()
                        } else {
                            stringResource(
                                R.string.update_signed_by_other_key,
                                stringResource(R.string.title_configuration_backup_restore),
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = card.muted(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .verticalScrollbar(scrollState)
                    )
                }
            },
            confirmButton = {
                val downloadUrl = result.downloadUrl
                if (!result.canInstallOver && downloadUrl != null) {
                    FrostTextButton(
                        label = stringResource(R.string.update_download_apk),
                        onClick = { Utils.openUri(context, downloadUrl) },
                    )
                } else if (!isDownloading) {
                    FrostTextButton(
                        label = stringResource(if (readyToInstall) R.string.update_install else R.string.update_now),
                        onClick = { viewModel.installUpdate() },
                    )
                }
            },
            dismissButton = {
                FrostTextButton(
                    label = stringResource(R.string.action_cancel),
                    onClick = { viewModel.dismissUpdateDialog() }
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
