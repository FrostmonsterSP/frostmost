package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.dto.OutboundTrafficStat
import java.util.Locale

class SpeedNotificationLineTest {
    private val units = arrayOf("Б", "КБ", "МБ")

    @Test
    fun totalsSeparateDirectAndSkipBlocked() {
        val stats = listOf(
            OutboundTrafficStat("proxy", AppConfig.UPLINK, 1),
            OutboundTrafficStat("proxy-2", AppConfig.UPLINK, 2),
            OutboundTrafficStat(AppConfig.TAG_DIRECT, AppConfig.DOWNLINK, 4),
            OutboundTrafficStat(AppConfig.TAG_BLOCKED, AppConfig.DOWNLINK, 8),
        )
        assertEquals(TrafficTotals(proxyUp = 3, proxyDown = 0, directUp = 0, directDown = 4), NotificationManager.trafficTotals(stats))
        assertEquals(TrafficTotals(0, 0, 0, 0), NotificationManager.trafficTotals(emptyList()))
    }

    @Test
    fun amountUsesTheGivenLocaleAndUnits() {
        assertEquals("1,2\u00A0МБ", NotificationManager.speedAmount(1_258_291, units, Locale.forLanguageTag("ru")))
        assertEquals("1.2\u00A0MB", NotificationManager.speedAmount(1_258_291, arrayOf("B", "KB", "MB"), Locale.ENGLISH))
        assertEquals("0,0\u00A0Б", NotificationManager.speedAmount(0, units, Locale.forLanguageTag("ru")))
    }
}
