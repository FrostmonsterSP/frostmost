package pro.depworks.frostmost.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TestConcurrencyTest {
    @Test
    fun aCapableDeviceChecksAsManyServersAsBefore() {
        assertEquals(16, testConcurrency(servers = 100, processors = 8, isLowRam = false, onlyTcp = false))
        assertEquals(16, testConcurrency(servers = 100, processors = 12, isLowRam = false, onlyTcp = false))
        assertEquals(32, testConcurrency(servers = 100, processors = 8, isLowRam = false, onlyTcp = true))
    }

    @Test
    fun fewerProcessorsStartFewerCores() {
        assertEquals(8, testConcurrency(servers = 100, processors = 4, isLowRam = false, onlyTcp = false))
        assertEquals(4, testConcurrency(servers = 100, processors = 1, isLowRam = false, onlyTcp = false))
    }

    @Test
    fun littleMemoryLimitsTheCoresWhateverTheProcessor() {
        assertEquals(4, testConcurrency(servers = 100, processors = 8, isLowRam = true, onlyTcp = false))
        assertEquals(16, testConcurrency(servers = 100, processors = 8, isLowRam = true, onlyTcp = true))
    }

    @Test
    fun aShortListStartsNoIdleThreads() {
        assertEquals(3, testConcurrency(servers = 3, processors = 8, isLowRam = false, onlyTcp = false))
        assertEquals(1, testConcurrency(servers = 0, processors = 8, isLowRam = false, onlyTcp = true))
    }
}
