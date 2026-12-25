package pro.depworks.frostmost.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CoreVersionCacheTest {
    private val version = "Lib v40, Xray-core v26.11.9"

    @Test
    fun aStoredVersionIsReadBackForTheSameApk() {
        assertEquals(version, CoreVersionCache.read(CoreVersionCache.write(version, 7), 7))
    }

    @Test
    fun anUpdatedApkIgnoresTheOldVersion() {
        assertNull(CoreVersionCache.read(CoreVersionCache.write(version, 7), 8))
    }

    @Test
    fun missingOrMalformedEntriesAreIgnored() {
        assertNull(CoreVersionCache.read(null, 7))
        assertNull(CoreVersionCache.read("", 7))
        assertNull(CoreVersionCache.read(version, 7))
        assertNull(CoreVersionCache.read("7|", 7))
        assertNull(CoreVersionCache.read("7|$version", null))
    }
}
