package pro.depworks.frostmost.helper

import android.content.Context
import android.content.Intent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockConstruction
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import pro.depworks.frostmost.AppConfig

class MessageHelperWidgetTest {
    private fun actionsSentFor(what: Int): List<String> {
        val actions = mutableListOf<String>()
        val context = mock<Context>()
        mockConstruction(Intent::class.java) { _, construction ->
            actions += construction.arguments().single() as String
        }.use {
            MessageHelper.sendMsg2UI(context, what, "")
            verify(context, times(actions.size)).sendBroadcast(any())
        }
        return actions
    }

    @Test
    fun runStateReachesTheUiAndTheWidget() {
        assertEquals(
            listOf(AppConfig.BROADCAST_ACTION_ACTIVITY, AppConfig.BROADCAST_ACTION_WIDGET_STATE),
            actionsSentFor(AppConfig.MSG_STATE_START_SUCCESS),
        )
        assertEquals(
            listOf(AppConfig.BROADCAST_ACTION_ACTIVITY, AppConfig.BROADCAST_ACTION_WIDGET_STATE),
            actionsSentFor(AppConfig.MSG_STATE_STOP_SUCCESS),
        )
    }

    @Test
    fun testResultsDoNotWakeTheWidgetProcess() {
        assertEquals(listOf(AppConfig.BROADCAST_ACTION_ACTIVITY), actionsSentFor(AppConfig.MSG_MEASURE_CONFIG_SUCCESS))
        assertEquals(listOf(AppConfig.BROADCAST_ACTION_ACTIVITY), actionsSentFor(AppConfig.MSG_MEASURE_CONFIG_NOTIFY))
        assertEquals(listOf(AppConfig.BROADCAST_ACTION_ACTIVITY), actionsSentFor(AppConfig.MSG_MEASURE_DELAY_RESULT))
    }
}
