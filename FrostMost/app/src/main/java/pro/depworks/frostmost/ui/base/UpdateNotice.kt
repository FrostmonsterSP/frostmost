package pro.depworks.frostmost.ui.base

import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.handler.AppUpdateCheck

/**
 * The short message after an update the user asked for, or null when there is nothing to say. [subscriptions] is null
 * where the screen shows their result itself. A release that was found has a window of its own.
 */
internal fun updateNotice(
    subscriptions: SubscriptionUpdateResult?,
    app: AppUpdateCheck,
    text: (id: Int, args: Array<Any>) -> String,
): String? = listOfNotNull(
    subscriptions?.let { subscriptionLine(it, text) },
    when (app) {
        AppUpdateCheck.LATEST -> text(R.string.update_notice_app_latest, emptyArray())
        AppUpdateCheck.FAILED -> text(R.string.update_notice_app_failed, emptyArray())
        AppUpdateCheck.FOUND, AppUpdateCheck.OFF -> null
    },
).joinToString("\n").ifEmpty { null }

/** Skipped subscriptions are not mentioned: the user has turned them off. */
private fun subscriptionLine(result: SubscriptionUpdateResult, text: (id: Int, args: Array<Any>) -> String): String {
    val asked = result.successCount + result.failureCount
    return when {
        asked == 0 -> text(R.string.title_update_subscription_no_subscription, emptyArray())
        result.failureCount == 0 ->
            text(if (asked == 1) R.string.update_notice_one_done else R.string.update_notice_all_done, emptyArray())
        result.successCount == 0 ->
            text(if (asked == 1) R.string.update_notice_one_failed else R.string.update_notice_all_failed, emptyArray())
        else -> text(R.string.update_notice_some_done, arrayOf(result.successCount, asked))
    }
}
