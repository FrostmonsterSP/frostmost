package pro.depworks.frostmost.ui.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LocalProxyAddressTest {
    @Test
    fun theAddressOfTheLocalNetworkIsShownOnlyWhenItIsOpen() {
        assertEquals("127.0.0.1:10808", localProxyAddress(shared = false, lanAddress = "192.168.1.5", port = "10808"))
        assertEquals("192.168.1.5:10808", localProxyAddress(shared = true, lanAddress = "192.168.1.5", port = "10808"))
        assertEquals("127.0.0.1:10808", localProxyAddress(shared = true, lanAddress = null, port = "10808"))
    }

    @Test
    fun aPortTheCoreWouldNotUseFallsBackAsItDoes() {
        assertEquals("127.0.0.1:10808", localProxyAddress(shared = false, lanAddress = null, port = ""))
    }

    @Test
    fun aTunnelOrAMobileNetworkIsNotTheLocalNetwork() {
        assertNull(pickLanAddress(listOf("tun0" to "10.10.14.1", "rmnet_data0" to "10.20.30.40")))
        assertEquals(
            "192.168.1.5",
            pickLanAddress(listOf("tun0" to "10.10.14.1", "ap0" to "192.168.43.1", "wlan0" to "192.168.1.5")),
        )
        assertEquals("192.168.43.1", pickLanAddress(listOf("rmnet0" to "10.2.3.4", "ap0" to "192.168.43.1")))
    }
}
