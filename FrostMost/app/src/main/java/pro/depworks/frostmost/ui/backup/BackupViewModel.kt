package pro.depworks.frostmost.ui.backup

import android.app.Application
import android.net.Uri
import com.tencent.mmkv.MMKV
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.WebDavConfig
import pro.depworks.frostmost.handler.ConfigurationRestore
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SentCopies
import pro.depworks.frostmost.handler.SettingsChangeManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.handler.WebDavManager
import pro.depworks.frostmost.ui.base.BaseViewModel
import pro.depworks.frostmost.ui.compose.ThemeManager
import pro.depworks.frostmost.ui.base.ViewModelEvent
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.ZipUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

class BackupViewModel(application: Application) : BaseViewModel(application) {

    private val _webDavConfig = MutableStateFlow(MmkvManager.decodeWebDavConfig())
    val webDavConfig: StateFlow<WebDavConfig?> = _webDavConfig.asStateFlow()

    sealed interface BackupViewModelEvent : ViewModelEvent {
        data class ShareFile(val filePath: String) : BackupViewModelEvent
        object RestoreSuccess : BackupViewModelEvent
    }

    fun saveWebDavConfig(config: WebDavConfig) {
        MmkvManager.encodeWebDavConfig(config)
        _webDavConfig.value = config
        toastSuccess(R.string.toast_success)
    }

    fun cleanupProfileStorage() {
        launchLoading {
            try {
                val removed = withContext(Dispatchers.IO) {
                    MmkvManager.removeOrphanedServerProfiles()
                }
                if (removed == null) {
                    toastError(R.string.toast_profile_storage_cleanup_skipped)
                } else {
                    toastSuccess(getString(R.string.toast_profile_storage_cleanup, removed))
                }
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to clean up profile storage", e)
                toastError(R.string.toast_failure)
            }
        }
    }

    fun shareBackup(cacheDir: File, appName: String) {
        launchLoading {
            val archive = backupConfigurationToCache(cacheDir, appName)
            if (archive != null) {
                _viewModelEvent.send(BackupViewModelEvent.ShareFile(archive.path))
            } else {
                toastError(R.string.toast_failure)
            }
        }
    }

    fun backupToUri(cacheDir: File, appName: String, targetUri: Uri) {
        launchLoading {
            val archive = backupConfigurationToCache(cacheDir, appName)
            if (archive != null && writeTo(archive, targetUri)) toastSuccess(R.string.toast_success)
            else toastError(R.string.toast_failure)
        }
    }

    private suspend fun writeTo(archive: File, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val output = getApplication<Application>().contentResolver.openOutputStream(targetUri)
            output?.use { target -> archive.inputStream().use { it.copyTo(target) } } != null
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to copy backup to Uri", e)
            false
        } finally {
            archive.delete()
        }
    }

    /** [zipFile] is a copy made for this restore and is deleted after it. */
    fun restoreConfiguration(cacheDir: File, zipFile: File) {
        launchLoading {
            val success = try {
                performRestore(cacheDir, zipFile)
            } finally {
                zipFile.delete()
            }
            if (success) {
                toastSuccess(R.string.toast_success)
                _viewModelEvent.send(BackupViewModelEvent.RestoreSuccess)
            } else {
                toastError(R.string.toast_failure)
            }
        }
    }

    fun backupViaWebDav(cacheDir: File, appName: String) {
        val config = _webDavConfig.value
        if (config == null || (config.baseUrl.isEmpty())) {
            toastError(R.string.title_webdav_config_setting_unknown)
            return
        }

        launchLoading {
            var tempFile: File? = null
            try {
                tempFile = backupConfigurationToCache(cacheDir, appName)
                if (tempFile == null) {
                    toastError(R.string.toast_failure)
                    return@launchLoading
                }

                WebDavManager.init(config)

                val ok = try {
                    WebDavManager.uploadFile(tempFile, AppConfig.WEBDAV_BACKUP_FILE_NAME)
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "WebDAV upload error", e)
                    false
                }

                if (ok) {
                    toastSuccess(R.string.toast_success)
                } else {
                    toastError(R.string.toast_failure)
                }
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "WebDAV backup error", e)
                toastError(R.string.toast_failure)
            } finally {
                tempFile?.delete()
            }
        }
    }

    fun restoreViaWebDav(cacheDir: File) {
        val config = _webDavConfig.value
        if (config == null || (config.baseUrl.isEmpty())) {
            toastError(R.string.title_webdav_config_setting_unknown)
            return
        }

        launchLoading {
            var target: File? = null
            try {
                target = File(cacheDir, "download_${System.currentTimeMillis()}.zip")
                WebDavManager.init(config)
                val ok = WebDavManager.downloadFile(AppConfig.WEBDAV_BACKUP_FILE_NAME, target)
                if (!ok) {
                    toastError(R.string.toast_failure)
                    return@launchLoading
                }

                if (performRestore(cacheDir, target)) {
                    toastSuccess(R.string.toast_success)
                    _viewModelEvent.send(BackupViewModelEvent.RestoreSuccess)
                } else {
                    toastError(R.string.toast_failure)
                }
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "WebDAV download error", e)
                toastError(R.string.toast_failure)
            } finally {
                target?.delete()
            }
        }
    }

    private suspend fun backupConfigurationToCache(cacheDir: File, appName: String): File? =
        withContext(Dispatchers.IO) { SentCopies.create(cacheDir, appName, MMKV::backupAllToDirectory) }

    private suspend fun performRestore(cacheDir: File, zipFile: File): Boolean =
        withContext(Dispatchers.IO) {
            val backupDir = File(cacheDir, "restore_${System.nanoTime()}")
            try {
                if (!ZipUtil.unzipToFolder(zipFile, backupDir.absolutePath)) {
                    return@withContext false
                }

                val restored = ConfigurationRestore.of(getApplication<Application>().filesDir).restore(backupDir)
                if (restored) {
                    // The backup may come from an older version.
                    SettingsManager.initApp(getApplication())
                    // The theme and the picture are held in memory, and the backup brings its own.
                    ThemeManager.refresh()
                    SettingsChangeManager.makeSetupGroupTab()
                    SettingsChangeManager.makeRestartService()
                }
                restored
            } finally {
                backupDir.deleteRecursively()
            }
        }
}
