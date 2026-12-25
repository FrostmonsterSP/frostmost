package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import pro.depworks.frostmost.extension.toTrafficString
import pro.depworks.frostmost.extension.trafficParts
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MainSubscriptionInfoTest {
    private val now = 1_000_000_000_000L // ms

    @Test
    fun limitedTrafficComputesFraction() {
        val model = buildSubscriptionInfoUiModel(SubscriptionUsageInfo(upload = 100, download = 300, total = 1000), now)
        assertEquals(400, model.usedBytes)
        assertEquals(0.4f, model.trafficFraction!!, 0.0001f)
        assertFalse(model.trafficLow)
    }

    @Test
    fun unlimitedTrafficHasNoFraction() {
        val model = buildSubscriptionInfoUiModel(SubscriptionUsageInfo(download = 5), now)
        assertEquals(0L, model.totalBytes)
        assertNull(model.trafficFraction)
        assertFalse(model.trafficLow)
    }

    @Test
    fun overUsageIsClampedAndFlaggedLow() {
        val model = buildSubscriptionInfoUiModel(SubscriptionUsageInfo(download = 2000, total = 1000), now)
        assertEquals(1f, model.trafficFraction!!, 0.0001f)
        assertTrue(model.trafficLow)
        assertEquals(0L, model.remainingBytes)
    }

    @Test
    fun theCardCountsWhatIsLeft() {
        val model = buildSubscriptionInfoUiModel(SubscriptionUsageInfo(upload = 100, download = 300, total = 1000), now)
        assertEquals(600L, model.remainingBytes)
    }

    @Test
    fun unitsAreCountedAsBeforeWhateverTheirNames() {
        assertEquals(0.0 to 0, 0L.trafficParts())
        assertEquals(1.0 to 2, (1024L * 1024).trafficParts())
        assertEquals(100.0 to 3, (100L * 1024 * 1024 * 1024).trafficParts())
        assertEquals("1.0 MB", (1024L * 1024).toTrafficString().replace(',', '.'))
        // Nothing is larger than the last unit.
        assertEquals(5, Long.MAX_VALUE.trafficParts().second)
    }

    @Test
    fun expiryIsConvertedToMillisAndFlaggedWhenPast() {
        val future = buildSubscriptionInfoUiModel(SubscriptionUsageInfo(expire = now / 1000 + 60), now)
        assertEquals(now + 60_000, future.expireMillis)
        assertFalse(future.expired)
        assertTrue(buildSubscriptionInfoUiModel(SubscriptionUsageInfo(expire = now / 1000 - 1), now).expired)
    }

    @Test
    fun zeroExpireMeansNeverExpires() {
        val model = buildSubscriptionInfoUiModel(SubscriptionUsageInfo(expire = 0), now)
        assertNull(model.expireMillis)
        assertFalse(model.expired)
    }
}
