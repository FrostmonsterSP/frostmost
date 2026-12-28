package pro.depworks.frostmost.ui.checkupdate

import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.CoreNativeManager
import pro.depworks.frostmost.dto.CheckUpdateResult
import pro.depworks.frostmost.handler.AppUpdateReminder
import pro.depworks.frostmost.handler.InstallSource
import pro.depworks.frostmost.handler.InstallSourceResolver
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.UpdateCheckerManager
import pro.depworks.frostmost.ui.base.BaseViewModel
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class CheckUpdateViewModel(application: Application) : BaseViewModel(application) {

    private val _checkPreRelease = MutableStateFlow(
        MmkvManager.decodeSettingsBool(AppConfig.PREF_CHECK_UPDATE_PRE_RELEASE, false)
    )
    val checkPreRelease: StateFlow<Boolean> = _checkPreRelease.asStateFlow()

    private val _checksAutomatically = MutableStateFlow(AppUpdateReminder.checksAutomatically())
    val checksAutomatically: StateFlow<Boolean> = _checksAutomatically.asStateFlow()

    /** Null until resolved; a copy installed by a store is updated there, not on this screen. */
    private val _installSource = MutableStateFlow<InstallSource?>(null)
    val installSource: StateFlow<InstallSource?> = _installSource.asStateFlow()

    private val _updateResult = MutableStateFlow<CheckUpdateResult?>(null)
    val updateResult: StateFlow<CheckUpdateResult?> = _updateResult.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _coreVersion = MutableStateFlow<String?>(null)
    val coreVersion = _coreVersion.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading = _isDownloading.asStateFlow()

    /** Download percentage, or null while the size is unknown. */
    private val _downloadProgress = MutableStateFlow<Int?>(null)
    val downloadProgress = _downloadProgress.asStateFlow()

    private val _readyToInstall = MutableStateFlow(false)
    val readyToInstall = _readyToInstall.asStateFlow()

    private val installRequests = Channel<InstallRequest>(Channel.BUFFERED)
    internal val installRequest = installRequests.receiveAsFlow()

    private var downloadJob: Job? = null
    private var downloadedApk: File? = null

    /** The user chose to update before this screen opened, so the check leads straight to the download. */
    private var installWhenFound = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _coreVersion.value = CoreNativeManager.getLibVersion()
        }
        checkForUpdates()
    }

    fun toggleAutomaticCheck(enabled: Boolean) {
        _checksAutomatically.value = enabled
        viewModelScope.launch(Dispatchers.IO) { AppUpdateReminder.setAutomaticCheck(app, enabled) }
    }

    fun toggleCheckPreRelease(enabled: Boolean) {
        _checkPreRelease.value = enabled
        MmkvManager.encodeSettings(AppConfig.PREF_CHECK_UPDATE_PRE_RELEASE, enabled)
    }

    fun checkForUpdates() {
        if (isLoading.value || _isDownloading.value) return
        launchLoading {
            try {
                _updateResult.value = null
                _readyToInstall.value = false
                downloadedApk = null
                val source = _installSource.value
                    ?: withContext(Dispatchers.IO) { InstallSourceResolver.resolve(app) }.also { _installSource.value = it }
                if (source.kind.isStore) return@launchLoading
                val result = UpdateCheckerManager.checkForUpdate(app, _checkPreRelease.value)
                if (result.hasUpdate) {
                    _updateResult.value = result
                    _showUpdateDialog.value = true
                    if (installWhenFound) installUpdate()
                } else {
                    toastSuccess(R.string.update_already_latest_version)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to check for updates", e)
                toastError(R.string.toast_failure)
            } finally {
                installWhenFound = false
            }
        }
    }

    /** Call right after the ViewModel is created: its first check is still running then. */
    fun installWhenFound() {
        installWhenFound = true
        viewModelScope.launch(Dispatchers.IO) { AppUpdateReminder.accept(app) }
    }

    fun installUpdate(returnedFromSettings: Boolean = false) {
        val update = _updateResult.value ?: return
        if (_isDownloading.value || !update.canInstallOver) return
        downloadJob = viewModelScope.launch {
            _downloadProgress.value = null
            _isDownloading.value = true
            try {
                val cached = downloadedApk?.takeIf { file -> withContext(Dispatchers.IO) { file.isFile } }
                val apk = cached ?: UpdateCheckerManager.downloadUpdate(app, update) { _downloadProgress.value = it }
                downloadedApk = apk
                _readyToInstall.value = true

                val request = withContext(Dispatchers.IO) {
                    val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                        app.packageManager.canRequestPackageInstalls()
                    if (canInstall) {
                        InstallRequest.OpenInstaller(FileProvider.getUriForFile(app, "${app.packageName}.cache", apk))
                    } else {
                        InstallRequest.AllowSource
                    }
                }
                if (returnedFromSettings && request == InstallRequest.AllowSource) {
                    toast(R.string.update_install_permission_required)
                } else {
                    installRequests.send(request)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to prepare app update", e)
                toastError(R.string.update_prepare_failed)
            } finally {
                _isDownloading.value = false
            }
        }
    }

    fun dismissUpdateDialog() {
        downloadJob?.cancel()
        _showUpdateDialog.value = false
    }
}

internal sealed interface InstallRequest {
    data object AllowSource : InstallRequest
    data class OpenInstaller(val uri: Uri) : InstallRequest
}
