package pro.depworks.frostmost.handler

/** The login and the password of the local proxy. They work together or not at all, and never reach a log. */
data class ProxyCredentials(val username: String, val password: String) {
    override fun toString(): String = "ProxyCredentials(***)"
}
