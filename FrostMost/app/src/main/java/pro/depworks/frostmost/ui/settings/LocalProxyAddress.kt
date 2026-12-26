package pro.depworks.frostmost.ui.settings

import pro.depworks.frostmost.AppConfig
import pro.depworks.frostmost.util.LogUtil
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

/** Where the local proxy is reached: by other devices when it is [shared] and the phone is in a local network. */
internal fun localProxyAddress(shared: Boolean, lanAddress: String?, port: String): String =
    "${lanAddress?.takeIf { shared } ?: AppConfig.LOOPBACK}:${port.toIntOrNull() ?: AppConfig.PORT_SOCKS}"

/** Wi-Fi first, then a cable, then the networks the phone hands out itself. Tunnels and mobile networks are not local. */
private val LAN_INTERFACES = listOf("wlan", "eth", "ap", "swlan", "softap", "rndis", "usb", "bt-pan")

/** The address of the local network among [addresses], pairs of an interface name and its IPv4 address. */
internal fun pickLanAddress(addresses: List<Pair<String, String>>): String? =
    LAN_INTERFACES.firstNotNullOfOrNull { kind -> addresses.firstOrNull { it.first.startsWith(kind) }?.second }

/** Reads the interfaces of the phone; call it off the main thread. */
internal fun readLanAddress(): String? = try {
    pickLanAddress(
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp }.flatMap { network ->
            network.inetAddresses.toList().filterIsInstance<Inet4Address>()
                .mapNotNull { address -> address.hostAddress?.let { network.name to it } }
        }
    )
} catch (e: SocketException) {
    LogUtil.w(AppConfig.TAG, "Cannot read the network interfaces", e)
    null
}
