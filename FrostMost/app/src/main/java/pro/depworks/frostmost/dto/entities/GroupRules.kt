package pro.depworks.frostmost.dto.entities

/** The routing rules of one group: a subscription or "Manual". */
data class GroupRules(
    val rules: List<RulesetItem> = emptyList(),
    /** Where the rules are updated from; empty when they are not. */
    val url: String = "",
    /** The user typed [url], so the one the provider sends does not replace it. */
    val urlByUser: Boolean = false,
    /** An automatic update must not replace the rules: the user changed them or said so. */
    val isProtected: Boolean = false,
)
