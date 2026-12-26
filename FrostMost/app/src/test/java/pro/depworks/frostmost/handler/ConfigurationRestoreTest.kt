package pro.depworks.frostmost.handler

import android.util.Log
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import java.io.File
import java.io.IOException

/** The shared handles are needed because LogUtil reads its level from the settings store. */
class ConfigurationRestoreTest : MmkvStorageTestCase() {
    @TempDir
    lateinit var root: File

    /** Stores as plain files, copied one by one like MMKV does it. */
    private inner class FileStores : ConfigurationRestore.Stores {
        val live = File(root, "live").apply { mkdirs() }
        var readable: () -> Boolean = { true }
        var failAfter = Int.MAX_VALUE
        var backupWorks = true
        var sessionInBackup: Boolean? = null
        override var sessionOn: Boolean? = null

        override fun backupAll(dir: File): Long = if (backupWorks) copy(live, dir) else 0L

        override fun restoreAll(dir: File): Long {
            val limit = failAfter
            failAfter = Int.MAX_VALUE
            sessionOn = sessionInBackup
            return copy(dir, live, limit)
        }

        override fun hasReadableServers() = readable()

        private fun copy(from: File, to: File, limit: Int = Int.MAX_VALUE): Long {
            to.mkdirs()
            val data = from.listFiles().orEmpty().filterNot { it.name.endsWith(".crc") }.sortedBy { it.name }
            data.forEachIndexed { index, file ->
                if (index >= limit) throw IOException("killed")
                file.copyTo(File(to, file.name), overwrite = true)
                File(from, file.name + ".crc").copyTo(File(to, file.name + ".crc"), overwrite = true)
            }
            return data.size.toLong()
        }
    }

    private lateinit var stores: FileStores
    private lateinit var snapshot: File
    private lateinit var backup: File
    private val restore get() = ConfigurationRestore(snapshot, stores)

    private lateinit var log: MockedStatic<Log>

    @AfterEach
    fun releaseLog() = log.close()

    @BeforeEach
    fun prepare() {
        log = mockStatic(Log::class.java)
        stores = FileStores()
        snapshot = File(root, "snapshot")
        backup = File(root, "backup")
        write(stores.live, "old", "MAIN", "SETTING", "SUB")
        write(backup, "new", "MAIN", "SETTING", "SUB")
    }

    private fun write(dir: File, value: String, vararg names: String) {
        dir.mkdirs()
        names.forEach {
            File(dir, it).writeText(value)
            File(dir, "$it.crc").writeText(value)
        }
    }

    private fun assertLive(value: String) =
        assertEquals(setOf(value), stores.live.listFiles()!!.map { it.readText() }.toSet())

    private fun assertNoSnapshot() {
        assertFalse(snapshot.exists())
        assertFalse(File(snapshot.path + ".tmp").exists())
    }

    @Test
    fun completeBackupReplacesTheStores() {
        assertTrue(restore.restore(backup))
        assertLive("new")
        assertNoSnapshot()
    }

    /** Otherwise a phone with the VPN off would connect after its next reboot. */
    @Test
    fun theBackupDoesNotDecideWhetherTheVpnIsOnHere() {
        for (here in listOf(true, false, null)) {
            stores.sessionOn = here
            stores.sessionInBackup = here != true
            assertTrue(restore.restore(backup))
            assertEquals(here, stores.sessionOn)
        }
    }

    @Test
    fun backupMadeBeforeAnOptionalStoreExistedIsAccepted() {
        File(backup, "SUB").delete()
        File(backup, "SUB.crc").delete()
        assertTrue(restore.restore(backup))
    }

    @Test
    fun emptyOrPartialBackupChangesNothing() {
        assertFalse(restore.restore(File(root, "missing")))
        File(backup, "SUB.crc").delete()
        assertFalse(restore.restore(backup))
        write(backup, "new", "SUB")
        File(backup, "MAIN").delete()
        assertFalse(restore.restore(backup))
        File(backup, "MAIN.crc").delete()
        assertFalse(restore.restore(backup))
        assertLive("old")
        assertNoSnapshot()
    }

    @Test
    fun failedSnapshotStopsBeforeAnyChange() {
        stores.backupWorks = false
        assertFalse(restore.restore(backup))
        assertLive("old")
        assertNoSnapshot()
    }

    @Test
    fun failureHalfWayReturnsTheOldStores() {
        stores.failAfter = 1
        assertFalse(restore.restore(backup))
        assertLive("old")
        assertNoSnapshot()
    }

    @Test
    fun unreadableServersReturnTheOldStores() {
        stores.readable = { false }
        assertFalse(restore.restore(backup))
        assertLive("old")
        assertNoSnapshot()
    }

    @Test
    fun interruptedRestoreIsUndoneAtTheNextStart() {
        write(snapshot, "old", "MAIN", "SETTING", "SUB")
        write(stores.live, "new", "MAIN")
        restore.recoverInterrupted()
        assertLive("old")
        assertNoSnapshot()
    }

    @Test
    fun startWithoutAnInterruptedRestoreOnlyDropsAnUnfinishedSnapshot() {
        write(File(snapshot.path + ".tmp"), "half", "MAIN")
        restore.recoverInterrupted()
        assertLive("old")
        assertNoSnapshot()
    }

    @Test
    fun snapshotThatCouldNotBeAppliedIsKeptForTheNextStart() {
        write(snapshot, "old", "MAIN", "SETTING", "SUB")
        write(stores.live, "new", "MAIN")
        stores.failAfter = 1
        restore.recoverInterrupted()
        assertTrue(snapshot.isDirectory)
        restore.recoverInterrupted()
        assertLive("old")
        assertNoSnapshot()
    }
}
