package pro.depworks.frostmost.handler

import com.tencent.mmkv.MMKV
import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.util.LogUtil
import java.io.File
import java.io.IOException

/**
 * Replaces every MMKV store with an unpacked backup, or leaves all of them as they were.
 *
 * It is separate from [MmkvManager], which owns the records inside the stores: this one owns the
 * store files as a set, and a snapshot of them that has to outlive the process. MMKV copies the
 * stores one by one, so a restore that fails or is killed half-way is undone from [snapshotDir].
 * The snapshot exists only between "taken" and "the stores are whole again".
 */
internal class ConfigurationRestore(
    private val snapshotDir: File,
    private val stores: Stores = MmkvStores,
) {
    interface Stores {
        /** Copies every store into [dir]; returns how many were copied. */
        fun backupAll(dir: File): Long

        /** Copies every store of [dir] over the current one; returns how many were copied. */
        fun restoreAll(dir: File): Long

        /** False when servers are listed but the profile of none of them can be read. */
        fun hasReadableServers(): Boolean

        /** Whether the connection is on. It belongs to this device, so a backup must not replace it. */
        var sessionOn: Boolean?
    }

    private val unfinishedDir = File(snapshotDir.path + ".tmp")

    /** True when all stores of [source] are in place; false when the current data was kept. */
    fun restore(source: File): Boolean {
        val expected = storeCount(source)
        if (expected == null || REQUIRED_STORES.any { !File(source, it).isFile }) {
            LogUtil.w(AppConfig.TAG, "Restore: the backup is incomplete, nothing was changed")
            return false
        }
        try {
            takeSnapshot()
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Restore: failed to save the current stores, nothing was changed", e)
            unfinishedDir.deleteRecursively()
            return false
        }

        val restored = try {
            val sessionOn = stores.sessionOn
            (stores.restoreAll(source) == expected && stores.hasReadableServers())
                .also { complete -> if (complete) stores.sessionOn = sessionOn }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Restore: failed to copy the backup", e)
            false
        }
        if (restored) dropSnapshot() else rollBack()
        return restored
    }

    /**
     * Undoes a restore the process did not live to finish. Call it at start-up, before any store is
     * read, and only in the process that restores: in another one the restore may still be running.
     */
    fun recoverInterrupted() {
        unfinishedDir.deleteRecursively()
        if (!snapshotDir.isDirectory) return
        rollBack()
        // Only now: LogUtil reads its level from a store, which must not be opened half-written.
        LogUtil.w(AppConfig.TAG, "Restore: the previous restore was interrupted and has been undone")
    }

    private fun takeSnapshot() {
        unfinishedDir.deleteRecursively()
        // Left by a rollback that failed: the current stores are what the user has worked with since.
        snapshotDir.deleteRecursively()
        val saved = stores.backupAll(unfinishedDir)
        if (saved <= 0 || storeCount(unfinishedDir) != saved) throw IOException("The snapshot is incomplete")
        if (!unfinishedDir.renameTo(snapshotDir)) throw IOException("The snapshot cannot be published")
    }

    /** Keeps the snapshot when it could not be applied, so the next start tries again. */
    private fun rollBack() {
        try {
            if (stores.restoreAll(snapshotDir) == storeCount(snapshotDir)) {
                dropSnapshot()
            } else {
                LogUtil.e(AppConfig.TAG, "Restore: not every saved store was returned")
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Restore: failed to return the saved stores", e)
        }
    }

    /** The rename makes it atomic: a half-deleted snapshot must never be taken for a whole one. */
    private fun dropSnapshot() {
        snapshotDir.renameTo(unfinishedDir)
        unfinishedDir.deleteRecursively()
        snapshotDir.deleteRecursively()
    }

    /** Stores in [dir], or null when there are none or one lacks its data or its checksum file. */
    private fun storeCount(dir: File): Long? {
        val names = dir.listFiles().orEmpty().filter { it.isFile }.map { it.name }
        val (checksums, data) = names.partition { it.endsWith(CHECKSUM_SUFFIX) }
        val complete = data.isNotEmpty() && data.map { it + CHECKSUM_SUFFIX }.toSet() == checksums.toSet()
        return if (complete) data.size.toLong() else null
    }

    private object MmkvStores : Stores {
        override fun backupAll(dir: File): Long = MMKV.backupAllToDirectory(dir.absolutePath)

        override fun restoreAll(dir: File): Long = MMKV.restoreAllFromDirectory(dir.absolutePath)

        override fun hasReadableServers(): Boolean {
            val servers = MmkvManager.decodeAllServerList()
            return servers.isEmpty() || servers.any { MmkvManager.decodeServerConfig(it) != null }
        }

        override var sessionOn: Boolean?
            get() = MmkvManager.decodeSessionOn()
            set(value) = MmkvManager.encodeSessionOn(value)
    }

    companion object {
        private const val CHECKSUM_SUFFIX = ".crc"

        /** Every install writes these two on its first start, so a backup without them is a partial one. */
        private val REQUIRED_STORES = listOf(MmkvManager.ID_MAIN, MmkvManager.ID_SETTING)

        fun of(filesDir: File) = ConfigurationRestore(File(filesDir, "restore_snapshot"))
    }
}
