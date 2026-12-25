package pro.depworks.frostmost.core

/** What a service does with a start command. */
enum class StartDecision {
    /** The core is up: answer that it runs and change nothing. */
    ALREADY_RUNNING,

    /** Another start or a recovery is under way and will report the result itself. */
    IGNORE,

    START,
}

/**
 * The rule shared by the VPN, proxy only and root services. A start of a running core would rebuild
 * the VPN interface under it, and a start during a recovery would put a second core next to the first.
 */
internal fun startDecision(coreRunning: Boolean, startInFlight: Boolean, recovering: Boolean): StartDecision = when {
    recovering || startInFlight -> StartDecision.IGNORE
    coreRunning -> StartDecision.ALREADY_RUNNING
    else -> StartDecision.START
}
