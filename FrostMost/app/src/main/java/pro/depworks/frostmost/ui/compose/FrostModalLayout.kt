package pro.depworks.frostmost.ui.compose

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The decisions of [FrostModal] that depend on the window alone, kept apart from the composable so
 * they can be checked on the JVM.
 *
 * The threshold is the width of the app's window, not of the screen: a phone in a split screen or a
 * desktop window narrower than 600 dp gets the bottom form, a tablet the centred one.
 */
enum class FrostModalPlacement {
    Bottom,
    Center,

    /** Under the part of the page the window belongs to, over everything below it. */
    Top,
}

/** From this window width the modal opens in the centre and its items flow in two columns. */
internal val FROST_MODAL_CENTER_MIN_WIDTH: Dp = 600.dp

/** The widest a modal grows, in either placement. */
internal val FROST_MODAL_MAX_WIDTH: Dp = 560.dp

/** The tallest a modal grows, as a share of the app window's height; the rest stays visible as scrim. */
internal const val FROST_MODAL_MAX_HEIGHT_FRACTION = 0.9f

internal fun frostModalPlacement(windowWidth: Dp, alwaysCenter: Boolean): FrostModalPlacement =
    if (alwaysCenter || windowWidth >= FROST_MODAL_CENTER_MIN_WIDTH) FrostModalPlacement.Center
    else FrostModalPlacement.Bottom

/**
 * Whether the window is Material's bottom sheet, which a swipe down closes. A window with a text field never is, whether or
 * not the field is empty: a drag must not throw the text away, and one form for the whole life of the window keeps the
 * keyboard open at the first letter.
 */
internal fun frostModalIsSheet(placement: FrostModalPlacement, hasTextField: Boolean): Boolean =
    placement == FrostModalPlacement.Bottom && !hasTextField

internal fun frostModalColumns(windowWidth: Dp): Int =
    if (windowWidth >= FROST_MODAL_CENTER_MIN_WIDTH) 2 else 1

/**
 * What a modal is for. A confirmation is a question about one thing and sits in the centre on every
 * window. An input window holds text the user has not saved yet, so a stray tap on the scrim must
 * not throw it away: only ✕ and the system back close it.
 */
internal enum class FrostModalKind(val alwaysCenter: Boolean, val dismissOnScrimTap: Boolean) {
    Menu(alwaysCenter = false, dismissOnScrimTap = true),
    Choice(alwaysCenter = false, dismissOnScrimTap = true),
    Confirm(alwaysCenter = true, dismissOnScrimTap = true),
    Input(alwaysCenter = false, dismissOnScrimTap = false),
    Qr(alwaysCenter = false, dismissOnScrimTap = true),

    /** A text to read, opened by a control of the top bar. */
    Message(alwaysCenter = false, dismissOnScrimTap = true),
}

/** A window holding text the user typed keeps the scrim from closing it; any other window closes on it. */
internal fun frostModalKind(keepsInput: Boolean): FrostModalKind =
    if (keepsInput) FrostModalKind.Input else FrostModalKind.Menu

/**
 * Below this height the header (≈ 60 dp) and a button row (≈ 64 dp) would leave the content no room:
 * a phone in landscape with the keyboard up has about 130 dp. There they scroll with the content.
 */
internal val FROST_MODAL_PINNED_CHROME_MIN_HEIGHT: Dp = 280.dp

internal fun frostModalPinsChrome(availableHeight: Dp): Boolean =
    availableHeight >= FROST_MODAL_PINNED_CHROME_MIN_HEIGHT
