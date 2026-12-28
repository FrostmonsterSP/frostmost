package pro.depworks.frostmost.dto.entities

/** Which apps the servers of one group, a subscription or "Manual", work for. */
data class GroupApps(
    /** Off: the VPN is for every app, while [bypass] and [packages] wait for the next change of the mode. */
    val enabled: Boolean = false,
    /** The chosen apps go around the VPN; otherwise only they go through it. */
    val bypass: Boolean = false,
    val packages: Set<String> = emptySet(),
    /** Where the list is updated from; empty when it is not. */
    val url: String = "",
    /** The user typed [url], so the one the provider sends does not replace it. */
    val urlByUser: Boolean = false,
    /** An automatic update must not replace the list: the user changed it or said so. */
    val isProtected: Boolean = false,
)
