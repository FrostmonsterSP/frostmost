package pro.depworks.frostmost.handler

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.CoreServiceManager
import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.dto.OutboundTrafficStat
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.enums.NotificationChannelType
import pro.depworks.frostmost.enums.VpnNotificationState
import pro.depworks.frostmost.extension.delay
import pro.depworks.frostmost.extension.trafficParts
import pro.depworks.frostmost.helper.NotificationHelper
import pro.depworks.frostmost.ui.main.MainActivity
import pro.depworks.frostmost.ui.shortcut.ScStartActivity
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/** The bytes the core counted since the last question. Blocked traffic is in none of them. */
internal data class TrafficTotals(val proxyUp: Long, val proxyDown: Long, val directUp: Long, val directDown: Long)

object NotificationManager {
    private const val NOTIFICATION_ID = 1
    private const val NOTIFICATION_PENDING_INTENT_CONTENT = 0
    private const val NOTIFICATION_PENDING_INTENT_STOP_V2RAY = 1
    private const val NOTIFICATION_PENDING_INTENT_RESTART_V2RAY = 2
    private const val NOTIFICATION_PENDING_INTENT_TURN_ON = 3
    private const val NOTIFICATION_ICON_THRESHOLD = 3000
    private const val QUERY_INTERVAL_MS = 3000L

    private var lastQueryTime = 0L
    private var mBuilder: NotificationCompat.Builder? = null

    /** The server of [mBuilder]; the speed text takes its place while there is traffic. */
    private var serverName: String? = null
    private var speedNotificationJob: Job? = null

    // Owns the speed loop. Start runs on the reload thread as well as on the main thread
    // (ACTION_SCREEN_ON), so the job is checked and replaced under speedLock: without it two
    // loops could poll the core at once.
    private val speedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val speedLock = Any()
    private var mNotificationManager: NotificationManager? = null

    /**
     * Starts the speed notification.
     * @param currentConfig The current profile configuration.
     */
    fun startSpeedNotification() {
        if (MmkvManager.decodeSettingsBool(AppConfig.PREF_SPEED_ENABLED) != true) return
        synchronized(speedLock) {
            if (speedNotificationJob != null || CoreServiceManager.isRunning() == false) return
            // A core reload after a network handover, or a start from boot or always-on VPN, also
            // calls this while the screen is off; ACTION_SCREEN_ON starts the loop when it is needed.
            if (!shouldRunSpeedLoop(isScreenInteractive())) {
                LogUtil.i(AppConfig.TAG, "NotificationManager: speed loop not started, screen is off")
                return
            }

            LogUtil.i(AppConfig.TAG, "NotificationManager: speed loop started")
            var lastZeroSpeed = false

            speedNotificationJob = speedScope.launch {
                while (isActive) {
                    lastZeroSpeed = updateSpeedNotificationOnce(lastZeroSpeed)
                    delay(QUERY_INTERVAL_MS)
                }
            }
        }
    }

    /**
     * The speed loop polls the core and reposts the notification every [QUERY_INTERVAL_MS],
     * so it runs only while the screen is on. When the screen state is unknown the loop runs,
     * as it did before this check.
     */
    internal fun shouldRunSpeedLoop(interactive: Boolean?): Boolean = interactive != false

    private fun isScreenInteractive(): Boolean? {
        val service = getService() ?: return null
        return (service.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive
    }

    /**
     * Shows the notification.
     * @param currentConfig The current profile configuration, null while it is not read yet.
     */
    fun showNotification(currentConfig: ProfileItem?, state: VpnNotificationState) {
        val service = getService() ?: return

        // Reset last query time to avoid querying stats too soon after showing the notification
        lastQueryTime = System.currentTimeMillis()

        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        val startMainIntent = Intent(service, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(service, NOTIFICATION_PENDING_INTENT_CONTENT, startMainIntent, flags)

        val stopV2RayIntent = Intent(AppConfig.BROADCAST_ACTION_SERVICE)
        stopV2RayIntent.`package` = AppConfig.ANG_PACKAGE
        stopV2RayIntent.putExtra("key", AppConfig.MSG_STATE_STOP)
        val stopV2RayPendingIntent = PendingIntent.getBroadcast(service, NOTIFICATION_PENDING_INTENT_STOP_V2RAY, stopV2RayIntent, flags)

        val restartV2RayIntent = Intent(AppConfig.BROADCAST_ACTION_SERVICE)
        restartV2RayIntent.`package` = AppConfig.ANG_PACKAGE
        restartV2RayIntent.putExtra("key", AppConfig.MSG_STATE_RESTART)
        val restartV2RayPendingIntent = PendingIntent.getBroadcast(service, NOTIFICATION_PENDING_INTENT_RESTART_V2RAY, restartV2RayIntent, flags)

        val channelId =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                createNotificationChannel()
            } else {
                // If earlier version channel ID is not used
                // https://developer.android.com/reference/android/support/v4/app/NotificationCompat.Builder.html#NotificationCompat.Builder(android.content.Context)
                ""
            }

        serverName = currentConfig?.remarks
        mBuilder = NotificationCompat.Builder(service, channelId)
            .setSmallIcon(R.drawable.ic_stat_name)
            .setContentTitle(service.getString(state.titleRes))
            .setContentText(serverName)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                R.drawable.ic_delete_24dp,
                service.getString(R.string.notification_action_disconnect),
                stopV2RayPendingIntent
            )
            .apply {
                if (state == VpnNotificationState.RECOVERING) return@apply
                addAction(
                    R.drawable.ic_restore_24dp,
                    service.getString(R.string.notification_action_reconnect),
                    restartV2RayPendingIntent
                )
            }

        //mBuilder?.setDefaults(NotificationCompat.FLAG_ONLY_ALERT_ONCE)

        service.startForeground(NOTIFICATION_ID, mBuilder?.build())
    }

    /**
     * Fulfills or refreshes the foreground-service contract before a start command can
     * return early. A duplicate startForegroundService call still requires the service
     * to enter foreground state promptly, even when the core is already running.
     */
    fun ensureForeground() {
        val service = getService() ?: return
        val notification = mBuilder?.build()
        if (notification == null) showNotification(null, VpnNotificationState.CONNECTING) else service.startForeground(NOTIFICATION_ID, notification)
    }

    /**
     * Tells that the VPN went down by itself. Unlike the notification of the service it outlives it.
     * It says where the traffic goes now only when Android answers that question.
     */
    fun showLost(service: Service, reason: LostReason) {
        val cause = service.getString(
            when (reason) {
                LostReason.RELOAD_FAILED -> R.string.notification_vpn_lost_reload
                LostReason.REVOKED -> R.string.notification_vpn_lost_revoked
            }
        )
        val blocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) (service as? VpnService)?.isLockdownEnabled else null
        val consequence = blocked?.let {
            service.getString(if (it) R.string.notification_vpn_lost_blocked else R.string.notification_vpn_lost_direct)
        }
        val text = listOfNotNull(cause, consequence).joinToString(" ")

        // Without the permission the shortcut could only fail; the app asks for it.
        val needsApp = service is VpnService && VpnService.prepare(service) != null
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val openApp = PendingIntent.getActivity(
            service, NOTIFICATION_PENDING_INTENT_CONTENT, Intent(service, MainActivity::class.java), flags
        )
        val turnOn = if (needsApp) openApp else PendingIntent.getActivity(
            service, NOTIFICATION_PENDING_INTENT_TURN_ON, Intent(service, ScStartActivity::class.java), flags
        )
        NotificationHelper.notify(
            channelType = NotificationChannelType.VPN_LOST,
            context = service,
            title = service.getString(R.string.notification_vpn_lost_title),
            content = text,
        ) {
            setStyle(NotificationCompat.BigTextStyle().bigText(text))
            setContentIntent(openApp)
            setAutoCancel(true)
            addAction(R.drawable.ic_play_24dp, service.getString(R.string.home_power_on), turnOn)
        }
    }

    /** The VPN is up again, however it was started. */
    fun cancelLost(service: Service) = NotificationHelper.cancel(NotificationChannelType.VPN_LOST, service)

    /**
     * Cancels the notification.
     */
    fun cancelNotification() {
        val service = getService() ?: return
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)

        mBuilder = null
        serverName = null
        synchronized(speedLock) {
            speedNotificationJob?.cancel()
            speedNotificationJob = null
        }
        mNotificationManager = null
    }

    /**
     * Stops the speed notification.
     */
    fun stopSpeedNotification() {
        val stopped = synchronized(speedLock) {
            speedNotificationJob?.also {
                it.cancel()
                speedNotificationJob = null
            }
        }
        if (stopped != null) {
            LogUtil.i(AppConfig.TAG, "NotificationManager: speed loop stopped")
            updateNotification("", 0, 0)
        }
    }

    /**
     * Creates a notification channel for Android O and above.
     * @return The channel ID.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotificationChannel(): String {
        val channelId = AppConfig.RAY_NG_CHANNEL_ID
        val service = getService() ?: return channelId
        NotificationHelper.ensureNotificationChannel(
            context = service,
            channelId = channelId,
            channelNameRes = R.string.notification_channel_service,
            // Foreground-service notifications must remain visible; LOW is silent but valid.
            importance = NotificationManager.IMPORTANCE_LOW,
        ) {
            lightColor = Color.DKGRAY
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        return channelId
    }

    /**
     * Updates the notification with the given content text and traffic data. The server moves to the
     * line of the app name while the speed is shown and comes back when it is not.
     * @param contentText The content text, empty for none.
     * @param proxyTraffic The proxy traffic.
     * @param directTraffic The direct traffic.
     */
    private fun updateNotification(contentText: String?, proxyTraffic: Long, directTraffic: Long) {
        if (mBuilder != null) {
            if (proxyTraffic < NOTIFICATION_ICON_THRESHOLD && directTraffic < NOTIFICATION_ICON_THRESHOLD) {
                mBuilder?.setSmallIcon(R.drawable.ic_stat_name)
            } else if (proxyTraffic > directTraffic) {
                mBuilder?.setSmallIcon(R.drawable.ic_stat_proxy)
            } else {
                mBuilder?.setSmallIcon(R.drawable.ic_stat_direct)
            }
            val shown = contentText.takeUnless { it.isNullOrEmpty() }
            mBuilder?.setSubText(serverName.takeIf { shown != null })
            mBuilder?.setStyle(NotificationCompat.BigTextStyle().bigText(shown ?: serverName))
            mBuilder?.setContentText(shown ?: serverName)
            getNotificationManager()?.notify(NOTIFICATION_ID, mBuilder?.build())
        }
    }

    /**
     * Gets the notification manager.
     * @return The notification manager.
     */
    private fun getNotificationManager(): NotificationManager? {
        if (mNotificationManager == null) {
            val service = getService() ?: return null
            mNotificationManager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        }
        return mNotificationManager
    }

    /** Every outbound that is neither direct nor blocked is a proxy, whatever tag a subscription gave it. */
    internal fun trafficTotals(stats: List<OutboundTrafficStat>): TrafficTotals {
        fun sum(direction: String, ofTag: (String) -> Boolean) =
            stats.filter { it.direction == direction && ofTag(it.tag) }.sumOf { it.value }

        val direct = { tag: String -> tag == AppConfig.TAG_DIRECT }
        val proxy = { tag: String -> tag != AppConfig.TAG_DIRECT && tag != AppConfig.TAG_BLOCKED }
        return TrafficTotals(
            proxyUp = sum(AppConfig.UPLINK, proxy),
            proxyDown = sum(AppConfig.DOWNLINK, proxy),
            directUp = sum(AppConfig.UPLINK, direct),
            directDown = sum(AppConfig.DOWNLINK, direct),
        )
    }

    internal fun speedAmount(bytesPerSecond: Long, units: Array<String>, locale: Locale): String {
        val (size, unit) = bytesPerSecond.trafficParts()
        return String.format(locale, "%.1f\u00A0%s", size, units[unit])
    }

    /**
     * The speed of everything that goes through the core. The language is the one of [context]: the default
     * locale of the daemon process stays the one of the system when the app has its own.
     */
    internal fun speedLine(context: Context, totals: TrafficTotals, seconds: Double): String {
        val units = context.resources.getStringArray(R.array.traffic_units)
        val locale = context.resources.configuration.locales[0]
        fun perSecond(bytes: Long) = speedAmount((bytes / seconds).toLong(), units, locale)
        return context.getString(
            R.string.notification_speed_line,
            perSecond(totals.proxyDown + totals.directDown),
            perSecond(totals.proxyUp + totals.directUp),
        )
    }

    /**
     * Updates the speed notification once.
     * Queries traffic stats and shows their speed; proxy and direct stay apart only for the icon.
     * @param lastZeroSpeed The previous zero speed state.
     * @return The current zero speed state.
     */
    private fun updateSpeedNotificationOnce(lastZeroSpeed: Boolean): Boolean {
        val queryTime = System.currentTimeMillis()
        val sinceLastQueryIn = (queryTime - lastQueryTime)

        // If the query interval is too short, skip this round to avoid excessive CPU usage
        if (sinceLastQueryIn < QUERY_INTERVAL_MS) {
            LogUtil.w(AppConfig.TAG, "Query interval too short: ${sinceLastQueryIn}ms, skipping")
            lastQueryTime = queryTime
            return lastZeroSpeed
        }
        val sinceLastQueryInSeconds = sinceLastQueryIn / 1000.0

        val totals = trafficTotals(CoreServiceManager.queryAllOutboundTrafficStats())
        val proxyTotal = totals.proxyUp + totals.proxyDown
        val directTotal = totals.directUp + totals.directDown
        val zeroSpeed = proxyTotal + directTotal == 0L
        if (!zeroSpeed || !lastZeroSpeed) {
            val line = getService()?.let { speedLine(it, totals, sinceLastQueryInSeconds) }
            updateNotification(line, proxyTotal, directTotal)
        }
        lastQueryTime = queryTime
        return zeroSpeed
    }

    /**
     * Gets the service instance.
     * @return The service instance.
     */
    private fun getService(): Service? {
        return CoreServiceManager.serviceControl?.get()?.getService()
    }
}
