package pro.depworks.frostmost.handler

import android.util.Log
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SubscriptionStorageTest : MmkvStorageTestCase() {
    @Test
    fun changesTheStoredItem() {
        MmkvManager.encodeSubscription("a", SubscriptionItem(remarks = "old", url = "https://x.example/s"))

        val result = MmkvManager.updateSubscription("a") { it.copy(remarks = "new") }

        assertEquals("new", result?.remarks)
        assertEquals("new", MmkvManager.decodeSubscription("a")?.remarks)
        assertEquals("https://x.example/s", MmkvManager.decodeSubscription("a")?.url)
    }

    @Test
    fun aMissingItemIsNotCreated() {
        val result = MmkvManager.updateSubscription("gone") { it.copy(remarks = "new") }

        assertNull(result)
        assertTrue(subValues.isEmpty())
        assertTrue("gone" !in MmkvManager.decodeSubsList())
    }

    @Test
    fun aNullChangeWritesNothing() {
        MmkvManager.encodeSubscription("a", SubscriptionItem(remarks = "old"))
        // A rewrite would drop the unknown field, so it shows whether anything was written.
        val stored = "{\"remarks\":\"old\",\"unknown\":1}"
        subValues["a"] = stored

        val result = MmkvManager.updateSubscription("a") { null }

        assertEquals("old", result?.remarks)
        assertEquals(stored, subValues["a"])
    }

    @Test
    fun aRefusedWriteKeepsTheStoredItem() {
        MmkvManager.encodeSubscription("a", SubscriptionItem(remarks = "old"))
        whenever(subs.encode(any<String>(), any<String>())).thenReturn(false)

        val result = mockStatic(Log::class.java).use {
            MmkvManager.updateSubscription("a") { it.copy(remarks = "new") }
        }

        assertEquals("old", result?.remarks)
        assertEquals("old", MmkvManager.decodeSubscription("a")?.remarks)
    }
}
