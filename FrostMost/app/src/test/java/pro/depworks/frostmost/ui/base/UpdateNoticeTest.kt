package pro.depworks.frostmost.ui.base

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.R
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.handler.AppUpdateCheck

class UpdateNoticeTest {
    private fun notice(subscriptions: SubscriptionUpdateResult?, app: AppUpdateCheck) =
        updateNotice(subscriptions, app) { id, args -> (listOf(id) + args).joinToString(" ") }

    private fun result(done: Int, failed: Int, skipped: Int = 0) =
        SubscriptionUpdateResult(successCount = done, failureCount = failed, skipCount = skipped)

    @Test
    fun theAppIsMentionedOnlyWhenThereIsSomethingToSay() {
        assertEquals("${R.string.update_notice_app_latest}", notice(null, AppUpdateCheck.LATEST))
        assertEquals("${R.string.update_notice_app_failed}", notice(null, AppUpdateCheck.FAILED))
        assertNull(notice(null, AppUpdateCheck.FOUND))
        assertNull(notice(null, AppUpdateCheck.OFF))
    }

    @Test
    fun theSubscriptionsAreCountedWithoutTheSkippedOnes() {
        fun line(done: Int, failed: Int, skipped: Int = 0) = notice(result(done, failed, skipped), AppUpdateCheck.OFF)
        assertEquals("${R.string.title_update_subscription_no_subscription}", line(0, 0, 2))
        assertEquals("${R.string.update_notice_one_done}", line(1, 0, 1))
        assertEquals("${R.string.update_notice_all_done}", line(2, 0))
        assertEquals("${R.string.update_notice_one_failed}", line(0, 1))
        assertEquals("${R.string.update_notice_all_failed}", line(0, 3))
        assertEquals("${R.string.update_notice_some_done} 2 3", line(2, 1, 1))
    }

    @Test
    fun bothResultsAreOneMessage() = assertEquals(
        "${R.string.update_notice_all_done}\n${R.string.update_notice_app_latest}",
        notice(result(2, 0), AppUpdateCheck.LATEST),
    )
}
