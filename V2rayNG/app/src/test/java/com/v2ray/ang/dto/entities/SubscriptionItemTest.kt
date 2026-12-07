package com.v2ray.ang.dto.entities

import com.v2ray.ang.util.JsonUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SubscriptionItemTest {
    @Test
    fun newSubscriptionUsesTwoHours() {
        assertEquals(120L, SubscriptionItem().updateInterval)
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
