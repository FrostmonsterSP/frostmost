package pro.depworks.frostmost.ui.userasset

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Another app names the file the user picks. The name must not lead out of the folder of the assets. */
class AssetFileNameTest {
    @Test
    fun anOrdinaryNameIsKept() {
        listOf("geoip.dat", "my rules (1).dat", "..hidden.dat").forEach { assertEquals(it, assetFileName(it)) }
    }

    @Test
    fun onlyTheLastPartOfAPathIsUsed() {
        assertEquals("MAIN", assetFileName("../files/mmkv/MAIN"))
        assertEquals("geoip.dat", assetFileName("/data/local/geoip.dat"))
    }

    @Test
    fun aNameOfAFolderIsNoName() {
        listOf(null, "", " ", ".", "..", "a/..", "a/").forEach { assertNull(assetFileName(it), "$it") }
    }
}
