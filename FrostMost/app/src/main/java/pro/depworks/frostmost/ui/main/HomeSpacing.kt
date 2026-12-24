package pro.depworks.frostmost.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import pro.depworks.frostmost.ui.compose.FrostSpacing

/** The page height, at the normal text size, from which the home screen has its full gaps. */
private val HOME_ROOMY_HEIGHT = 760.dp

/** The page height at which the gaps are at their smallest. */
private val HOME_TIGHT_HEIGHT = 600.dp

/** 0 in a page with room for the full gaps, 1 in one that needs the smallest; see [homeGap]. */
internal val LocalHomeTightness = staticCompositionLocalOf { 0f }

/** Enlarged text takes the room of a smaller window, so it counts as one. */
internal fun homeTightness(pageHeight: Dp, fontScale: Float): Float =
    ((HOME_ROOMY_HEIGHT - pageHeight / fontScale) / (HOME_ROOMY_HEIGHT - HOME_TIGHT_HEIGHT)).coerceIn(0f, 1f)

/** A gap of the home screen: [roomy] in a tall window, down to [tight] in a low one. */
@Composable
internal fun homeGap(roomy: Dp, tight: Dp): Dp = lerp(roomy, tight, LocalHomeTightness.current)

/** The gap between two neighbouring blocks of the page. */
@Composable
internal fun homeBlockGap(): Dp = homeGap(FrostSpacing.cardGap, FrostSpacing.s)
