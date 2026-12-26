package pro.depworks.frostmost.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.CoreServiceManager
import pro.depworks.frostmost.core.LauncherManager
import pro.depworks.frostmost.handler.AppLocaleManager
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.Utils
import java.lang.ref.SoftReference

class QSTileService : TileService() {

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let(AppLocaleManager::localizedContext))
    }

    private var shown = TileState.OFF

    /** The label is always the app: a server name there made the tile change its name with every switch. */
    private fun show(state: TileState) {
        shown = state
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_stat_name)
        tile.state = if (state.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val server = CoreServiceManager.getRunningServerName().takeIf { state == TileState.ON }
            tile.subtitle = server?.ifEmpty { null } ?: getString(state.textRes)
        }
        tile.updateTile()
    }

    /**
     * Refer to the official documentation for [registerReceiver](https://developer.android.com/reference/androidx/core/content/ContextCompat#registerReceiver(android.content.Context,android.content.BroadcastReceiver,android.content.IntentFilter,int):
     * `registerReceiver(Context, BroadcastReceiver, IntentFilter, int)`.
     */
    override fun onStartListening() {
        super.onStartListening()

        show(
            when {
                CoreServiceManager.isStarting -> TileState.CONNECTING
                CoreServiceManager.isRecovering -> TileState.RECOVERING
                CoreServiceManager.isRunning() -> TileState.ON
                CoreServiceManager.lastStartFailed -> TileState.FAILED
                else -> TileState.OFF
            }
        )
        mMsgReceive = ReceiveMessageHandler(this)
        val mFilter = IntentFilter(AppConfig.BROADCAST_ACTION_ACTIVITY)
        ContextCompat.registerReceiver(applicationContext, mMsgReceive, mFilter, Utils.receiverFlags())
        MessageHelper.sendMsg2Service(this, AppConfig.MSG_REGISTER_CLIENT, "")
    }

    /**
     * Called when the tile stops listening.
     */
    override fun onStopListening() {
        super.onStopListening()

        try {
            applicationContext.unregisterReceiver(mMsgReceive)
            mMsgReceive = null
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to unregister receiver", e)
        }

    }

    /**
     * Called when the tile is clicked.
     */
    override fun onClick() {
        super.onClick()
        when (qsTile.state) {
            Tile.STATE_INACTIVE -> {
                if (LauncherManager.startServiceFromToggle(this)) show(TileState.CONNECTING)
            }

            Tile.STATE_ACTIVE -> {
                LauncherManager.stopService(this)
            }
        }
    }

    private var mMsgReceive: BroadcastReceiver? = null

    private class ReceiveMessageHandler(context: QSTileService) : BroadcastReceiver() {
        var mReference: SoftReference<QSTileService> = SoftReference(context)
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val context = mReference.get() ?: return
            tileState(context.shown, intent?.getIntExtra("key", 0) ?: 0)?.let(context::show)
        }
    }
}

/** What the quick settings tile says. While it is [active], a tap stops the VPN or cancels its start. */
internal enum class TileState(val active: Boolean, @param:StringRes val textRes: Int) {
    OFF(false, R.string.home_status_disconnected),
    CONNECTING(true, R.string.home_status_connecting),
    ON(true, R.string.home_status_connected),
    RECOVERING(true, R.string.home_status_recovering),
    FAILED(false, R.string.home_status_failed),
    LOST(false, R.string.home_status_lost),
}

/**
 * The tile after the daemon sent [message], or null when nothing changes. A service that failed or was lost
 * stops afterwards; that stop must not replace the reason with a plain "off".
 */
internal fun tileState(shown: TileState, message: Int): TileState? = when (message) {
    AppConfig.MSG_STATE_RUNNING, AppConfig.MSG_STATE_START_SUCCESS, AppConfig.MSG_STATE_RELOADED -> TileState.ON
    AppConfig.MSG_STATE_RELOADING -> TileState.RECOVERING
    AppConfig.MSG_STATE_START_FAILURE -> TileState.FAILED
    AppConfig.MSG_STATE_LOST -> TileState.LOST
    AppConfig.MSG_STATE_NOT_RUNNING, AppConfig.MSG_STATE_STOP_SUCCESS ->
        TileState.OFF.takeUnless { shown == TileState.FAILED || shown == TileState.LOST }
    else -> null
}
