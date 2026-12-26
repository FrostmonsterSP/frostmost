package pro.depworks.frostmost.core

import libv2ray.CoreController
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class CoreServiceManagerIdleTest {
    @Test
    fun askingAnIdleProcessWhetherTheCoreRunsDoesNotLoadIt() {
        assertFalse(CoreServiceManager.isRunning())
        assertFalse(CoreServiceManager.isTurnedOn())
        assertEquals(0, CoreController.created)
    }
}
