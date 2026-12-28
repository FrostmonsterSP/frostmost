package pro.depworks.frostmost.ui.checkupdate

import pro.depworks.frostmost.ui.base.SectionEnvironment
import pro.depworks.frostmost.ui.base.SectionActivity
import pro.depworks.frostmost.ui.base.SectionController
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.BuildConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.handler.UpdateSource
import pro.depworks.frostmost.handler.storePageUri
import pro.depworks.frostmost.ui.compose.AppTopBar
import pro.depworks.frostmost.ui.compose.FrostListGroup
import pro.depworks.frostmost.ui.compose.FrostModal
import pro.depworks.frostmost.ui.compose.FrostPrimaryButton
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostTextButton
import pro.depworks.frostmost.ui.compose.NavigationBarsSpacer
import pro.depworks.frostmost.ui.compose.SettingsMenuItem
import pro.depworks.frostmost.ui.compose.SettingsSwitchItem
import pro.depworks.frostmost.ui.compose.VersionInfoBlock
import pro.depworks.frostmost.ui.compose.frostPageColors
import pro.depworks.frostmost.ui.compose.muted
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import kotlinx.coroutines.launch

class CheckUpdateActivity : SectionActivity() {
    @Composable
    override fun ScreenContent() = StandaloneSection(::CheckUpdateSection)

    companion object {
        internal const val EXTRA_INSTALL = "pro.depworks.frostmost.extra.INSTALL_UPDATE"

        /** Opens the update screen for a user who already chose to update: the download starts at once. */
        fun installIntent(context: Context): Intent =
            Intent(context, CheckUpdateActivity::class.java).putExtra(EXTRA_INSTALL, true)
    }
}

internal class CheckUpdateSection(environment: SectionEnvironment) : SectionController(environment) {
    private val viewModel: CheckUpdateViewModel by sectionViewModel()

    private val installSourceSettings = registerInstallerSettings {
        viewModel.installUpdate(returnedFromSettings = true)
    }

    override fun initialize() {
        if (intent.getBooleanExtra(CheckUpdateActivity.EXTRA_INSTALL, false)) {
            // Handled once: recreation must not start the download again.
            intent.removeExtra(CheckUpdateActivity.EXTRA_INSTALL)
            viewModel.installWhenFound()
        }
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

    /** Opens the page in the store that installed the app; another store may not have it. */
    private fun openStorePage(installer: String?) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, storePageUri(packageName).toUri()).setPackage(installer))
        } catch (e: ActivityNotFoundException) {
            LogUtil.e(AppConfig.TAG, "Store page unavailable in $installer", e)
            viewModel.toastError(R.string.update_store_unavailable)
        } catch (e: SecurityException) {
            LogUtil.e(AppConfig.TAG, "Store page blocked in $installer", e)
            viewModel.toastError(R.string.update_store_unavailable)
        }
    }

    @Composable
    override fun ScreenContent() {
        CheckUpdateScreen(viewModel = viewModel, onBackClick = { finish() }, onOpenStore = ::openStorePage)
    }
}

@Composable
fun CheckUpdateScreen(
    viewModel: CheckUpdateViewModel,
    onBackClick: () -> Unit,
    onOpenStore: (installer: String?) -> Unit,
) {
    val installSource by viewModel.installSource.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val checksAutomatically by viewModel.checksAutomatically.collectAsStateWithLifecycle()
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
            installSource?.let { source ->
                FrostListGroup(Modifier.padding(horizontal = FrostSpacing.screenH)) {
                    if (source.kind.isStore) {
                        SettingsMenuItem(
                            icon = painterResource(R.drawable.ic_check_update_24dp),
                            title = stringResource(
                                if (source.kind == UpdateSource.GOOGLE_PLAY) R.string.update_open_google_play
                                else R.string.update_open_fdroid
                            ),
                            subtitle = stringResource(R.string.update_from_store_hint),
                            onClick = { onOpenStore(source.installer) }
                        )
                    } else {
                        SettingsSwitchItem(
                            icon = painterResource(R.drawable.ic_refresh_24dp),
                            title = stringResource(R.string.update_check_auto),
                            summary = stringResource(R.string.update_check_auto_note),
                            checked = checksAutomatically,
                            onCheckedChange = { viewModel.toggleAutomaticCheck(it) }
                        )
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
                }
            }
            VersionInfoBlock(versionText = versionText)
            NavigationBarsSpacer()
        }
    }

    if (showUpdateDialog && updateResult != null) {
        val result = updateResult!!
        val card = frostPageColors()
        val context = LocalContext.current
        FrostModal(
            title = stringResource(R.string.update_new_version_found, result.latestVersion ?: ""),
            onDismiss = { viewModel.dismissUpdateDialog() },
        ) {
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
                // The window scrolls by itself; long release notes need no scroller of their own.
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
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FrostTextButton(
                    label = stringResource(R.string.action_cancel),
                    onClick = { viewModel.dismissUpdateDialog() },
                )
                val downloadUrl = result.downloadUrl
                if (!result.canInstallOver && downloadUrl != null) {
                    FrostPrimaryButton(
                        label = stringResource(R.string.update_download_apk),
                        onClick = { Utils.openUri(context, downloadUrl) },
                    )
                } else if (!isDownloading) {
                    FrostPrimaryButton(
                        label = stringResource(if (readyToInstall) R.string.update_install else R.string.update_now),
                        onClick = { viewModel.installUpdate() },
                    )
                }
            }
        }
    }
}
