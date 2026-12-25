package pro.depworks.frostmost.core

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class CoreServiceManagerIdleTest {
    /** The JVM has no Go library, so creating the controller here would throw. */
    @Test
    fun askingAnIdleProcessWhetherTheCoreRunsDoesNotLoadIt() {
        assertFalse(CoreServiceManager.isRunning())
    }
}
