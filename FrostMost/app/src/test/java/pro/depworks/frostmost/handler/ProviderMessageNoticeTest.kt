package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo

class ProviderMessageNoticeTest {
    private fun stored(message: String?, read: String? = null, lastUpdated: Long = 1L) = SubscriptionItem(
        remarks = "s",
        lastUpdated = lastUpdated,
        usageInfo = SubscriptionUsageInfo(announce = message),
        readAnnounceHash = read?.hashCode(),
    )

    private fun notice(stored: SubscriptionItem?, fetched: String?) =
        ProviderMessageNotice.textToNotify(stored, fetched)

    @Test
    fun aChangedOrNewTextIsAnnounced() {
        assertEquals("new", notice(stored("old"), "new"))
        assertEquals("new", notice(stored("old", read = "old"), "new"))
        assertEquals("first", notice(stored(null), "first"))
    }

    @Test
    fun theSameOrAlreadyReadTextIsNot() {
        assertNull(notice(stored("same"), "same"))
        // The panel dropped the header for one update and sent the read text again.
        assertNull(notice(stored(null, read = "same"), "same"))
    }

    @Test
    fun noTextOrAFirstDownloadIsSilent() {
        assertNull(notice(stored("old"), null))
        assertNull(notice(stored("old"), " "))
        assertNull(notice(stored(null, lastUpdated = -1L), "hello"))
        assertNull(notice(null, "hello"))
    }
}
