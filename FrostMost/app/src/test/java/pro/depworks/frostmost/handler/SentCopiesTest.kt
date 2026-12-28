package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mockStatic
import android.util.Log
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/** The copies hold passwords and keys, so nothing but the archive stays, and the archive not for long. */
class SentCopiesTest {
    @TempDir
    lateinit var cache: File

    private val now = System.currentTimeMillis()

    @Test
    fun onlyTheArchiveIsLeft() {
        val archive = SentCopies.create(cache, "FrostMost") { folder ->
            File(folder).mkdirs()
            File(folder, "MAIN").writeText("key")
            1L
        }!!
        assertEquals(listOf(archive), cache.listFiles()!!.toList())
        ZipFile(archive).use { assertEquals(listOf("MAIN"), it.entries().toList().map { entry -> entry.name }) }
    }

    @Test
    fun aFailedCopyLeavesNothing() = mockStatic(Log::class.java).use {
        assertNull(SentCopies.create(cache, "FrostMost") { folder -> File(folder).mkdirs(); 0L })
        assertNull(SentCopies.create(cache, "FrostMost") { folder -> File(folder).mkdirs(); 1L })
        assertNull(SentCopies.create(cache, "FrostMost") { folder ->
            File(folder).mkdirs()
            File(folder, "MAIN").writeText("key")
            throw IllegalStateException("synthetic")
        })
        assertEquals(emptyList<File>(), cache.listFiles()!!.toList())
    }

    @Test
    fun oldCopiesOfEveryVersionAreRemoved() {
        val copies = listOf(
            "FrostMost_2026-12-01-10-20-30/MAIN", "FrostMost_2026-12-01-10-20-30.zip", "1798445557000.zip",
            "download_1798445557000.zip", "restore_123456789/MAIN", "shared_logs/frostmost_logcat_2026-12-01_10-20-30.txt",
        ).map(::old)
        val others = listOf("updates/frostmost.apk", "image_cache/1", "notes.zip").map(::old)
        SentCopies.removeOld(cache, now)
        assertEquals(emptyList<File>(), copies.filter(File::exists))
        assertTrue(others.all(File::exists))
    }

    /** The app that received a copy may still be reading it. */
    @Test
    fun aFreshCopyStays() {
        val fresh = File(cache, "FrostMost_2026-12-28-10-20-30.zip").apply { writeText("x") }
        SentCopies.removeOld(cache, now)
        assertTrue(fresh.exists())
    }

    private fun old(path: String): File = File(cache, path).apply {
        parentFile!!.mkdirs()
        writeText("x")
        generateSequence(this) { it.parentFile }.takeWhile { it != cache }
            .forEach { it.setLastModified(now - TimeUnit.HOURS.toMillis(2)) }
    }
}
