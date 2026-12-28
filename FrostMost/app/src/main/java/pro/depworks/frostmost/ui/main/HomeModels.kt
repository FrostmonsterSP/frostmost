package pro.depworks.frostmost.ui.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import pro.depworks.frostmost.core.LostReason
import pro.depworks.frostmost.core.StartFailure
import pro.depworks.frostmost.dto.GroupMapItem
import pro.depworks.frostmost.dto.entities.SubscriptionCache
import pro.depworks.frostmost.ui.compose.FROST_MUTED_ON_ACCENT_ALPHA
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors

/**
 * Pure model of the home screen; no Android or Compose dependencies. Identity is by group id /
 * server GUID only.
 *
 * The one exception is the accent colour: [ACCENT_ON_PAGE] and [ACCENT_ON_PAGE_MUTED] are Compose
 * `Color` values. They are constants of the scheme rather than a theme lookup, so the only thing a
 * JVM test needs to read them is `toArgb()`, which does not touch the Android framework. Keeping
 * the pair here lets the screen and the contrast tests share one definition of `on-accent`.
 */
internal data class HomeCard(
    val id: String,
    val name: String,
    /** Null for a manual group or a subscription that published no account information. */
    val info: SubscriptionInfoUiModel?,
    val isManual: Boolean,
    val announce: String?,
    /** Whether the user has not opened this [announce] yet. */
    val announceUnread: Boolean = false,
    /** Index into [HOME_ACCENTS]. */
    val accent: Int,
)

internal enum class HomeAction { UPDATE, CABINET, SUPPORT }

/** Why there is no connection. It lives until the next start, another server or a connection made elsewhere. */
sealed interface ConnectionIssue {
    /** The VPN did not start; nothing is known about the server. */
    data class StartFailed(val reason: StartFailure) : ConnectionIssue
    /** The VPN was up and went down without the user asking for it. */
    data class Lost(val reason: LostReason) : ConnectionIssue
    data object PermissionDenied : ConnectionIssue
}

/** Update of group [groupId] failed; it concerns only that group's card. [lastUpdated] is -1 when unknown. */
data class UpdateFailed(val groupId: String, val lastUpdated: Long)

/** Stands for all subscriptions where one of them could be named. */
internal const val ALL_SUBSCRIPTIONS_ID = ""

/** The update of [groupId] the user asked for, [ALL_SUBSCRIPTIONS_ID] for all; [done] stays for a moment after a success. */
data class UpdateProgress(val groupId: String, val done: Boolean) {
    val isAll: Boolean get() = groupId == ALL_SUBSCRIPTIONS_ID
}

/** Selection older versions stored for their "All" group; it never becomes a card. */
private const val ALL_GROUP_ID = ""

internal fun buildHomeCards(
    groups: List<GroupMapItem>,
    urls: Map<String, String>,
    nowMillis: Long,
): List<HomeCard> = groups
    .filter { it.id != ALL_GROUP_ID }
    .mapIndexed { index, group ->
        val isManual = urls[group.id].isNullOrEmpty()
        val announce = if (isManual) null else group.usageInfo?.announce?.takeIf { it.isNotBlank() }
        HomeCard(
            id = group.id,
            name = group.remarks,
            info = if (isManual) null else group.usageInfo?.let { buildSubscriptionInfoUiModel(it, nowMillis) },
            isManual = isManual,
            announce = announce,
            announceUnread = announce != null && announce.hashCode() != group.readAnnounceHash,
            accent = accentFor(index),
        )
    }

/** Actions shown in the action row; absent data hides the action. A manual group has no actions. */
internal fun homeActions(card: HomeCard): List<HomeAction> {
    if (card.isManual) return emptyList()
    return buildList {
        add(HomeAction.UPDATE)
        if (card.info?.webPageUrl != null) add(HomeAction.CABINET)
        if (card.info?.supportUrl != null) add(HomeAction.SUPPORT)
    }
}

/** The quota is used up: the subscription will not work until the user pays, whatever the server says. */
internal val HomeCard.trafficExhausted: Boolean
    get() = info?.trafficFraction?.let { it >= 1f } == true

/**
 * Actions that solve a problem of this card: "Update" after a failed update, and the account, else support,
 * for a subscription that ended. Only actions the row shows are named, so a manual card has none.
 */
internal fun highlightedActions(card: HomeCard, updateFailed: Boolean): Set<HomeAction> {
    val shown = homeActions(card)
    return buildSet {
        if (updateFailed) add(HomeAction.UPDATE)
        if (card.info?.expired == true || card.trafficExhausted) {
            listOf(HomeAction.CABINET, HomeAction.SUPPORT).firstOrNull { it in shown }?.let(::add)
        }
    }.intersect(shown.toSet())
}

/** Status line of the card; locale-neutral, formatted by the UI. */
internal enum class HomeStatus {
    DISCONNECTED,
    CONNECTING,

    /** The core is up, but the server has not answered yet: the page must not promise a connection. */
    CHECKING,
    CONNECTED,
    UNREACHABLE,
    RECOVERING,
    SWITCHING,
    FAILED,
    NEEDS_PERMISSION,
    LOST,
}

/**
 * An open undo window wins, then a start or restart in flight, then a recovery, then what is known about
 * the server of a running core. The reasons of a stopped one come last.
 */
internal fun homeStatus(
    isRunning: Boolean,
    isConnecting: Boolean,
    isRecovering: Boolean,
    undoPending: Boolean,
    check: ServerCheck,
    issue: ConnectionIssue?,
): HomeStatus = when {
    undoPending -> HomeStatus.SWITCHING
    isConnecting -> HomeStatus.CONNECTING
    isRecovering -> HomeStatus.RECOVERING
    isRunning -> when (check) {
        ServerCheck.CHECKING -> HomeStatus.CHECKING
        ServerCheck.FAILED -> HomeStatus.UNREACHABLE
        ServerCheck.UNKNOWN, ServerCheck.OK -> HomeStatus.CONNECTED
    }
    else -> when (issue) {
        ConnectionIssue.PermissionDenied -> HomeStatus.NEEDS_PERMISSION
        is ConnectionIssue.StartFailed -> HomeStatus.FAILED
        is ConnectionIssue.Lost -> HomeStatus.LOST
        null -> HomeStatus.DISCONNECTED
    }
}

/** The page and the card take the accent only for a connection that works. */
internal val HomeStatus.isLit: Boolean get() = this == HomeStatus.CONNECTED

/** What a tap on the card does. */
internal enum class HomeTap { TURN_ON, TURN_OFF, CANCEL }

internal fun homeTap(status: HomeStatus): HomeTap = when (status) {
    HomeStatus.CONNECTING -> HomeTap.CANCEL
    HomeStatus.DISCONNECTED, HomeStatus.FAILED, HomeStatus.NEEDS_PERMISSION, HomeStatus.LOST -> HomeTap.TURN_ON
    HomeStatus.CHECKING, HomeStatus.CONNECTED, HomeStatus.UNREACHABLE, HomeStatus.RECOVERING, HomeStatus.SWITCHING ->
        HomeTap.TURN_OFF
}

/** Whether the card's single toggle node reports itself as on: anything that a tap would end. */
internal fun homeSwitchOn(status: HomeStatus): Boolean = homeTap(status) != HomeTap.TURN_ON

/** What the line under the status does. It names the server unless the state has something better to offer. */
internal enum class HomeLine { SERVERS, CANCEL, UNDO, OTHER_SERVER, NETWORK_CHANGED, REASON, ALLOW }

internal fun homeLine(status: HomeStatus): HomeLine = when (status) {
    HomeStatus.DISCONNECTED, HomeStatus.CHECKING, HomeStatus.CONNECTED -> HomeLine.SERVERS
    HomeStatus.CONNECTING -> HomeLine.CANCEL
    HomeStatus.UNREACHABLE -> HomeLine.OTHER_SERVER
    HomeStatus.RECOVERING -> HomeLine.NETWORK_CHANGED
    HomeStatus.SWITCHING -> HomeLine.UNDO
    HomeStatus.FAILED, HomeStatus.LOST -> HomeLine.REASON
    HomeStatus.NEEDS_PERMISSION -> HomeLine.ALLOW
}

/** Which apps use the VPN; the storage keys are the ones of the per-app screen. */
sealed interface HomeApps {
    data object All : HomeApps
    data class Bypass(val count: Int) : HomeApps
    data class Only(val count: Int) : HomeApps
    /** A mode is chosen, but no app: the VPN then takes everything. */
    data class NoneSelected(val bypass: Boolean) : HomeApps
}

internal val HomeApps.mode: HomeAppsMode
    get() = when (this) {
        HomeApps.All -> HomeAppsMode.ALL
        is HomeApps.Bypass -> HomeAppsMode.BYPASS
        is HomeApps.Only -> HomeAppsMode.ONLY
        is HomeApps.NoneSelected -> if (bypass) HomeAppsMode.BYPASS else HomeAppsMode.ONLY
    }

/** The three modes the user chooses from. */
enum class HomeAppsMode { ALL, BYPASS, ONLY }

internal fun homeApps(perApp: Boolean, bypass: Boolean, count: Int): HomeApps = when {
    !perApp -> HomeApps.All
    count == 0 -> HomeApps.NoneSelected(bypass)
    bypass -> HomeApps.Bypass(count)
    else -> HomeApps.Only(count)
}

/**
 * Card the home screen shows: the selected group when it is a card, else the first card (the selected
 * group can be one that was just removed), else null for an empty list.
 */
internal fun displayedCardId(cards: List<HomeCard>, selectedGroupId: String): String? =
    cards.firstOrNull { it.id == selectedGroupId }?.id ?: cards.firstOrNull()?.id

/**
 * Real group the home screen selects. An older version's "All" ("") or a removed group resolves to the
 * group holding the selected server, else the first real group; "" only when there is none.
 */
internal fun resolveHomeGroup(groupIds: List<String>, current: String, selectedServerGroup: String?): String {
    val real = groupIds.filter { it != ALL_GROUP_ID }
    return when {
        current != ALL_GROUP_ID && current in real -> current
        selectedServerGroup != null && selectedServerGroup in real -> selectedServerGroup
        else -> real.firstOrNull() ?: ALL_GROUP_ID
    }
}

/** Group id to subscription URL, taken from the same subscription load that builds the groups. */
internal fun subscriptionUrls(subscriptions: List<SubscriptionCache>): Map<String, String> =
    subscriptions.associate { it.guid to it.subscription.url }

/** Last successful update for the "not updated" note; null when unknown (-1 on "update all"), so no bogus date is shown. */
internal fun updateFailedDate(issue: UpdateFailed): Long? = issue.lastUpdated.takeIf { it > 0L }

/** A remembered choice can follow a replacement GUID after a refresh. Unremembered groups follow display order. */
internal fun resolveServerForSubscription(
    remembered: String?,
    groupGuids: List<String>,
    current: String? = null,
): String? = remembered?.takeIf { it in groupGuids }
    ?: current?.takeIf { remembered != null && it in groupGuids }
    ?: groupGuids.firstOrNull()

/** First run only when no subscription exists and there is no server to connect to. */
internal fun shouldShowFirstRun(cards: List<HomeCard>, serverCount: Int): Boolean =
    serverCount == 0 && cards.none { !it.isManual }

/**
 * Subscription colors, light theme. Every entry keeps white text at 4.5:1 or better, also over the
 * [HOME_ON_ACCENT_OVERLAY] scrim and over anything the sheet scrim can leave of the accent.
 *
 * The palette was re-picked around an equal readable distance instead of around darkness: the
 * previous wine `#8C1D40` and bronze `#7A4A00` were the heaviest tones and read as "alarm" rather
 * than as the identity of an ordinary subscription. Each entry now sits at the same point of the
 * white-on-accent scale (6.5:1), so no accent shouts louder than another and the hue alone carries
 * the difference.
 *
 * Brightness has a hard ceiling here and it is not a taste call. WCAG's sRGB switch sits at channel
 * value 10/255, so a lighter pastel (a rose-400 or amber-400 tone) drops white text below 4.5:1 on
 * its own hue — measured 3.26:1 for that attempt. The lever that does work is hue and saturation at a
 * fixed contrast distance, and that is what these values use.
 *
 * Worst case over both palettes and both backgrounds (bare accent and the 10% overlay plate) is
 * 4.93:1, up from 4.62:1 before, so the lightest accent here is still calmer than the darkest one
 * used to be.
 */
internal val HOME_ACCENTS: List<Long> = listOf(
    0xFF3D57B2, // indigo
    0xFF734B9D, // violet
    0xFF1F676F, // teal
    0xFF2C6944, // green
    0xFF93435E, // rose
    0xFF825228, // amber
)

/**
 * The same subscription colors for the dark theme: the light values are too dark to read as color on
 * a dark surface, these keep white text at 4.5:1 as well.
 *
 * Same hues as [HOME_ACCENTS], one step deeper: on the near-black dark surface the lighter light-theme
 * values lose saturation against the accent page, which is why the dark entries keep more chroma.
 */
internal val HOME_ACCENTS_DARK: List<Long> = listOf(
    0xFF3550B8, // indigo
    0xFF6B4299, // violet
    0xFF14606A, // teal
    0xFF25603B, // green
    0xFF8C3A55, // rose
    0xFF7A4A18, // amber
)

/**
 * White overlay behind blocks drawn on an accent background: the mockup's calm "raised, not
 * shouted" tone. 12% already dropped white text to 4.9:1 on the teal accent, so it stays at 10%.
 */
internal const val HOME_ON_ACCENT_OVERLAY = 0.10f

/**
 * Accent index of the group at [position] in the card list. The first (or only) subscription is
 * always accent 0.
 *
 * It used to hash the group id, which made "the default accent" a lottery: one test subscription drew
 * the wine tone and that became what the app looked like out of the box. Position is stable for a
 * given `groups` order, and that order is the persisted subscription order, not the visible or
 * selected card — so adding, removing, or switching cards cannot repaint an unrelated card.
 *
 * More subscriptions than colours wrap around ([Math.floorMod]), so the index never leaves the
 * palette.
 */
internal fun accentFor(position: Int): Int = Math.floorMod(position, HOME_ACCENTS.size)

/** Accent index [accent] as a color, in the palette of the current theme. */
internal fun accentColor(accent: Int, dark: Boolean): Long =
    if (dark) HOME_ACCENTS_DARK[Math.floorMod(accent, HOME_ACCENTS_DARK.size)]
    else HOME_ACCENTS[Math.floorMod(accent, HOME_ACCENTS.size)]

// ---------- Accent page ----------

/**
 * How much white is mixed into the accent while the VPN is on: the card lifts from "the plain
 * accent" to "the accent, lit". It is a *lift of the same hue*, not a different colour, so the card
 * keeps the identity of its subscription and only gains the reading that says the tunnel is up.
 *
 * 0.16 was chosen at the light palette's darkest entries, which are the ones with the least room
 * before white text starts to lose contrast: it is a visible step on every hue, and white still
 * clears 4.5:1 at the worst accent in both palettes. Mixing this back towards white would erase the
 * step; mixing more would start to read as a pale card with a bright title.
 */
internal const val HOME_CARD_LIT_WHITE = 0.16f

/** `on-accent`: the foreground of anything drawn on a subscription accent. */
internal val ACCENT_ON_PAGE = androidx.compose.ui.graphics.Color.White

/**
 * `on-accent-muted`: the second line on an accent. 0.96 clears 4.5:1 on both backgrounds the line is
 * drawn on — the bare accent (6.15:1 at its worst, teal in the light palette) and the 10% overlay
 * plate a tile below the card paints (4.93:1 at its worst, violet in the light palette).
 *
 * Two published values were measured against the accent alone and are not enough here: the
 * scheme's 0.88 drops to 4.17:1 once the plate is behind it, and [FROST_MUTED_ALPHA]'s 0.72 is
 * measured against neutral surfaces and reaches only 3.92:1 on the old dark teal at all. 0.94 sits on
 * the limit exactly (4.50:1) and flips over a one-unit rounding, so this takes the step above it.
 *
 * `HomeModelsTest.everyTextOnTheAccentedPageStaysReadable` holds this number in place; lowering it
 * fails that test at the exact accent it breaks on.
 */
internal val ACCENT_ON_PAGE_MUTED = androidx.compose.ui.graphics.Color.White.copy(alpha = FROST_MUTED_ON_ACCENT_ALPHA)

/**
 * Whether the whole page — not just the hero card — is painted with the subscription accent.
 *
 * One flag for the entire tree: the page background, the blocks below the card and the status-bar
 * icons all read this, so a block can never be drawn on the wrong background. When it is false the
 * page keeps the scheme's own pair and nothing visible changes.
 */
internal data class HomeAccentPage(
    val onAccent: Boolean,
    /** The accent that fills the page, or null when the page keeps the scheme's background. */
    val accent: androidx.compose.ui.graphics.Color?,
    /** `on-accent`, or null when the page is not accented. */
    val content: androidx.compose.ui.graphics.Color?,
    /** `on-accent-muted`, or null when the page is not accented. */
    val muted: androidx.compose.ui.graphics.Color?,
)

/**
 * The card's own surface: what fills it, and the foreground everything on it is drawn in.
 *
 * At rest the card *is* its subscription accent — the palette entry as it comes. While the VPN is
 * on the same accent is lifted by [HOME_CARD_LIT_WHITE], so the whole plate brightens as one block
 * instead of only its status chip changing colour. Both states share [ACCENT_ON_PAGE]: the lift is
 * small enough that the white-text threshold holds at the darkest accent of each palette, which is
 * why one foreground covers the pair.
 *
 * Pure function on purpose: the composable feeds it the accent of the card's palette entry and the
 * theme, and `HomeModelsTest`/`ColourSchemeTest` assert the contrast of the result for every entry.
 */
internal fun homeCardHighlight(
    accent: androidx.compose.ui.graphics.Color,
    connected: Boolean,
): FrostSurfaceColors =
    FrostSurfaceColors(
        container = if (connected) accent.mixTowardsWhite(HOME_CARD_LIT_WHITE) else accent,
        content = ACCENT_ON_PAGE,
    )

/**
 * [fraction] of white mixed into this colour, alpha kept at full opacity.
 *
 * Compositing white *over* the accent, not interpolating the ARGB words: the alpha channel of an
 * opaque colour is 0xFF in both ends, so only the three channels move and the result can never come
 * out translucent — the failure that once turned the accent page into a wash.
 */
internal fun androidx.compose.ui.graphics.Color.mixTowardsWhite(
    fraction: Float,
): androidx.compose.ui.graphics.Color {
    val t = fraction.coerceIn(0f, 1f)
    return androidx.compose.ui.graphics.Color(
        red = red + (1f - red) * t,
        green = green + (1f - green) * t,
        blue = blue + (1f - blue) * t,
        alpha = 1f,
    )
}

/**
 * The page accent of one card. A connected VPN fills the whole page with the accent of the
 * subscription on screen: the accent is the identity of that subscription and the page already
 * shows nothing else it could tint.
 *
 * The accent arrives as a [androidx.compose.ui.graphics.Color], never as a packed Long: `Color.value`
 * is the colour's **float bits**, so `Color(color.value.toLong())` rebuilds a colour whose alpha
 * byte is that float's exponent (0x4F for every entry of the palette, about 31%) instead of 0xFF.
 * That turned the accent page into a near-transparent wash over the neutral background, which is
 * why a connected VPN left the page looking unaccented. Keep the type; do not add a Long overload.
 */
internal fun homeAccentPage(
    accent: androidx.compose.ui.graphics.Color,
    connected: Boolean,
): HomeAccentPage =
    if (!connected) HomeAccentPage(onAccent = false, accent = null, content = null, muted = null)
    else HomeAccentPage(
        onAccent = true,
        accent = accent,
        content = ACCENT_ON_PAGE,
        muted = ACCENT_ON_PAGE_MUTED,
    )

/** The accent plates use muted white over a translucent layer of white. */
internal fun supportsHomeAccentColors(background: Color): Boolean =
    hasHomeTextContrast(ACCENT_ON_PAGE_MUTED, background.mixTowardsWhite(HOME_ON_ACCENT_OVERLAY))

internal fun readableHomeText(preferred: Color, background: Color): Color = when {
    hasHomeTextContrast(preferred, background) -> preferred
    hasHomeTextContrast(Color.Black, background) -> Color.Black
    else -> Color.White
}

private fun hasHomeTextContrast(text: Color, background: Color): Boolean {
    val foreground = text.compositeOver(background).luminance()
    val container = background.luminance()
    return (maxOf(foreground, container) + 0.05f) / (minOf(foreground, container) + 0.05f) >= 4.5f
}

/** What the hero card shows about the connection; built by the screen from the UI state. */
internal data class HomeConnection(
    val status: HomeStatus,
    /** Selected server name and, when connected and measured, its delay; null when no server is resolved. */
    val serverName: String?,
    val delayMillis: Long?,
)

/**
 * The connection a card that is not the shown one reports: it knows nothing about the running VPN,
 * so it must not claim any of it. A preview reads "off" and carries
 * no server line of its own — showing the *shown* subscription's server under another
 * subscription's name was the one wrong reading this pager could produce.
 */
internal val PREVIEW_CONNECTION = HomeConnection(HomeStatus.DISCONNECTED, serverName = null, delayMillis = null)

/** String resource naming a routing preset; null is the "custom rules" state. */
@androidx.annotation.StringRes
internal fun routingPresetLabelRes(preset: pro.depworks.frostmost.enums.RoutingType?): Int = when (preset) {
    pro.depworks.frostmost.enums.RoutingType.GLOBAL -> pro.depworks.frostmost.R.string.home_rules_global
    pro.depworks.frostmost.enums.RoutingType.WHITE_RUSSIA -> pro.depworks.frostmost.R.string.home_rules_russia
    pro.depworks.frostmost.enums.RoutingType.WHITE_IRAN -> pro.depworks.frostmost.R.string.home_rules_iran
    pro.depworks.frostmost.enums.RoutingType.WHITE -> pro.depworks.frostmost.R.string.home_rules_china_white
    pro.depworks.frostmost.enums.RoutingType.BLACK -> pro.depworks.frostmost.R.string.home_rules_china_black
    null -> pro.depworks.frostmost.R.string.home_rules_custom
}

/** What a preset means for the user; null for own rules and for presets whose name says it. */
@androidx.annotation.StringRes
internal fun routingPresetNoteRes(preset: pro.depworks.frostmost.enums.RoutingType?): Int? = when (preset) {
    pro.depworks.frostmost.enums.RoutingType.GLOBAL -> pro.depworks.frostmost.R.string.home_rules_global_note
    pro.depworks.frostmost.enums.RoutingType.WHITE_RUSSIA -> pro.depworks.frostmost.R.string.home_rules_russia_note
    pro.depworks.frostmost.enums.RoutingType.WHITE_IRAN -> pro.depworks.frostmost.R.string.home_rules_iran_note
    pro.depworks.frostmost.enums.RoutingType.WHITE -> pro.depworks.frostmost.R.string.home_rules_china_white_note
    pro.depworks.frostmost.enums.RoutingType.BLACK -> pro.depworks.frostmost.R.string.home_rules_china_black_note
    null -> null
}
