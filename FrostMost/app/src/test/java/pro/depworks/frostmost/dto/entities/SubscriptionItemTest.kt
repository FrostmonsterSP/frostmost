package pro.depworks.frostmost.dto.entities

import pro.depworks.frostmost.util.JsonUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SubscriptionItemTest {
    @Test
    fun newSubscriptionUsesTwoHours() {
        assertEquals(120L, SubscriptionItem().updateInterval)
        assertEquals(true, SubscriptionItem().autoUpdate)
    }

    @Test
    fun storedOptOutRemainsDisabled() {
        val subscription = JsonUtil.fromJsonSafe(
            """{"autoUpdate":false,"updateInterval":240}""",
            SubscriptionItem::class.java,
        )
        assertEquals(false, subscription?.autoUpdate)
        assertEquals(240L, subscription?.updateInterval)
    }

    @Test
    fun missingIntervalAndModeUseNewDefaults() {
        val subscription = JsonUtil.fromJsonSafe(
            """{"remarks":"Existing subscription"}""",
            SubscriptionItem::class.java,
        )
        assertEquals(true, subscription?.autoUpdate)
        assertEquals(120L, subscription?.updateInterval)
    }

    @Test
    fun storedIntervalTakesPrecedenceOverTheNewDefault() {
        val subscription = JsonUtil.fromJsonSafe(
            """{"autoUpdate":true,"updateInterval":1440}""",
            SubscriptionItem::class.java,
        )

        assertEquals(1440L, subscription?.updateInterval)
    }
}
