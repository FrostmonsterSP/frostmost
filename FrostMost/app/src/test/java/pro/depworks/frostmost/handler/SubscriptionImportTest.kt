package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.SubscriptionFailure
import pro.depworks.frostmost.dto.SubscriptionImportResult
import pro.depworks.frostmost.dto.SubscriptionUpdateResult
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.util.JsonUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SubscriptionImportTest {
    @Test
    fun readsSubscriptionItemWithoutNewFields() {
        val item = JsonUtil.fromJson("{\"remarks\":\"a\",\"url\":\"https://x\"}", SubscriptionItem::class.java)!!
        assertNull(item.selectedGuid)
        assertNull(item.usageInfo)
    }

    @Test
    fun aMessageClosedDuringAnUpdateStaysClosed() {
        val updated = SubscriptionItem(remarks = "a", readAnnounceHash = null)
        ProfileConfigManager.keepReadMessage(updated, SubscriptionItem(remarks = "a", readAnnounceHash = 7))
        assertEquals(7, updated.readAnnounceHash)
        // The subscription was deleted meanwhile: there is nothing to carry over.
        ProfileConfigManager.keepReadMessage(updated, null)
        assertEquals(7, updated.readAnnounceHash)
    }

    @Test
    fun titleReplacesOnlyAutomaticName() {
        assertEquals("Наш VPN", resolveImportedRemarks("import sub", " Наш VPN "))
        assertEquals("import sub", resolveImportedRemarks("import sub", " "))
        assertEquals("home", resolveImportedRemarks("home", null))
    }

    @Test
    fun linkNameIsAutomaticOnlyUntilTheFirstUpdate() {
        fun item(remarks: String, lastUpdated: Long = -1) =
            SubscriptionItem(remarks = remarks, url = "https://x.example/s#my%20home", lastUpdated = lastUpdated)
        assertTrue(hasAutomaticName(item("my home")))
        assertFalse(hasAutomaticName(item("my home", lastUpdated = 1)))
        assertFalse(hasAutomaticName(item("Моё имя")))
        assertTrue(hasAutomaticName(item("import sub", lastUpdated = 1)))
        assertFalse(hasAutomaticName(SubscriptionItem(remarks = "Моё имя", url = "https://x.example/s")))
    }

    @Test
    fun existingSubscriptionIsNotImportedTwice() {
        assertEquals(SubscriptionImportResult.AlreadyExists("g"), decideImport("g", null))
    }

    @Test
    fun failureReasonMapsToResult() {
        val download = SubscriptionUpdateResult(failureCount = 1, failure = SubscriptionFailure.DOWNLOAD)
        val empty = SubscriptionUpdateResult(failureCount = 1, failure = SubscriptionFailure.NO_SERVERS)
        assertEquals(SubscriptionImportResult.DownloadFailed, decideImport(null, download, "n"))
        assertEquals(SubscriptionImportResult.NoServers, decideImport(null, empty, "n"))
    }

    @Test
    fun failureWithoutReasonIsDownloadFailure() {
        assertEquals(
            SubscriptionImportResult.DownloadFailed,
            decideImport(null, SubscriptionUpdateResult(failureCount = 1), "n"),
        )
    }

    @Test
    fun successGivesAdded() {
        val ok = SubscriptionUpdateResult(configCount = 3, successCount = 1)
        assertEquals(SubscriptionImportResult.Added("n"), decideImport(null, ok, "n"))
    }

    @Test
    fun combinedResultKeepsFirstFailure() {
        val a = SubscriptionUpdateResult(failureCount = 1, failure = SubscriptionFailure.NO_SERVERS)
        val b = SubscriptionUpdateResult(failureCount = 1, failure = SubscriptionFailure.DOWNLOAD)
        assertEquals(SubscriptionFailure.NO_SERVERS, (a + b).failure)
        assertNull((SubscriptionUpdateResult() + SubscriptionUpdateResult()).failure)
    }
}
