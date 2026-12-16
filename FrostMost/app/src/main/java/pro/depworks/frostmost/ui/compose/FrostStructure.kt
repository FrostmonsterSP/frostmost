package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R

/**
 * Structural primitives shared by every screen: the section title, the pinned save bar of an editor
 * and the note of an empty list. Card groups live in `Components.kt`, settings rows in
 * `SettingsItem.kt`.
 */

/**
 * The title above a card or a list. One style for settings, forms and lists, and always a heading,
 * so TalkBack can jump between sections.
 *
 * It takes `primary`, not `tertiary`: the tertiary tone of this scheme is the green that means
 * "connected" elsewhere in the app.
 */
@Composable
fun FrostSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(horizontal = FrostSpacing.xs)
            .semantics { heading() },
    )
}

/**
 * The pinned bar of an editor. Save is its only action: deleting sits in the top bar, away from the
 * button the thumb aims at.
 *
 * The insets pad the inside of the plate, so the plate itself reaches the screen edge, and the IME
 * is one of them: with the keyboard open the bar rides above it and the form can be saved without
 * closing the keyboard. A window too short for both (a phone on its side) keeps the bar under the
 * keyboard instead, because the field being typed into matters more. The scaffold's `innerPadding` then already includes the keyboard, so the
 * form must call `consumeWindowInsets(innerPadding)` before its own `imePadding()`.
 */
@Composable
fun FrostSaveBar(onSave: () -> Unit) {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val bars = WindowInsets.navigationBars
    val insets = if (windowHeight < MIN_HEIGHT_OVER_IME) bars else bars.union(WindowInsets.ime)
    FrostSurface(
        colors = frostCardColors(),
        modifier = Modifier.fillMaxWidth(),
        // The bar is the screen edge, not a card resting on it.
        shape = RectangleShape,
    ) {
        FrostPrimaryButton(
            label = stringResource(R.string.acc_save),
            onClick = onSave,
            modifier = Modifier
                .windowInsetsPadding(insets)
                .padding(horizontal = FrostSpacing.screenH, vertical = FrostSpacing.m)
                .fillMaxWidth(),
            icon = painterResource(R.drawable.ic_fab_check),
        )
    }
}

/** Below this the keyboard, the top bar and the save bar leave less than one field of the form. */
private val MIN_HEIGHT_OVER_IME = 480.dp

/** One quiet line instead of a blank page, so an empty list or search result says what it is. */
@Composable
fun FrostEmptyNote(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = FrostSpacing.xxl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.frost_empty_list),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
