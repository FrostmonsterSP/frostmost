package pro.depworks.frostmost.dto

import android.content.Context
import pro.depworks.frostmost.dto.entities.ProfileItem
import pro.depworks.frostmost.dto.entities.RulesetItem
import pro.depworks.frostmost.enums.CoreResolvedType

data class CoreConfigContext(
    val context: Context,
    val guid: String,
    val isCustom: Boolean = false,
    val resolvedOutbounds: List<ResolvedOutbound> = emptyList(),
    /** The rules of the group the server belongs to. */
    val routingRules: List<RulesetItem> = emptyList(),
    val routingDomainRules: List<RoutingDomainRule> = emptyList(),
    /** Built to be given away: without the login of this phone's proxy and closed to the network. */
    val isForSharing: Boolean = false,
) {
    data class ResolvedOutbound(
        val tag: String,
        val profile: ProfileItem,
        val resolvedProfiles: List<ProfileItem>,
        val resolvedType: CoreResolvedType,
    )

    data class RoutingDomainRule(
        val domain: List<String>,
        val outboundTag: String,
    )
}
