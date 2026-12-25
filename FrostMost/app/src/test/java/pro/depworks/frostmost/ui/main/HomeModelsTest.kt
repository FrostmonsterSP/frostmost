package pro.depworks.frostmost.ui.main

import java.time.Instant
import pro.depworks.frostmost.R
import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartFailure
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import pro.depworks.frostmost.dto.GroupMapItem
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.dto.entities.SubscriptionItem
import pro.depworks.frostmost.dto.entities.SubscriptionUsageInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pro.depworks.frostmost.ui.compose.FROST_MUTED_ALPHA
import kotlin.math.pow

class HomeModelsTest {

    private fun info(
        web: String? = null,
        support: String? = null,
        expired: Boolean = false,
        exhausted: Boolean = false,
    ) = SubscriptionInfoUiModel(
        title = null,
        usedBytes = if (exhausted) 100 else 0,
        totalBytes = 100,
        trafficFraction = if (exhausted) 1f else 0f,
        expireMillis = if (expired) 1L else null,
        expired = expired,
        supportUrl = support,
        webPageUrl = web,
    )

    private fun card(
        web: String? = null,
        support: String? = null,
        isManual: Boolean = false,
        expired: Boolean = false,
        exhausted: Boolean = false,
    ) = HomeCard(
        id = "g",
        name = "g",
        info = if (isManual) null else info(web, support, expired, exhausted),
        isManual = isManual,
        announce = null,
        accent = 0,
    )

    private fun expired() = card(expired = true)

    private fun contrastWithWhite(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val l = 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        return 1.05 / (l + 0.05)
    }

    /** WCAG 2.1 contrast of two fully opaque colours; the threshold is never rounded up. */
    private fun contrast(a: Long, b: Long): Double {
        fun luminance(argb: Long): Double {
            fun channel(shift: Int): Double {
                val c = ((argb shr shift) and 0xFF) / 255.0
                return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        }
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test fun hidesActionsWithoutData() {
        assertEquals(listOf(HomeAction.UPDATE, HomeAction.SUPPORT), homeActions(card(support = "s")))
        assertEquals(
            listOf(HomeAction.UPDATE, HomeAction.CABINET, HomeAction.SUPPORT),
            homeActions(card(web = "w", support = "s")),
        )
        assertEquals(emptyList<HomeAction>(), homeActions(card(isManual = true)))
    }

    @Test fun theActionThatSolvesAProblemIsHighlighted() {
        val both = card(web = "w", support = "s", expired = true)
        assertEquals(setOf(HomeAction.CABINET), highlightedActions(both, updateFailed = false))
        assertEquals(setOf(HomeAction.CABINET, HomeAction.UPDATE), highlightedActions(both, updateFailed = true))
        assertEquals(setOf(HomeAction.SUPPORT), highlightedActions(card(support = "s", exhausted = true), false))
        // Nothing to point at, and nothing to complain about.
        assertEquals(emptySet<HomeAction>(), highlightedActions(card(expired = true), false))
        assertEquals(emptySet<HomeAction>(), highlightedActions(card(web = "w", support = "s"), false))
        assertEquals(setOf(HomeAction.UPDATE), highlightedActions(card(), updateFailed = true))
        assertEquals(emptySet<HomeAction>(), highlightedActions(card(isManual = true), updateFailed = true))
    }

    @Test fun trafficIsExhaustedOnlyAgainstAQuota() {
        assertTrue(card(exhausted = true).trafficExhausted)
        assertFalse(card().trafficExhausted)
        assertFalse(card(isManual = true).trafficExhausted)
    }

    @Test fun rememberedServerFallsBackToFirst() {
        assertEquals("b", resolveServerForSubscription("b", listOf("a", "b")))
        assertEquals("a", resolveServerForSubscription("gone", listOf("a", "b")))
        assertEquals("a", resolveServerForSubscription(null, listOf("a", "b")))
        assertNull(resolveServerForSubscription("gone", emptyList(), current = "b"))
        assertEquals("a", resolveServerForSubscription(null, listOf("a", "b"), current = "b"))
        assertEquals("b", resolveServerForSubscription("gone", listOf("a", "b"), current = "b"))
        assertEquals("b", resolveServerForSubscription("b", listOf("a", "b"), current = "a"))
        assertEquals("b", resolveServerForSubscription(null, listOf("b", "a"), current = "gone"))
    }

    @Test fun firstRunOnlyWhenNothingToConnect() {
        assertTrue(shouldShowFirstRun(emptyList(), 0))
        assertTrue(shouldShowFirstRun(listOf(card(isManual = true)), 0))
        assertFalse(shouldShowFirstRun(listOf(card(isManual = true)), 1))
        assertFalse(shouldShowFirstRun(listOf(card()), 0))
    }

    @Test fun deletedLastSubscriptionReturnsToFirstRunWithoutCrash() {
        val before = buildHomeCards(listOf(GroupMapItem("s1", "S")), mapOf("s1" to "https://x"), 0L)
        assertFalse(shouldShowFirstRun(before, 0))
        val after = buildHomeCards(emptyList(), emptyMap(), 0L)
        assertTrue(after.isEmpty())
        assertTrue(shouldShowFirstRun(after, 0))
    }

    @Test fun buildCardsSkipsAllGroupAndMarksManual() {
        val usage = SubscriptionUsageInfo(total = 100, expire = 1, webPageUrl = "w", announce = "hi")
        val cards = buildHomeCards(
            listOf(GroupMapItem("", "All"), GroupMapItem("m", "Manual"), GroupMapItem("s", "Sub", usage)),
            mapOf("m" to "", "s" to "https://x"),
            nowMillis = 5_000L,
        )
        assertEquals(listOf("m", "s"), cards.map { it.id })
        assertTrue(cards[0].isManual)
        assertNull(cards[0].info)
        assertFalse(cards[1].isManual)
        assertEquals("hi", cards[1].announce)
        assertTrue(cards[1].info!!.expired)
        // The accent follows the card's position among the real groups, not the group id.
        assertEquals(listOf(0, 1), cards.map { it.accent })
    }

    // ---------- Accent assignment ----------

    private fun group(id: String) = GroupMapItem(id, id)

    @Test fun firstOrOnlySubscriptionAlwaysGetsAccentZero() {
        assertEquals(0, accentFor(0))
        val only = buildHomeCards(listOf(group("s")), mapOf("s" to "https://x"), 0L)
        assertEquals(1, only.size)
        assertEquals(0, only[0].accent)
        // Ids that used to hash into the wine tone no longer decide the default.
        listOf("s", "a", "test", "sub", "anything").forEach { id ->
            val cards = buildHomeCards(listOf(group(id)), emptyMap(), 0L)
            assertEquals(0, cards[0].accent, "single subscription $id must be accent 0")
        }
        // The pseudo group "All" is not a card, so the first real group is still position 0.
        val withAll = buildHomeCards(listOf(group(""), group("s")), emptyMap(), 0L)
        assertEquals(listOf(0), withAll.map { it.accent })
    }

    @Test fun accentFollowsGroupOrderAndNotTheSelectedCard() {
        val groups = listOf(group("a"), group("b"), group("c"))
        val forward = buildHomeCards(groups, emptyMap(), 0L)
        assertEquals(listOf(0, 1, 2), forward.map { it.accent })
        // Same groups, same answer: no hash, no randomness, no dependence on call history.
        assertEquals(forward, buildHomeCards(groups, emptyMap(), 0L))
        // A different build of the very same list of groups yields the same accents.
        assertEquals(
            forward.map { it.id to it.accent },
            buildHomeCards(groups.toList(), emptyMap(), 0L).map { it.id to it.accent },
        )
    }

    @Test fun moreSubscriptionsThanColoursWrapAroundInsideThePalette() {
        val ids = (0 until HOME_ACCENTS.size * 3).map { "g$it" }
        val cards = buildHomeCards(ids.map(::group), emptyMap(), 0L)
        assertEquals(ids, cards.map { it.id })
        // Every card stays inside the palette and the sequence repeats by position.
        cards.forEachIndexed { index, card ->
            assertEquals(Math.floorMod(index, HOME_ACCENTS.size), card.accent, "card $index")
            assertTrue(card.accent in HOME_ACCENTS.indices)
            assertTrue(card.accent in HOME_ACCENTS_DARK.indices)
        }
    }

    @Test fun accentForWrapsAndTakesNegativePositions() {
        assertEquals(0, accentFor(0))
        assertEquals(1, accentFor(1))
        assertEquals(HOME_ACCENTS.size - 1, accentFor(HOME_ACCENTS.size - 1))
        assertEquals(0, accentFor(HOME_ACCENTS.size))
        assertEquals(1, accentFor(HOME_ACCENTS.size + 1))
        // Defensive: an index is never allowed to escape the palette bounds.
        assertTrue(accentFor(-1) in HOME_ACCENTS.indices)
        assertTrue(accentFor(HOME_ACCENTS.size * -7) in HOME_ACCENTS.indices)
    }

    @Test fun removingASubscriptionDoesNotRepaintTheOnesAfterIt() {
        val a = group("a")
        val b = group("b")
        val c = group("c")
        val before = buildHomeCards(listOf(a, b, c), emptyMap(), 0L)
        // Dropping the first group shifts the survivors, but each survivor keeps a valid accent and
        // the list order still decides it — never the id.
        val after = buildHomeCards(listOf(b, c), emptyMap(), 0L)
        assertEquals(listOf(0, 1), after.map { it.accent })
        assertEquals(before.drop(1).map { it.id }, after.map { it.id })
    }

    @Test fun accentsAreStableAndReadableWithWhite() {
        // The palette itself: every accent of both themes keeps white text readable.
        HOME_ACCENTS.forEach { assertTrue(contrastWithWhite(it) >= 4.5) }
        HOME_ACCENTS_DARK.forEach { assertTrue(contrastWithWhite(it) >= 4.5) }
    }

    // ---------- Home screen helpers ----------

    private fun status(
        running: Boolean = false,
        connecting: Boolean = false,
        recovering: Boolean = false,
        undo: Boolean = false,
        check: ServerCheck = ServerCheck.UNKNOWN,
        issue: ConnectionIssue? = null,
    ) = homeStatus(running, connecting, recovering, undo, check, issue)

    @Test fun homeStatusOrder() {
        val failed = ConnectionIssue.StartFailed(StartFailure.CORE_FAILED)
        assertEquals(HomeStatus.DISCONNECTED, status())
        assertEquals(HomeStatus.CONNECTING, status(connecting = true))
        assertEquals(HomeStatus.CONNECTING, status(running = true, connecting = true, check = ServerCheck.FAILED))
        assertEquals(HomeStatus.SWITCHING, status(running = true, connecting = true, undo = true))
        assertEquals(HomeStatus.SWITCHING, status(running = true, undo = true, check = ServerCheck.FAILED))
        assertEquals(HomeStatus.RECOVERING, status(running = true, recovering = true, check = ServerCheck.OK))
        assertEquals(HomeStatus.CHECKING, status(running = true, check = ServerCheck.CHECKING))
        assertEquals(HomeStatus.CONNECTED, status(running = true, check = ServerCheck.OK))
        // An app opened over a running VPN must not flash a check.
        assertEquals(HomeStatus.CONNECTED, status(running = true, check = ServerCheck.UNKNOWN))
        assertEquals(HomeStatus.UNREACHABLE, status(running = true, check = ServerCheck.FAILED))
        assertEquals(HomeStatus.FAILED, status(issue = failed))
        assertEquals(HomeStatus.NEEDS_PERMISSION, status(issue = ConnectionIssue.PermissionDenied))
        assertEquals(HomeStatus.LOST, status(issue = ConnectionIssue.Lost(LostReason.REVOKED)))
        // A running core has outlived the reason.
        assertEquals(HomeStatus.CONNECTED, status(running = true, issue = failed))
    }

    @Test fun onlyAnAnsweringServerLightsThePage() {
        assertEquals(listOf(HomeStatus.CONNECTED), HomeStatus.entries.filter { it.isLit })
    }

    @Test fun aTapOnTheCardDoesWhatItsStateSays() {
        val on = setOf(HomeStatus.DISCONNECTED, HomeStatus.FAILED, HomeStatus.LOST, HomeStatus.NEEDS_PERMISSION)
        HomeStatus.entries.forEach { status ->
            val expected = when (status) {
                in on -> HomeTap.TURN_ON
                HomeStatus.CONNECTING -> HomeTap.CANCEL
                else -> HomeTap.TURN_OFF
            }
            assertEquals(expected, homeTap(status), status.name)
            assertEquals(status !in on, homeSwitchOn(status), status.name)
        }
    }

    @Test fun theLineOffersWhatTheStateNeeds() {
        assertEquals(
            listOf(
                HomeLine.SERVERS, HomeLine.CANCEL, HomeLine.SERVERS, HomeLine.SERVERS, HomeLine.OTHER_SERVER,
                HomeLine.NETWORK_CHANGED, HomeLine.UNDO, HomeLine.REASON, HomeLine.ALLOW, HomeLine.REASON,
            ),
            HomeStatus.entries.map(::homeLine),
        )
    }

    @Test fun theAppsRowNamesTheModeAndItsSize() {
        assertEquals(HomeApps.All, homeApps(perApp = false, bypass = true, count = 5))
        assertEquals(HomeApps.Bypass(5), homeApps(perApp = true, bypass = true, count = 5))
        assertEquals(HomeApps.Only(3), homeApps(perApp = true, bypass = false, count = 3))
        assertEquals(HomeApps.NoneSelected(bypass = true), homeApps(perApp = true, bypass = true, count = 0))
        // The window keeps the mark on the chosen mode, the empty list included.
        assertEquals(HomeAppsMode.ALL, HomeApps.All.mode)
        assertEquals(HomeAppsMode.BYPASS, HomeApps.NoneSelected(bypass = true).mode)
        assertEquals(HomeAppsMode.ONLY, HomeApps.NoneSelected(bypass = false).mode)
        assertEquals(HomeAppsMode.ONLY, HomeApps.Only(3).mode)
    }

    @Test fun anOpenedMessageIsReadUntilItsTextChanges() {
        fun unread(text: String?, hash: Int?) = buildHomeCards(
            listOf(GroupMapItem("s", "S", usageInfo = SubscriptionUsageInfo(announce = text), readAnnounceHash = hash)),
            mapOf("s" to "https://x"), 0L,
        ).single().announceUnread
        assertTrue(unread("works", null))
        assertFalse(unread("works", "works".hashCode()))
        assertTrue(unread("works again", "works".hashCode()))
        assertFalse(unread(null, null))
        assertFalse(unread(" ", null))
    }

    @Test fun thePageShowsAMessageUntilItIsClosedOrRead() {
        fun shown(text: String?, hash: Int?) = buildHomeCards(
            listOf(GroupMapItem("s", "S", usageInfo = SubscriptionUsageInfo(announce = text), readAnnounceHash = hash)),
            mapOf("s" to "https://x"), 0L,
        ).single()
        assertEquals("works", shown("works", null).pageMessage)
        assertNull(shown("works", "works".hashCode()).pageMessage)
        // The card still has the text for its "i".
        assertEquals("works", shown("works", "works".hashCode()).announce)
        assertEquals("works again", shown("works again", "works".hashCode()).pageMessage)
        assertNull(shown(null, null).pageMessage)
    }

    @Test fun theUpdateButtonTellsTheResultItself() {
        assertEquals(R.string.home_action_update, homeUpdateLabelRes(failed = false, progress = null))
        assertEquals(R.string.home_import_retry, homeUpdateLabelRes(failed = true, progress = null))
        assertEquals(R.string.home_action_updating, homeUpdateLabelRes(true, UpdateProgress("g", done = false)))
        assertEquals(R.string.home_action_updated, homeUpdateLabelRes(false, UpdateProgress("g", done = true)))
    }

    @Test fun theReasonDecidesWhatToOfferFirst() {
        fun remedy(reason: StartFailure, canUpdate: Boolean = true) =
            issueRemedy(ConnectionIssue.StartFailed(reason), canUpdate)
        assertEquals(IssueRemedy.CHOOSE_SERVER, remedy(StartFailure.NO_SERVER))
        assertEquals(IssueRemedy.UPDATE_AND_RETRY, remedy(StartFailure.CONFIG_INVALID))
        // A manual group has nothing to update.
        assertEquals(IssueRemedy.RETRY, remedy(StartFailure.CONFIG_INVALID, canUpdate = false))
        assertEquals(IssueRemedy.RETRY, remedy(StartFailure.TIMEOUT))
        assertEquals(IssueRemedy.TURN_ON, issueRemedy(ConnectionIssue.Lost(LostReason.REVOKED), true))
    }

    @Test fun theReportForSupportHoldsOnlyTheVersionTheModeAndTheReason() {
        assertEquals(
            "FrostMost 1.0.2\nAndroid 14 (API 34)\nMode: VPN\nReason: START/CONFIG_INVALID\nTime: 1970-01-01T00:00:00Z",
            issueReport(
                ConnectionIssue.StartFailed(StartFailure.CONFIG_INVALID), "1.0.2", "14", 34, "VPN", Instant.EPOCH,
            ),
        )
    }

    @Test fun displayedCardFallsBackWhenSelectionIsNotACard() {
        val cards = listOf("a", "b").map { card().copy(id = it) }
        assertEquals("b", displayedCardId(cards, "b"))
        assertEquals("a", displayedCardId(cards, ""))
        assertEquals("a", displayedCardId(cards, "removed"))
        assertNull(displayedCardId(emptyList(), "a"))
    }

    @Test fun subscriptionUrlsComeFromTheSameLoad() {
        val subs = listOf(
            SubscriptionCache("s", SubscriptionItem(url = "https://x")),
            SubscriptionCache("m", SubscriptionItem()),
        )
        val urls = subscriptionUrls(subs)
        assertEquals(mapOf("s" to "https://x", "m" to ""), urls)
        val groups = listOf(GroupMapItem("s", "S"), GroupMapItem("m", "M"))
        val cards = buildHomeCards(groups, urls, 0L)
        assertFalse(cards.first { it.id == "s" }.isManual)
        assertTrue(cards.first { it.id == "m" }.isManual)
        assertTrue(subscriptionUrls(emptyList()).isEmpty())
    }

    @Test fun updateFailedDateHidesUnknown() {
        assertEquals(1234L, updateFailedDate(UpdateFailed("g", 1234L)))
        assertNull(updateFailedDate(UpdateFailed("g", -1L)))
        assertNull(updateFailedDate(UpdateFailed("g", 0L)))
    }

    @Test fun whiteTextReadableOnOverlayOverEveryAccent() {
        (HOME_ACCENTS + HOME_ACCENTS_DARK).forEach { accent ->
            fun mix(shift: Int): Long {
                val c = (accent shr shift) and 0xFF
                return Math.round(c + (255 - c) * HOME_ON_ACCENT_OVERLAY.toDouble())
            }
            val blended = 0xFF000000 or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
            assertTrue(contrastWithWhite(blended) >= 4.5, "accent ${accent.toString(16)}")
        }
    }

    @Test fun bothPalettesKeepWhiteReadable() {
        HOME_ACCENTS.forEach { assertTrue(contrastWithWhite(it) >= 4.5, "light accent ${it.toString(16)}") }
        HOME_ACCENTS_DARK.forEach { assertTrue(contrastWithWhite(it) >= 4.5, "dark accent ${it.toString(16)}") }
        assertEquals(HOME_ACCENTS.size, HOME_ACCENTS_DARK.size)
    }

    @Test fun accentColorPicksThePaletteOfTheTheme() {
        // Both palettes are checked index by index, so a swapped or missing entry is named.
        for (accent in HOME_ACCENTS.indices) {
            assertEquals(HOME_ACCENTS[accent], accentColor(accent, dark = false), "light accent $accent")
            assertEquals(HOME_ACCENTS_DARK[accent], accentColor(accent, dark = true), "dark accent $accent")
        }
        // A stored accent stays valid when a palette later shrinks.
        assertEquals(HOME_ACCENTS[0], accentColor(HOME_ACCENTS.size, dark = false))
        assertEquals(HOME_ACCENTS_DARK[0], accentColor(-HOME_ACCENTS_DARK.size, dark = true))
        // A position (what buildHomeCards stores now) also stays in range for any group count.
        (0 until HOME_ACCENTS.size * 2).forEach { assertTrue(accentFor(it) in HOME_ACCENTS.indices) }
    }

    @Test fun homeGroupResolvesAllAndMissingToARealGroup() {
        val ids = listOf("", "a", "b")
        assertEquals("b", resolveHomeGroup(ids, "b", null))
        assertEquals("b", resolveHomeGroup(ids, "b", "a"))
        assertEquals("b", resolveHomeGroup(ids, "", "b"))
        assertEquals("a", resolveHomeGroup(ids, "", null))
        assertEquals("a", resolveHomeGroup(ids, "", "gone"))
        assertEquals("b", resolveHomeGroup(ids, "removed", "b"))
        assertEquals("a", resolveHomeGroup(ids, "removed", null))
        assertEquals("", resolveHomeGroup(listOf(""), "", null))
        assertEquals("", resolveHomeGroup(emptyList(), "x", "x"))
    }

    @Test fun menuKeepsEveryDestination() {
        assertEquals(
            MainDestination.entries.toSet(),
            menuModalGroups().flatMap { it.items }.mapNotNull { it.destination }.toSet(),
        )
    }

    // ---------- Accent page: the whole screen while the VPN is on ----------

    /** Compose `Color` back to packed ARGB; the accent tokens are not framework objects. */
    private fun argbOf(color: androidx.compose.ui.graphics.Color): Long =
        color.toArgb().toLong() and 0xFFFFFFFFL

    /**
     * The pixel a partly transparent white text lands on when it is drawn over [background]: the
     * foreground and its background are mixed, because WCAG measures composited pixels.
     */
    private fun whiteOn(alpha: Float, background: Long): Long {
        fun channel(shift: Int): Long {
            val bg = ((background shr shift) and 0xFF).toFloat()
            return Math.round(255f * alpha + bg * (1 - alpha)).toLong()
        }
        return 0xFF000000L or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * The card lights up as a whole block: same hue, one step brighter, still fully opaque.
     *
     * A translucent result would be the exact failure that once turned the accent page into a wash
     * (`Color(color.value.toLong())` rebuilds about 31% alpha), so opacity is asserted, not assumed.
     */
    @Test fun litCardIsALighterOpaqueStepOfTheSameAccent() {
        listOf(HOME_ACCENTS, HOME_ACCENTS_DARK).forEach { palette ->
            palette.forEach { accent ->
                val rest = homeCardHighlight(Color(accent), connected = false)
                val lit = homeCardHighlight(Color(accent), connected = true)

                // At rest the plate is the palette entry itself, with white on it.
                assertEquals(argbOf(Color(accent)), argbOf(rest.container))
                assertEquals(0xFFFFFFFFL, argbOf(rest.content))
                assertEquals(0xFFFFFFFFL, argbOf(lit.content))

                // Lit: opaque, and measurably lighter rather than merely different.
                assertEquals(0xFFL, (argbOf(lit.container) shr 24) and 0xFF)
                assertTrue(
                    contrastWithWhite(argbOf(lit.container)) != contrastWithWhite(argbOf(rest.container)),
                    "the lit card must differ from the resting one at ${accent.toString(16)}",
                )
                assertTrue(
                    luminanceOf(argbOf(lit.container)) > luminanceOf(argbOf(rest.container)),
                    "the lit card must be lighter at ${accent.toString(16)}",
                )
            }
        }
    }

    /** White text is the whole readable content of the card, so both states must clear AA. */
    @Test fun whiteTextClearsAaOnTheLitCardAtEveryAccent() {
        listOf(HOME_ACCENTS, HOME_ACCENTS_DARK).forEach { palette ->
            palette.forEach { accent ->
                listOf(false, true).forEach { on ->
                    val ratio = contrastWithWhite(argbOf(homeCardHighlight(Color(accent), on).container))
                    assertTrue(ratio >= 4.5, "white on ${accent.toString(16)} lit=$on is $ratio")
                }
            }
        }
    }

    /** Mixing towards white keeps full opacity even when the fraction is nonsense. */
    @Test fun mixingTowardsWhiteStaysOpaque() {
        listOf(-1f, 0f, 0.5f, 1f, 2f).forEach { fraction ->
            val mixed = Color(HOME_ACCENTS[0]).mixTowardsWhite(fraction)
            assertEquals(0xFFL, (argbOf(mixed) shr 24) and 0xFF)
        }
        assertEquals(argbOf(Color(HOME_ACCENTS[0])), argbOf(Color(HOME_ACCENTS[0]).mixTowardsWhite(0f)))
        assertEquals(0xFFFFFFFFL, argbOf(Color(HOME_ACCENTS[0]).mixTowardsWhite(1f)))
    }

    /** WCAG relative luminance of an opaque colour; used only to order two states of one accent. */
    private fun luminanceOf(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    @Test fun accentPageIsOffUnlessTheVpnRuns() {
        val off = homeAccentPage(Color(HOME_ACCENTS[0]), connected = false)
        assertFalse(off.onAccent)
        // Nothing is carried while it is off: a block cannot accidentally paint the accent.
        assertNull(off.accent)
        assertNull(off.content)
        assertNull(off.muted)

        val on = homeAccentPage(Color(HOME_ACCENTS[0]), connected = true)
        assertTrue(on.onAccent)
        assertEquals(HOME_ACCENTS[0], argbOf(on.accent!!))
        assertEquals(0xFFFFFFFFL, argbOf(on.content!!))
    }

    @Test fun recognizedAccentPageIsFullyOpaque() {
        // The regression this pins: the screen used to pass `accent.value.toLong()` (the colour's
        // float bits) and rebuild the colour from it. The high byte then came out 0x4F instead of
        // 0xFF, so the whole page was a ~31% wash over the neutral background and a connected VPN
        // visibly changed nothing. Every palette entry was affected, and only the alpha reveals it:
        // the RGB channels can still round-trip closely enough to look right in a unit test.
        (HOME_ACCENTS + HOME_ACCENTS_DARK).forEach { accent ->
            val page = homeAccentPage(Color(accent), connected = true)
            assertEquals(
                1f,
                page.accent!!.alpha,
                "page accent ${accent.toString(16)} must be fully opaque",
            )
            assertEquals(accent, argbOf(page.accent!!), "page accent ${accent.toString(16)} keeps its rgb")
            // The same trap, spelled out: the float-bit round trip is what broke it.
            assertTrue(
                Color(Color(accent).value.toLong()).alpha < 1f,
                "if this ever becomes 1f the trap has changed shape and the test needs rewriting",
            )
        }
    }

    @Test fun accentPageUsesTheOnAccentPairInBothPalettes() {
        // Both palettes, every entry: the pair is white and white-at-0.88 regardless of the accent.
        (HOME_ACCENTS + HOME_ACCENTS_DARK).forEach { accent ->
            val page = homeAccentPage(Color(accent), connected = true)
            assertEquals(0xFFFFFFFFL, argbOf(page.content!!), "content for ${accent.toString(16)}")
            assertEquals(1f, page.content!!.alpha, "content alpha for ${accent.toString(16)}")
            assertEquals(ACCENT_ON_PAGE_MUTED.alpha, page.muted!!.alpha, "muted alpha for ${accent.toString(16)}")
        }
    }

    @Test fun onAccentMutedIsDarkerThanTheNeutralMutedAlpha() {
        // 0.72 is measured against neutral surfaces; on the accents it falls to 3.92:1 (teal, dark),
        // which is why the accent pair needs its own larger value. Pinned so a "unify the two"
        // cleanup cannot pass silently.
        assertTrue(ACCENT_ON_PAGE_MUTED.alpha > FROST_MUTED_ALPHA)
    }

    @Test fun everyTextOnTheAccentedPageStaysReadable() {
        val mutedAlpha = ACCENT_ON_PAGE_MUTED.alpha
        (HOME_ACCENTS + HOME_ACCENTS_DARK).forEach { accent ->
            val page = homeAccentPage(Color(accent), connected = true)
            val background = argbOf(page.accent!!)
            // The page itself: on-accent and on-accent-muted, both measured against the accent.
            assertTrue(
                contrastWithWhite(background) >= 4.5,
                "on-accent on ${accent.toString(16)} is ${contrastWithWhite(background)}",
            )
            val muted = whiteOn(mutedAlpha, background)
            val mutedRatio = contrast(background, muted)
            assertTrue(
                mutedRatio >= 4.5,
                "on-accent-muted on ${accent.toString(16)} is $mutedRatio",
            )
            // A tile below the card: the 10% white overlay, with the same two foregrounds on it.
            fun mix(shift: Int): Long {
                val c = (background shr shift) and 0xFF
                return Math.round(c + (255 - c) * HOME_ON_ACCENT_OVERLAY.toDouble())
            }
            val plate = 0xFF000000L or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
            assertTrue(
                contrastWithWhite(plate) >= 4.5,
                "on-accent on the overlay over ${accent.toString(16)} is ${contrastWithWhite(plate)}",
            )
            val mutedOnPlate = contrast(plate, whiteOn(mutedAlpha, plate))
            assertTrue(
                mutedOnPlate >= 4.5,
                "on-accent-muted on the overlay over ${accent.toString(16)} is $mutedOnPlate",
            )
        }
    }

    @Test fun homeColorTransitionKeepsTextReadable() {
        fun ratio(text: Color, background: Color): Float {
            val foreground = text.compositeOver(background).luminance()
            val container = background.luminance()
            return (maxOf(foreground, container) + 0.05f) / (minOf(foreground, container) + 0.05f)
        }

        val accents = (HOME_ACCENTS + HOME_ACCENTS_DARK).map { Color(it) }
        assertTrue(accents.all(::supportsHomeAccentColors))
        assertFalse(supportsHomeAccentColors(Color.White))
        val backgrounds = accents + listOf(Color(0xFFF9F9FF), Color(0xFF111318))
        for (from in backgrounds) {
            for (to in backgrounds) {
                for (step in 0..20) {
                    val frame = lerp(from, to, step / 20f)
                    assertTrue(ratio(readableHomeText(Color.Black, frame), frame) >= 4.5f)
                    assertTrue(ratio(readableHomeText(ACCENT_ON_PAGE_MUTED, frame), frame) >= 4.5f)
                    if (supportsHomeAccentColors(frame)) {
                        val plate = frame.mixTowardsWhite(HOME_ON_ACCENT_OVERLAY)
                        assertTrue(ratio(ACCENT_ON_PAGE_MUTED, plate) >= 4.5f)
                    }
                }
            }
        }
    }

    @Test fun neutralSecondaryAlphaIsNotReusedOnTheAccentPage() {
        // FROST_MUTED_ALPHA (0.72) is measured against the neutral page: on the dark teal accent it
        // reaches only 3.92:1. The accented top bar therefore takes ACCENT_ON_PAGE_MUTED, and this
        // test fails if someone "simplifies" the two back into one alpha.
        val worstWithNeutralAlpha = (HOME_ACCENTS + HOME_ACCENTS_DARK)
            .minOf { accent -> contrast(accent, whiteOn(FROST_MUTED_ALPHA, accent)) }
        assertTrue(
            worstWithNeutralAlpha < 4.5,
            "FROST_MUTED_ALPHA unexpectedly holds on every accent ($worstWithNeutralAlpha)",
        )
        (HOME_ACCENTS + HOME_ACCENTS_DARK).forEach { accent ->
            val ratio = contrast(accent, whiteOn(ACCENT_ON_PAGE_MUTED.alpha, accent))
            assertTrue(ratio >= 4.5, "accent-pair line on ${accent.toString(16)} is $ratio")
        }
    }

    /**
     * A card that is not the shown one is a preview. It must not borrow the running VPN's state: a
     * neighbour painted "connected", or carrying the shown subscription's server under its own name,
     * is the one wrong reading the swipe pager can produce.
     */
    @Test fun aPreviewCardReportsNoConnection() {
        assertEquals(HomeStatus.DISCONNECTED, PREVIEW_CONNECTION.status)
        assertNull(PREVIEW_CONNECTION.serverName)
        assertNull(PREVIEW_CONNECTION.delayMillis)
    }
}
