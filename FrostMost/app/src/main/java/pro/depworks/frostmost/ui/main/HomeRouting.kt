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

/** A preset made for a country other than the one this app is mostly used in. */
internal fun isOtherCountry(preset: RoutingType?): Boolean =
    preset != null && preset != RoutingType.WHITE_RUSSIA && preset != RoutingType.GLOBAL

internal fun routingChoices(
    preset: RoutingType?,
    presetLoaded: Boolean,
    allCountries: Boolean = true,
): List<HomeRuleChoice> =
    buildList {
        if (routingSummaryKey(preset, presetLoaded) == RoutingSummary.Custom) add(HomeRuleChoice(null))
        RULE_PRESETS.filter { allCountries || !isOtherCountry(it) }.forEach { add(HomeRuleChoice(it)) }
    }
