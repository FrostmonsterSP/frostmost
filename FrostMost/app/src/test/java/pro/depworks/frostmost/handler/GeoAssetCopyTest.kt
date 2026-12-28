package pro.depworks.frostmost.handler

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import pro.depworks.frostmost.AppConfig
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** The core reads the geo files by name and a present file is never copied again, so a name must stand for a whole file. */
class GeoAssetCopyTest : MmkvStorageTestCase() {
    @TempDir
    lateinit var folder: File

    private val whole = ByteArray(100_000) { it.toByte() }
    private val target get() = File(folder, AppConfig.GEOIP_DAT)

    private fun copy(source: () -> InputStream) {
        val context = mock<Context> { on { getDir(any(), any()) } doReturn folder }
        val assets = mock<AssetManager> {
            on { list("") } doReturn arrayOf(AppConfig.GEOIP_DAT, "other.json")
            on { open(AppConfig.GEOIP_DAT) } doAnswer { source() }
        }
        mockStatic(Log::class.java).use { SettingsManager.initAssets(context, assets) }
    }

    /** Calls [onRead] before every portion of the file. */
    private fun watched(onRead: (portion: Int) -> Unit) = object : InputStream() {
        private val content = ByteArrayInputStream(whole)
        private var portion = 0
        override fun read(): Int = content.read()
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            onRead(portion++)
            return content.read(buffer, offset, minOf(length, 1000))
        }
    }

    @Test
    fun aMissingFileIsCopied() {
        copy { ByteArrayInputStream(whole) }

        assertArrayEquals(whole, target.readBytes())
        assertEquals(listOf(AppConfig.GEOIP_DAT), folder.list()?.toList())
    }

    /** Android can end the process at any moment, and nothing of it runs after that. */
    @Test
    fun theFileHasItsNameOnlyWhenItIsWhole() {
        var seenEarly = false
        copy { watched { if (target.exists()) seenEarly = true } }

        assertFalse(seenEarly)
        assertArrayEquals(whole, target.readBytes())
    }

    @Test
    fun anInterruptedCopyIsDoneAgain() {
        copy { watched { if (it == 3) throw IOException("interrupted") } }
        assertFalse(target.exists())

        copy { ByteArrayInputStream(whole) }

        assertArrayEquals(whole, target.readBytes())
    }

    @Test
    fun aFileOfTheUserIsNotReplaced() {
        target.writeText("mine")

        copy { ByteArrayInputStream(whole) }

        assertEquals("mine", target.readText())
    }
}
