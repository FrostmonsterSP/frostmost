package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.entities.RulesetItem
import java.util.UUID

/**
 * Adds a downloaded routing ruleset alongside the existing ones, as opposed to
 * [SettingsManager.resetRoutingRulesets], which replaces every unlocked set.
 *
 * The `fmost://routing/{base64url}` deep link appends its set to what the user already has: every
 * existing set — locked or unlocked, enabled or disabled — survives exactly as stored, and only the
 * incoming sets are normalized to be enabled and unlocked so the freshly added rules actually take
 * effect without silently overriding the user's other choices.
 */
object RoutingRulesetAdd {
    /**
     * Returns a new list of [existing] followed by [incoming], with each incoming set enabled,
     * unlocked, and given a fresh non-empty [RulesetItem.id]. [existing] is never mutated and its
     * elements are returned unchanged.
     */
    fun merge(existing: List<RulesetItem>, incoming: List<RulesetItem>): List<RulesetItem> =
        existing + incoming.map { normalized(it) }

    private fun normalized(item: RulesetItem): RulesetItem {
        item.enabled = true
        item.locked = false
        if (item.id.isBlank()) {
            item.id = UUID.randomUUID().toString()
        }
        return item
    }
}
