package pro.depworks.frostmost.handler

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.util.LogUtil
import pro.depworks.frostmost.util.ZipUtil
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * The copies of the settings and of the log made for sending. They lie unencrypted in the cache and hold passwords, keys
 * and addresses, so none of them may outlive its use.
 */
object SentCopies {
    /** The app that received a copy reads it by itself, and nothing tells when it is done. */
    private val KEPT_MS = TimeUnit.HOURS.toMillis(1)

    // A backup and its folder, a backup being restored, and the shared log; also the ones former versions left behind.
    private val names = listOf(
        Regex(""".+_\d{4}(-\d{2}){5}(\.zip)?"""),
        Regex("""(download_)?\d{13}\.zip"""),
        Regex("""restore_\d+"""),
        Regex("shared_logs"),
    )

    /**
     * Packs what [export] writes into the folder it is given. The caller deletes the archive after its use; one given to
     * another app is left to [removeOld].
     * @param export Returns how many files it has written.
     * @return The archive, or null when there is none.
     */
    fun create(cacheDir: File, name: String, export: (String) -> Long): File? {
        val copy = "${name}_${SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.US).format(Date())}"
        val folder = File(cacheDir, copy)
        val archive = File(cacheDir, "$copy.zip")
        var packed = false
        try {
            packed = export(folder.path) > 0 && ZipUtil.zipFromFolder(folder.path, archive.path)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to make a copy for sending", e)
        } finally {
            folder.deleteRecursively()
            if (!packed) archive.delete()
        }
        return archive.takeIf { packed }
    }

    /** Removes the copies nobody can be reading any more. */
    fun removeOld(cacheDir: File, now: Long = System.currentTimeMillis()) {
        cacheDir.listFiles()
            ?.filter { file -> names.any { it.matches(file.name) } && now - file.lastModified() > KEPT_MS }
            ?.forEach(File::deleteRecursively)
    }
}
