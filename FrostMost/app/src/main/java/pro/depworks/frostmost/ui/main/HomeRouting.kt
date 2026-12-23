package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.enums.RoutingType

/** What the routing section header shows as the current value, before it is mapped to a string. */
internal enum class RoutingSummary { Loading, Custom, Preset }

/**
 * The current routing mode of the header: [RoutingSummary.Loading] until the preset is read from
 * settings, then [RoutingSummary.Custom] for rules that match no preset (a null preset after loading)
 * and [RoutingSummary.Preset] for a named one.
 */
internal fun routingSummaryKey(preset: RoutingType?, presetLoaded: Boolean): RoutingSummary = when {
    !presetLoaded -> RoutingSummary.Loading
    preset == null -> RoutingSummary.Custom
    else -> RoutingSummary.Preset
}

/** A missing preset becomes a checked, read-only choice only after loading has finished. */
internal data class HomeRuleChoice(val type: RoutingType?) {
    val enabled: Boolean get() = type != null
}

internal fun routingChoices(preset: RoutingType?, presetLoaded: Boolean): List<HomeRuleChoice> =
    buildList {
        if (routingSummaryKey(preset, presetLoaded) == RoutingSummary.Custom) add(HomeRuleChoice(null))
        RULE_PRESETS.forEach { add(HomeRuleChoice(it)) }
    }
