package pro.depworks.frostmost.dto

import java.io.Serializable

/** One speed sample of the running core, sent from the daemon to the home screen. */
data class ConnectionSpeed(
    val uplinkBytesPerSecond: Long,
    val downlinkBytesPerSecond: Long,
    /** `SystemClock.elapsedRealtime()` of the core start: that clock is shared by both processes. */
    val startedAtElapsedMillis: Long,
) : Serializable
