package pro.depworks.frostmost.ui.main

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The card's expiry rail.
 *
 * The denominator is the subscription's own period, reconstructed from the day panels renew on: the
 * 2nd of the current month, or of the previous one when today is still before the 2nd. Every case is
 * expressed against that anchor, because the panel never publishes a start date.
 */
class SubscriptionExpiryProgressTest {
    private val zone: ZoneId = ZoneId.systemDefault()
    private val day = 24L * 60L * 60L * 1000L

    /** Noon on a given date: far enough from either midnight that a zone shift cannot pick the other day. */
    private fun noon(year: Int, month: Int, dayOfMonth: Int): Long =
        LocalDateTime.of(year, month, dayOfMonth, 12, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun instant(year: Int, month: Int, dayOfMonth: Int): Long =
        LocalDate.of(year, month, dayOfMonth).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun noExpiryDateHasNoBar() {
        assertNull(subscriptionExpiryProgress(expireMillis = null, expired = false, nowMillis = noon(2026, 11, 8)))
    }

    /** The fallback in the card is `?: 0f`, so null must stay reserved for "there is no end date". */
    @Test
    fun aMissingEndDateIsTheOnlyCaseWithoutARail() {
        assertNull(subscriptionExpiryProgress(null, expired = false, nowMillis = noon(2026, 11, 8)))
        assertNull(subscriptionExpiryProgress(null, expired = true, nowMillis = noon(2026, 11, 8)))
    }

    @Test
    fun expiredDrawsAnEmptyRail() {
        val now = noon(2026, 11, 8)
        assertEquals(0f, subscriptionExpiryProgress(now - day, expired = true, nowMillis = now)!!, 0.0001f)
        // Flagged expired but with an end date still ahead (clock skew between panel and device):
        // the flag wins, so the rail matches the "expired on …" line shown beside it.
        assertEquals(0f, subscriptionExpiryProgress(now + 10 * day, expired = true, nowMillis = now)!!, 0.0001f)
    }

    @Test
    fun endDateBehindNowIsEmptyEvenWithoutTheFlag() {
        val now = noon(2026, 11, 8)
        assertEquals(0f, subscriptionExpiryProgress(now - 1, expired = false, nowMillis = now)!!, 0.0001f)
        assertEquals(0f, subscriptionExpiryProgress(now, expired = false, nowMillis = now)!!, 0.0001f)
    }

    /**
     * The case that pinned the old bar at 1.0: two months paid, on a date well past the moment the
     * period started. The share is the remaining part of the anchor-to-end period, nothing else.
     */
    @Test
    fun aTwoMonthPeriodShowsItsRealShare() {
        // Today is the 8th, so the period starts on the 2nd of this month.
        val now = noon(2026, 11, 8)
        val start = instant(2026, 11, 2)
        val expire = instant(2027, 1, 2)
        val expected = ((expire - now).toDouble() / (expire - start)).toFloat()

        assertEquals(expected, subscriptionExpiryProgress(expire, expired = false, nowMillis = now)!!, 0.0001f)
        // Roughly 55 of 61 days, so the rail is high but visibly short of full.
        assertTrue(expected in 0.80f..0.95f, "unexpected share $expected")
    }

    @Test
    fun beforeTheRenewalDayThePeriodStartsLastMonth() {
        // The 1st is before the 2nd, so the anchor is the 2nd of the previous month.
        val now = noon(2026, 11, 1)
        assertEquals(instant(2026, 10, 2), subscriptionPeriodStart(now))
    }

    @Test
    fun onOrAfterTheRenewalDayThePeriodStartsThisMonth() {
        assertEquals(instant(2026, 11, 2), subscriptionPeriodStart(noon(2026, 11, 2)))
        assertEquals(instant(2026, 11, 2), subscriptionPeriodStart(noon(2026, 11, 30)))
    }

    @Test
    fun anHourIntoThePeriodReadsAlmostFull() {
        // The period has only just begun, so the rail is at the top but not past it.
        val now = instant(2026, 11, 2) + 60L * 60L * 1000L
        val expire = instant(2026, 12, 2)

        val share = subscriptionExpiryProgress(expire, expired = false, nowMillis = now)!!
        assertTrue(share in 0.99f..1f, "an hour into the period should read almost full, was $share")
    }

    @Test
    fun anEndDateShortlyAfterTheAnchorShowsItsRealShare() {
        // Anchor 2 Nov, end 5 Nov: three days of period, one and a half left at noon on the 3rd.
        val now = noon(2026, 11, 3)
        val expire = instant(2026, 11, 5)

        assertEquals(0.5f, subscriptionExpiryProgress(expire, expired = false, nowMillis = now)!!, 0.0001f)
    }

    @Test
    fun theLastDayOfAPeriodIsNearlyEmpty() {
        val now = instant(2027, 1, 1) + 12L * 60L * 60L * 1000L
        val expire = instant(2027, 1, 2)

        val share = subscriptionExpiryProgress(expire, expired = false, nowMillis = now)!!
        assertTrue(share in 0f..0.03f, "last day should read nearly empty, was $share")
    }

    @Test
    fun fractionNeverLeavesTheUnitRange() {
        val now = noon(2026, 11, 8)
        val probes = listOf(
            Long.MIN_VALUE, now - 400 * day, now - day, now, now + 1,
            now + day, now + 30 * day, now + 365 * day, Long.MAX_VALUE,
        )
        probes.forEach { expire ->
            listOf(true, false).forEach { expired ->
                val fraction = subscriptionExpiryProgress(expire, expired, now)
                assertTrue(fraction != null, "a date always yields a rail: $expire/$expired")
                assertTrue(fraction!! in 0f..1f, "fraction $fraction out of range for $expire/$expired")
                assertTrue(!fraction.isNaN(), "fraction is NaN for $expire/$expired")
            }
        }
    }
}
