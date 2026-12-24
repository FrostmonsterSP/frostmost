package pro.depworks.frostmost.handler

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.CoreServiceManager
import pro.depworks.frostmost.dto.ConnectionSpeed
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.extension.delay
import pro.depworks.frostmost.extension.toSpeedString
import pro.depworks.frostmost.helper.MessageHelper
import pro.depworks.frostmost.helper.NotificationHelper
import pro.depworks.frostmost.ui.main.MainActivity
import pro.depworks.frostmost.util.LogUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

object NotificationManager {
    private const val NOTIFICATION_ID = 1
    private const val NOTIFICATION_PENDING_INTENT_CONTENT = 0
    private const val NOTIFICATION_PENDING_INTENT_STOP_V2RAY = 1
    private const val NOTIFICATION_PENDING_INTENT_RESTART_V2RAY = 2
    private const val NOTIFICATION_ICON_THRESHOLD = 3000
    private const val QUERY_INTERVAL_MS = 3000L

    private var lastQueryTime = 0L
    private var mBuilder: NotificationCompat.Builder? = null
    private var speedNotificationJob: Job? = null

    // Owns the speed loop. Start runs on the reload thread as well as on the main thread
    // (ACTION_SCREEN_ON), so the job is checked and replaced under speedLock: without it two
    // loops could poll the core at once.
    private val speedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val speedLock = Any()

    // The visible home screen asked for the speed. The core counters reset on every read, so the
    // notification and the home screen must share this one loop.
    @Volatile
    private var speedWatched = false

    // The user's "show speed" setting as the running loop read it at its start.
    @Volatile
    private var speedInNotification = false
    private var mNotificationManager: NotificationManager? = null

    /**
     * Starts the speed loop when the notification or the visible home screen needs it.
     */
    fun startSpeedNotification() {
        val inNotification = MmkvManager.decodeSettingsBool(AppConfig.PREF_SPEED_ENABLED) == true
        synchronized(speedLock) {
            if (!inNotification && !speedWatched) return
            if (speedNotificationJob != null || CoreServiceManager.isRunning() == false) return
            // A core reload after a network handover, or a start from boot or always-on VPN, also
            // calls this while the screen is off; ACTION_SCREEN_ON starts the loop when it is needed.
            if (!shouldRunSpeedLoop(isScreenInteractive(), inNotification, speedWatched)) {
                LogUtil.i(AppConfig.TAG, "NotificationManager: speed loop not started, screen is off")
                return
            }

            LogUtil.i(AppConfig.TAG, "NotificationManager: speed loop started")
            speedInNotification = inNotification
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
     * The speed loop polls the core every [QUERY_INTERVAL_MS], so it runs only while the screen is
     * on and somebody shows the speed. When the screen state is unknown the loop runs, as it did
     * before this check.
     */
    internal fun shouldRunSpeedLoop(interactive: Boolean?, inNotification: Boolean, watched: Boolean): Boolean =
        interactive != false && (inNotification || watched)

    /** The home screen became visible or hidden: starts the loop for it, or ends one nobody else needs. */
    fun setSpeedWatched(watched: Boolean) {
        synchronized(speedLock) {
            speedWatched = watched
            if (!watched && !speedInNotification) {
                speedNotificationJob?.cancel()
                speedNotificationJob = null
            }
        }
        if (watched) startSpeedNotification()
    }

    private fun isScreenInteractive(): Boolean? {
        val service = getService() ?: return null
        return (service.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive
    }

    /**
     * Shows the notification.
     * @param currentConfig The current profile configuration.
     */
    fun showNotification(currentConfig: ProfileItem?) {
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

        mBuilder = NotificationCompat.Builder(service, channelId)
            .setSmallIcon(R.drawable.ic_stat_name)
            .setContentTitle(currentConfig?.remarks ?: service.getString(R.string.app_name))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                R.drawable.ic_delete_24dp,
                service.getString(R.string.notification_action_stop_v2ray),
                stopV2RayPendingIntent
            )
            .addAction(
                R.drawable.ic_restore_24dp,
                service.getString(R.string.title_service_restart),
                restartV2RayPendingIntent
            )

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
        if (notification == null) showNotification(null) else service.startForeground(NOTIFICATION_ID, notification)
    }

    /**
     * Cancels the notification.
     */
    fun cancelNotification() {
        val service = getService() ?: return
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)

        mBuilder = null
        synchronized(speedLock) {
            speedNotificationJob?.cancel()
            speedNotificationJob = null
            speedInNotification = false
            // The home screen asks again when it hears about the next start.
            speedWatched = false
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
            if (speedInNotification) updateNotification("", 0, 0)
            speedInNotification = false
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
     * Updates the notification with the given content text and traffic data.
     * @param contentText The content text.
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
            mBuilder?.setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            mBuilder?.setContentText(contentText)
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

    /**
     * Appends the speed string to the given text.
     * @param text The text to append to.
     * @param name The name of the tag.
     * @param up The uplink speed.
     * @param down The downlink speed.
     */
    private fun appendSpeedString(text: StringBuilder, name: String?, up: Double, down: Double) {
        var n = name ?: "no tag"
        n = n.take(min(n.length, 6))
        text.append(n)
        for (i in n.length..6 step 2) {
            text.append("\t")
        }
        text.append("•  ${up.toLong().toSpeedString()}↑  ${down.toLong().toSpeedString()}↓\n")
    }

    /**
     * The sample for the home screen: all traffic that went through the core. The first read after a
     * pause covers the whole pause, which is no current speed, so it counts as zero.
     */
    internal fun speedSample(uplink: Long, downlink: Long, intervalMillis: Long, startedAt: Long): ConnectionSpeed {
        val current = intervalMillis in 1..QUERY_INTERVAL_MS * 2
        return ConnectionSpeed(
            uplinkBytesPerSecond = if (current) uplink * 1000 / intervalMillis else 0L,
            downlinkBytesPerSecond = if (current) downlink * 1000 / intervalMillis else 0L,
            startedAtElapsedMillis = startedAt,
        )
    }

    /**
     * Reads the speed once.
     * Queries traffic stats, separates proxy and direct, updates the notification when it shows the
     * speed and sends a sample to the home screen while it is visible.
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

        var proxyUplink = 0L
        var proxyDownlink = 0L
        var directUplink = 0L
        var directDownlink = 0L

        CoreServiceManager.queryAllOutboundTrafficStats().forEach { stat ->
            when {
                stat.tag == AppConfig.TAG_DIRECT -> {
                    when (stat.direction) {
                        AppConfig.UPLINK -> directUplink += stat.value
                        AppConfig.DOWNLINK -> directDownlink += stat.value
                    }
                }

                // Accumulate stats for all proxy outbounds (including custom subscription tags)
                stat.tag != AppConfig.TAG_BLOCKED -> {
                    when (stat.direction) {
                        AppConfig.UPLINK -> proxyUplink += stat.value
                        AppConfig.DOWNLINK -> proxyDownlink += stat.value
                    }
                }
            }
        }

        val proxyTotal = proxyUplink + proxyDownlink
        val directTotal = directUplink + directDownlink
        val zeroSpeed = proxyTotal + directTotal == 0L
        if (speedWatched) {
            getService()?.let { service ->
                val sample = speedSample(
                    uplink = proxyUplink + directUplink,
                    downlink = proxyDownlink + directDownlink,
                    intervalMillis = sinceLastQueryIn,
                    startedAt = CoreServiceManager.startedAtElapsedMillis,
                )
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_SPEED, sample)
            }
        }
        if (speedInNotification && (!zeroSpeed || !lastZeroSpeed)) {
            val text = StringBuilder()
            appendSpeedString(
                text, AppConfig.TAG_PROXY,
                proxyUplink / sinceLastQueryInSeconds,
                proxyDownlink / sinceLastQueryInSeconds
            )

            appendSpeedString(
                text, AppConfig.TAG_DIRECT,
                directUplink / sinceLastQueryInSeconds,
                directDownlink / sinceLastQueryInSeconds
            )
            updateNotification(text.toString(), proxyTotal, directTotal)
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
