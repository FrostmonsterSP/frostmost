package pro.depworks.frostmost.ui.main

import pro.depworks.frostmost.enums.RoutingType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeRoutingTest {
    @Test fun loadingDoesNotOfferCustomRules() {
        for (preset in listOf(null, RoutingType.GLOBAL)) {
            val choices = routingChoices(preset, presetLoaded = false)
            assertEquals(RULE_PRESETS, choices.map { it.type })
            assertTrue(choices.all { it.enabled })
        }
    }

    @Test fun onlyUnmatchedRulesHaveACheckedReadOnlyChoice() {
        val choices = routingChoices(null, presetLoaded = true)
        assertEquals(HomeRuleChoice(null), choices.first())
        assertFalse(choices.first().enabled)
        assertEquals(RULE_PRESETS, choices.filter { it.enabled }.map { it.type })
        assertEquals(6, choices.size)
    }

    @Test fun eachPresetIsSelectableExactlyOnce() {
        RULE_PRESETS.forEach { type ->
            val choices = routingChoices(type, presetLoaded = true)
            assertEquals(RULE_PRESETS, choices.map { it.type })
            assertTrue(choices.single { it.type == type }.enabled)
        }
    }

    @Test fun summaryIsLoadingUntilPresetIsRead() {
        assertEquals(RoutingSummary.Loading, routingSummaryKey(null, presetLoaded = false))
        assertEquals(RoutingSummary.Loading, routingSummaryKey(RoutingType.GLOBAL, presetLoaded = false))
        // A null preset before loading is "not read yet", not custom rules.
        assertEquals(RoutingSummary.Custom, routingSummaryKey(null, presetLoaded = true))
    }

    @Test fun summaryIsCustomForRulesMatchingNoPreset() {
        assertEquals(RoutingSummary.Custom, routingSummaryKey(preset = null, presetLoaded = true))
    }

    @Test fun summaryIsPresetForEveryNamedPreset() {
        RoutingType.entries.forEach { type ->
            assertEquals(RoutingSummary.Preset, routingSummaryKey(type, presetLoaded = true), type.name)
        }
    }

    @Test fun otherCountriesAreHiddenUntilAsked() {
        val short = routingChoices(RoutingType.WHITE_RUSSIA, presetLoaded = true, allCountries = false)
        assertEquals(
            listOf(RoutingType.WHITE_RUSSIA, RoutingType.GLOBAL).toSet(),
            short.map { it.type }.toSet(),
        )
        assertEquals(RULE_PRESETS, routingChoices(RoutingType.WHITE_RUSSIA, true, allCountries = true).map { it.type })
    }

    @Test fun customRulesStayInTheShortList() {
        val short = routingChoices(preset = null, presetLoaded = true, allCountries = false)
        assertEquals(null, short.first().type)
        assertEquals(3, short.size)
    }
}
