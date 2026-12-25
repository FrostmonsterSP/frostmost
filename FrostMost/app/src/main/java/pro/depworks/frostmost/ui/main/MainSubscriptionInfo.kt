package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import pro.depworks.frostmost.extension.trafficParts
import pro.depworks.frostmost.handler.SubscriptionInfoParser
import pro.depworks.frostmost.util.Utils
import java.time.Instant
import java.time.ZoneId

private const val MILLIS_PER_SECOND = 1000L
private const val EXPIRY_DATE_PATTERN = "yyyy-MM-dd"
private const val NO_EXPIRY_SYMBOL = "\u221E"
private const val CARD_ALPHA = 0.97f

/** Locale-neutral values the subscription information box renders. */
internal data class SubscriptionInfoUiModel(
    val title: String?,
    val usedBytes: Long,
    /** Traffic quota in bytes; 0 means unlimited. */
    val totalBytes: Long,
    /** Used share of the quota in 0..1; null when the quota is unlimited. */
    val trafficFraction: Float?,
    /** Expiry in epoch milliseconds; null when the subscription never expires. */
    val expireMillis: Long?,
    val expired: Boolean,
    val supportUrl: String?,
    val webPageUrl: String?,
) {
    /** What is left of the quota; an overuse leaves nothing. It has no meaning without a quota. */
    val remainingBytes: Long get() = (totalBytes - usedBytes).coerceAtLeast(0L)

    val trafficLow: Boolean get() = trafficFraction != null && trafficFraction >= TRAFFIC_WARNING_FRACTION

    companion object {
        const val TRAFFIC_WARNING_FRACTION = 0.9f
    }
}

/** An amount of traffic in the units of the language of the interface. */
@Composable
internal fun trafficAmount(bytes: Long): String {
    val (size, unit) = bytes.trafficParts()
    val locale = LocalConfiguration.current.locales[0]
    return String.format(locale, "%.1f\u00A0%s", size, stringArrayResource(R.array.traffic_units)[unit])
}

internal fun buildSubscriptionInfoUiModel(
    info: SubscriptionUsageInfo,
    nowMillis: Long,
): SubscriptionInfoUiModel {
    val unlimited = info.total <= 0L
    val expireMillis = info.expire.takeIf { it > 0L }?.let { it * MILLIS_PER_SECOND }
    return SubscriptionInfoUiModel(
        title = info.title,
        usedBytes = info.used,
        totalBytes = if (unlimited) 0L else info.total,
        trafficFraction = if (unlimited) null else (info.used.toDouble() / info.total).toFloat().coerceIn(0f, 1f),
        expireMillis = expireMillis,
        expired = expireMillis != null && expireMillis <= nowMillis,
        supportUrl = info.supportUrl,
        webPageUrl = info.webPageUrl,
    )
}

/**
 * How much of the subscription's own paid period is left, for the card's expiry bar; null means no bar.
 *
 * A panel publishes only the end date, never the start date, so the period is reconstructed from the
 * date the panel renews on rather than invented:
 *
 *  - [subscriptionPeriodStart] is the 2nd of the current month, or the 2nd of the previous one when
 *    today is still before the 2nd;
 *  - the period is simply the difference between that anchor and the end date;
 *  - the bar is `remaining / period`, so a fresh period reads nearly full and its last day reads empty.
 *
 * With a fixed 30-day window the bar was pinned at 1.0 for every subscription longer than a month —
 * which, for a paid month or a year, is all of them.
 *
 *  - null when [expireMillis] is null — the subscription never expires, so there is nothing to fill;
 *  - 0f when [expired] or the end date is already behind [nowMillis] — an empty rail reads as
 *    "nothing left" and matches the "expired on …" line next to it;
 *  - otherwise `remaining / period`, clamped into 0..1 so round-off between the two clocks cannot
 *    push the rail past its ends.
 */
internal fun subscriptionExpiryProgress(
    expireMillis: Long?,
    expired: Boolean,
    nowMillis: Long,
): Float? {
    if (expireMillis == null) return null
    if (expired) return 0f
    val remainingMillis = expireMillis - nowMillis
    if (remainingMillis <= 0L) return 0f
    // Positive by construction: remainingMillis > 0 means the end date is ahead of now, and the
    // anchor is never later than now, so the period is always longer than what is left of it.
    val periodMillis = expireMillis - subscriptionPeriodStart(nowMillis)
    return (remainingMillis.toDouble() / periodMillis).toFloat().coerceIn(0f, 1f)
}

/**
 * Start of the current billing period: the 2nd of the month of [nowMillis], or the 2nd of the
 * previous month when [nowMillis] is still before the 2nd.
 *
 * Read in the device's time zone, because the date line under the bar is formatted the same way; a
 * UTC anchor would move the period by a day for users east of Greenwich.
 */
internal fun subscriptionPeriodStart(nowMillis: Long): Long {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val anchorMonth = if (today.dayOfMonth >= RENEWAL_DAY) today.withDayOfMonth(RENEWAL_DAY)
    else today.minusMonths(1).withDayOfMonth(RENEWAL_DAY)
    return anchorMonth.atStartOfDay(zone).toInstant().toEpochMilli()
}

/** Day of the month subscription panels renew on. */
private const val RENEWAL_DAY = 2

/**
 * Fixed box on top of a subscription group showing the account information published by the
 * subscription panel: traffic, expiry date and shortcuts (support link, panel page, update).
 */
