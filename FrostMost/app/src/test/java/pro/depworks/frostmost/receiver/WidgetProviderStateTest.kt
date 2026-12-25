package pro.depworks.frostmost.receiver

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.AppConfig

class WidgetProviderStateTest {
    @Test
    fun runningMessagesTurnTheWidgetOn() {
        assertEquals(true, WidgetProvider.runningStateFor(AppConfig.MSG_STATE_RUNNING))
        assertEquals(true, WidgetProvider.runningStateFor(AppConfig.MSG_STATE_START_SUCCESS))
    }

    @Test
    fun stoppedMessagesTurnTheWidgetOff() {
        assertEquals(false, WidgetProvider.runningStateFor(AppConfig.MSG_STATE_NOT_RUNNING))
        assertEquals(false, WidgetProvider.runningStateFor(AppConfig.MSG_STATE_START_FAILURE))
        assertEquals(false, WidgetProvider.runningStateFor(AppConfig.MSG_STATE_STOP_SUCCESS))
        assertEquals(false, WidgetProvider.runningStateFor(AppConfig.MSG_STATE_LOST))
    }

    @Test
    fun aReloadLeavesTheWidgetAsItIs() {
        assertNull(WidgetProvider.runningStateFor(AppConfig.MSG_STATE_RELOADING))
        assertNull(WidgetProvider.runningStateFor(AppConfig.MSG_STATE_RELOADED))
    }

    @Test
    fun testAndDelayMessagesSayNothingAboutTheRunState() {
        assertNull(WidgetProvider.runningStateFor(AppConfig.MSG_MEASURE_CONFIG_SUCCESS))
        assertNull(WidgetProvider.runningStateFor(AppConfig.MSG_MEASURE_CONFIG_NOTIFY))
        assertNull(WidgetProvider.runningStateFor(AppConfig.MSG_MEASURE_DELAY_RESULT))
        assertNull(WidgetProvider.runningStateFor(0))
    }
}
