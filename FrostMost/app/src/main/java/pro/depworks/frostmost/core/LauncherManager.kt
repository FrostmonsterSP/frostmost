package pro.depworks.frostmost.core

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.extension.isComplexType
import pro.depworks.frostmost.extension.toast
import pro.depworks.frostmost.extension.toastError
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.SettingsManager
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.root.RootManager
import pro.depworks.frostmost.service.CoreProxyOnlyService
import pro.depworks.frostmost.service.CoreRootService
import pro.depworks.frostmost.service.CoreVpnService
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils

object LauncherManager {

    fun startServiceFromToggle(context: Context): Boolean {
        if (MmkvManager.getSelectServer().isNullOrEmpty()) {
            context.toast(R.string.app_tile_first_use)
            return false
        }
        try {
            startContextService(context)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "LauncherManager: ${e.message}", e)
            context.toast(e.message ?: e.javaClass.simpleName)
            return false
        }
        // There is no other sign of the start outside the app.
        if (!isProxyShared()) context.toast(R.string.toast_services_start)
        return true
    }

    /**
     * Requests a start for a screen that shows the result itself, so a failure brings no toast.
     * The daemon returns [attemptId] with the result: a start that was cancelled meanwhile is told
     * from a newer one by it.
     * @return The reason when the start could not even be requested, null when the daemon will answer.
     */
    fun requestStart(context: Context, attemptId: String): StartFailure? {
        return try {
            startContextService(context, attemptId)
            null
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "LauncherManager: ${e.message}", e)
            (e as? CoreStartException)?.reason ?: StartFailure.UNKNOWN
        }
    }

    /**
     * Starts without a screen: boot, Tasker, a restart.
     * @return The reason when the start could not be requested (the user was told), null otherwise.
     */
    fun startService(context: Context, guid: String? = null): StartFailure? {
        LogUtil.i(AppConfig.TAG, "LauncherManager: startService from ${context::class.java.simpleName}")

        if (guid != null) {
            MmkvManager.setSelectServer(guid)
        }

        try {
            startContextService(context)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "LauncherManager: ${e.message}", e)
            context.toast(e.message ?: e.javaClass.simpleName)
            return (e as? CoreStartException)?.reason ?: StartFailure.UNKNOWN
        }
        return null
    }

    fun stopService(context: Context) {
        //context.toast(R.string.toast_services_stop)
        MessageHelper.sendMsg2Service(context, AppConfig.MSG_STATE_STOP, "")
    }

    /** Restarts the active daemon without starting a stopped service. */
    fun restartService(context: Context) {
        MessageHelper.sendMsg2Service(context, AppConfig.MSG_STATE_RESTART, "")
    }

    /** Restarts the active daemon; [onStopped] runs instead when no daemon answered. Never starts one. */
    fun restartServiceIfRunning(context: Context, onStopped: () -> Unit) {
        MessageHelper.sendMsg2ServiceForResult(context, AppConfig.MSG_STATE_RESTART, "") { handled ->
            if (!handled) onStopped()
        }
    }

    private fun isProxyShared(): Boolean = MmkvManager.decodeSettingsBool(AppConfig.PREF_PROXY_SHARING)

    @Throws(Exception::class)
    private fun startContextService(context: Context, attemptId: String? = null) {
        // Note: isRunning check is removed here to avoid loading Native libraries in the UI process.
        // The check is performed in CoreServiceManager when the service starts in the daemon process.

        val guid = MmkvManager.getSelectServer()
            ?: run {
                LogUtil.e(AppConfig.TAG, "LauncherManager: No server selected")
                throw CoreStartException(StartFailure.NO_SERVER, context.getString(R.string.app_tile_first_use))
            }

        val config = MmkvManager.decodeServerConfig(guid)
            ?: run {
                LogUtil.e(AppConfig.TAG, "LauncherManager: Failed to decode server config")
                throw CoreStartException(StartFailure.NO_SERVER, context.getString(R.string.toast_config_file_invalid))
            }

        if (!config.configType.isComplexType()
            && !Utils.isValidUrl(config.server)
            && !Utils.isPureIpAddress(config.server.orEmpty())
        ) {
            LogUtil.e(AppConfig.TAG, "LauncherManager: Invalid server configuration")
            throw CoreStartException(StartFailure.CONFIG_INVALID, context.getString(R.string.toast_config_file_invalid))
        }

        SettingsManager.refreshRuntimeSocksPort()

        if (config.insecure == true && config.pinnedCA256.isNullOrEmpty()) {
            context.toastError(R.string.toast_allow_insecure_deprecated)
            Utils.setClipboard(context, context.getString(R.string.toast_allow_insecure_deprecated))
        }

        if (isProxyShared()) context.toast(R.string.toast_warning_pref_proxysharing_short)

        val isRootMode = SettingsManager.isRootMode()
        if (isRootMode && !RootManager.isRootAvailable()) {
            LogUtil.e(AppConfig.TAG, "LauncherManager: root mode requires root but none available")
            // The home screen has no words for this mode, so the reason is said here for every caller.
            if (attemptId != null) context.toastError(R.string.toast_root_required)
            throw CoreStartException(StartFailure.UNKNOWN, context.getString(R.string.toast_root_required))
        }

        val intent = if (isRootMode) {
            LogUtil.i(AppConfig.TAG, "LauncherManager: Starting Root service")
            Intent(context.applicationContext, CoreRootService::class.java)
        } else if (SettingsManager.isVpnMode()) {
            LogUtil.i(AppConfig.TAG, "LauncherManager: Starting VPN service")
            Intent(context.applicationContext, CoreVpnService::class.java)
        } else {
            LogUtil.i(AppConfig.TAG, "LauncherManager: Starting Proxy service")
            Intent(context.applicationContext, CoreProxyOnlyService::class.java)
        }
        attemptId?.let { intent.putExtra(MessageHelper.EXTRA_REQUEST_ID, it) }

        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: SecurityException) {
            LogUtil.e(AppConfig.TAG, "LauncherManager: Missing permission to start foreground service", e)
            throw IllegalStateException(e.message ?: e.javaClass.simpleName, e)
        } catch (e: RuntimeException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e.javaClass.name == "android.app.ForegroundServiceStartNotAllowedException"
            ) {
                LogUtil.e(AppConfig.TAG, "LauncherManager: Foreground service start not allowed", e)
                throw IllegalStateException(e.message ?: e.javaClass.simpleName, e)
            }
            throw e
        }
    }
}
