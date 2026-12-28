package pro.depworks.frostmost.ui.compose

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The FrostModal decisions that depend on the window alone: where it opens and how its items flow. */
class FrostModalLayoutTest {

    @Test
    fun narrowWindowOpensFromTheBottom() =
        assertEquals(FrostModalPlacement.Bottom, frostModalPlacement(599.dp, alwaysCenter = false))

    @Test
    fun wideWindowOpensInTheCentre() =
        assertEquals(FrostModalPlacement.Center, frostModalPlacement(600.dp, alwaysCenter = false))

    @Test
    fun confirmationIsCentredOnAPhone() =
        assertEquals(FrostModalPlacement.Center, frostModalPlacement(360.dp, FrostModalKind.Confirm.alwaysCenter))

    @Test
    fun itemsTakeTwoColumnsFrom600dp() {
        assertEquals(1, frostModalColumns(599.dp))
        assertEquals(2, frostModalColumns(600.dp))
    }

    @Test
    fun inputModalKeepsScrimDismissOff() = assertFalse(FrostModalKind.Input.dismissOnScrimTap)

    @Test
    fun everyOtherKindClosesOnScrim() =
        assertTrue(FrostModalKind.entries.filter { it != FrostModalKind.Input }.all { it.dismissOnScrimTap })

    @Test
    fun choiceFocusesTheSelectedOption() = assertEquals(2, choiceFocusIndex(listOf("a", "b", "c"), "c"))

    @Test
    fun choiceFocusesTheFirstWithoutSelection() = assertEquals(0, choiceFocusIndex(listOf("a", "b"), null))

    @Test
    fun choiceFocusesTheFirstWhenSelectionIsGone() = assertEquals(0, choiceFocusIndex(listOf("a", "b"), "z"))

    @Test
    fun disabledSelectionKeepsFocusOnTheFirstEnabledOption() {
        val options = listOf("custom", "global", "local")
        assertEquals(1, choiceFocusIndex(options, "custom") { it != "custom" })
        assertEquals(2, choiceFocusIndex(options, "local") { it != "custom" })
        assertEquals(1, choiceFocusIndex(options, null) { it != "custom" })
    }

    @Test
    fun choiceSkipsFocusWhenThereAreNoEnabledOptions() {
        assertEquals(-1, choiceFocusIndex(emptyList<String>(), null))
        assertEquals(-1, choiceFocusIndex(listOf("custom"), "custom") { false })
    }

    @Test
    fun formChoiceMarksTheCurrentValue() = assertEquals("tcp", formChoiceSelected(listOf("tcp", "udp"), "tcp"))

    @Test
    fun formChoiceMarksNothingForATypedValue() = assertNull(formChoiceSelected(listOf("tcp", "udp"), "quic"))

    @Test
    fun formChoiceMarksNothingForAnEmptyValue() = assertNull(formChoiceSelected(listOf("tcp", "udp"), ""))

    @Test
    fun aModalKeepingInputIgnoresTheScrim() = assertFalse(frostModalKind(keepsInput = true).dismissOnScrimTap)

    @Test
    fun aPlainModalClosesOnTheScrim() = assertTrue(frostModalKind(keepsInput = false).dismissOnScrimTap)

    @Test
    fun headerAndButtonsStayPinnedWithRoom() = assertTrue(frostModalPinsChrome(280.dp))

    @Test
    fun headerAndButtonsScrollAwayWhenTheKeyboardLeavesLittleRoom() = assertFalse(frostModalPinsChrome(279.dp))

    @Test
    fun onlyAPhoneWindowWithoutAFieldIsASheet() {
        assertTrue(frostModalIsSheet(FrostModalPlacement.Bottom, hasTextField = false))
        assertFalse(frostModalIsSheet(FrostModalPlacement.Bottom, hasTextField = true))
        assertFalse(frostModalIsSheet(FrostModalPlacement.Center, hasTextField = false))
        assertFalse(frostModalIsSheet(FrostModalPlacement.Top, hasTextField = false))
    }

    @Test
    fun theLastRowOfAGroupFillsItsLine() {
        assertEquals(listOf(1, 1, 2), frostGridSpans(count = 3, columns = 2))
        assertEquals(listOf(1, 1, 1, 1), frostGridSpans(count = 4, columns = 2))
        assertEquals(listOf(1, 1, 1), frostGridSpans(count = 3, columns = 1))
        assertEquals(emptyList<Int>(), frostGridSpans(count = 0, columns = 2))
    }
}
