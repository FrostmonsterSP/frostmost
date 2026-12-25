package pro.depworks.frostmost.core

/**
 * Why a start ended without a running core. The daemon sends the name of the constant to the UI
 * instead of an exception text, which can contain configuration data.
 */
enum class StartFailure {
    /** No server is selected, or the selected one was removed. */
    NO_SERVER,

    /** The stored settings of the server cannot be turned into a core configuration. */
    CONFIG_INVALID,

    /** The core rejected the configuration or did not stay up. */
    CORE_FAILED,

    /** Android did not create the VPN interface. */
    VPN_INTERFACE,

    /** The engine that carries traffic from the VPN interface to the core did not start or has died. */
    TUNNEL_FAILED,

    /** Android's VPN permission is missing. */
    PERMISSION,

    /** Nothing answered in time. Only the UI decides this. */
    TIMEOUT,

    UNKNOWN;

    companion object {
        /** An empty code comes from a start that could not name its reason. */
        fun fromCode(code: String?): StartFailure = entries.firstOrNull { it.name == code } ?: UNKNOWN
    }
}

/** Why a VPN that was up went down without the user asking for it. */
enum class LostReason {
    /** The core did not come back after the upstream network changed. */
    RELOAD_FAILED,

    /** Another VPN app took over, or the permission was withdrawn. */
    REVOKED;

    companion object {
        fun fromCode(code: String?): LostReason = entries.firstOrNull { it.name == code } ?: RELOAD_FAILED
    }
}

/** A start that failed for a known [reason]. The message must hold no configuration data. */
internal class CoreStartException(val reason: StartFailure, message: String) : IllegalStateException(message)

/** Parser and native failures carry no reason of their own: by then the configuration was readable. */
internal fun startFailureOf(exception: Throwable): StartFailure =
    (exception as? CoreStartException)?.reason ?: StartFailure.CORE_FAILED
