package pro.depworks.frostmost.service

import android.app.Notification
import android.app.Service
import libv2ray.CoreController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.handler.MmkvManager
import pro.depworks.frostmost.handler.NotificationManager
import pro.depworks.frostmost.handler.TrafficTotals
import java.util.Locale

/** The speed of a running service, in the language of the app and not in the one of the process. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ru")
class SpeedNotificationTest : ServiceTestCase() {
    private val processLocale = Locale.getDefault()

    @Before
    fun anotherSystemLanguage() = Locale.setDefault(Locale.ENGLISH)

    @After
    fun restoreLanguage() = Locale.setDefault(processLocale)

    @Test
    fun aDirectionIsTheSumOfProxyAndDirectPerSecond() {
        val service = create(CoreProxyOnlyService::class.java)
        val totals = TrafficTotals(proxyUp = 2048, proxyDown = 4096, directUp = 1024, directDown = 2048)
        assertEquals("↓ 2,0\u00A0КБ/с  ↑ 1,0\u00A0КБ/с", NotificationManager.speedLine(service, totals, seconds = 3.0))
        assertEquals("↓ 0,0\u00A0Б/с  ↑ 0,0\u00A0Б/с", NotificationManager.speedLine(service, TrafficTotals(0, 0, 0, 0), seconds = 3.0))
    }

    @Test
    fun theNotificationShowsStateServerAndOneSpeedLine() {
        MmkvManager.encodeSettings(AppConfig.PREF_SPEED_ENABLED, true)
        CoreController.stats = "proxy,downlink,40000000;direct,uplink,9000000;block,downlink,900000000000"
        val service = create(CoreProxyOnlyService::class.java)
        service.command()
        awaitUntil("no speed is shown") { "↓" in service.shown(Notification.EXTRA_TEXT) }

        val line = service.shown(Notification.EXTRA_TEXT)
        assertTrue(line, Regex("↓ \\d+,\\d\u00A0МБ/с  ↑ \\d+,\\d\u00A0МБ/с").matches(line))
        assertEquals(line, service.shown(Notification.EXTRA_BIG_TEXT))
        assertEquals("Test", service.shown(Notification.EXTRA_SUB_TEXT))
    }

    /** The loop posts through the notification manager, the start through startForeground. */
    private fun Service.shown(extra: String): String {
        val manager = getSystemService(Service.NOTIFICATION_SERVICE) as android.app.NotificationManager
        return shadowOf(manager).allNotifications.lastOrNull()?.extras?.getCharSequence(extra)?.toString().orEmpty()
    }
}
