package pro.depworks.frostmost.core

/**
 * What a service does with a start command.
 *
 * [sticky] is the answer to Android: whether it may restart the service after killing its process. Only a session
 * that is up says yes. A start under way says no, and asks again once the core runs ([CONFIRMED]).
 */
enum class StartDecision(val sticky: Boolean) {
    /** The core is up: answer that it runs and change nothing. */
    ALREADY_RUNNING(true),

    /** The core comes back after a network change and will report the result itself. */
    RECOVERING(true),

    /** Another start is under way and will report the result itself. */
    STARTING(false),

    /** The service's own command after its start: the core runs, so Android may keep the service. */
    CONFIRMED(true),

    /** The same command, but the session has ended before it arrived. It must not start a new one. */
    STALE(false),

    START(false),
}

/**
 * The rule shared by the VPN, proxy only and root services. A start of a running core would rebuild
 * the VPN interface under it, and a start during a recovery would put a second core next to the first.
 */
internal fun startDecision(
    coreRunning: Boolean,
    startInFlight: Boolean,
    recovering: Boolean,
    confirmation: Boolean = false,
): StartDecision = when {
    recovering -> StartDecision.RECOVERING
    startInFlight -> StartDecision.STARTING
    confirmation -> if (coreRunning) StartDecision.CONFIRMED else StartDecision.STALE
    coreRunning -> StartDecision.ALREADY_RUNNING
    else -> StartDecision.START
}
