package pro.depworks.frostmost.ui.main

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R
import pro.depworks.frostmost.ui.compose.FrostModalScope
import pro.depworks.frostmost.ui.compose.FrostRadius
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors
import pro.depworks.frostmost.ui.compose.LocalFrostOnAccent

/** Two tiles stand side by side from this width, which grows with the font. */
private val TilesMinWidth = 280.dp

private val MenuIcon = 24.dp

/**
 * The menu of a narrow window, on the page of a branded window: the two commands are tiles like "Rules" and "Apps" of
 * the page, and the screens are plain lines of large type, with no plates and nothing between them.
 */
@Composable
internal fun FrostModalScope.HomeMenu(
    onUpdateAll: () -> Unit,
    onAdd: () -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    val items = menuModalGroups().flatMap { it.items }
    val screens = items.mapNotNull { it.destination }.map { it to stringResource(it.menuLabelRes) }
    val updateAll = stringResource(R.string.home_update_all)
    val add = stringResource(R.string.home_menu_add)
    val fit = rememberHomeTextFit()
    val type = MaterialTheme.typography
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val beside = maxWidth >= TilesMinWidth * LocalDensity.current.fontScale
        val tileWidth = if (beside) (maxWidth - FrostSpacing.s) / 2 else maxWidth
        val tileStyle = fit.shrunk(listOf(updateAll, add), type.titleMedium, tileWidth - FrostSpacing.l * 2, maxLines = 3) ?: type.titleMedium
        val lineWidth = maxWidth - MenuIcon - FrostSpacing.l
        val lineStyle = fit.shrunk(screens.map { it.second }, type.titleLarge, lineWidth, maxLines = 2) ?: type.titleLarge
        Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.m)) {
            val tiles: @Composable (Modifier) -> Unit = { place ->
                MenuTile(R.drawable.ic_refresh_24dp, updateAll, tileStyle, onUpdateAll, place.initialFocus(updateAll))
                MenuTile(R.drawable.ic_add_24dp, add, tileStyle, onAdd, place)
            }
            if (beside) {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(FrostSpacing.s)) {
                    tiles(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(FrostSpacing.s)) { tiles(Modifier.fillMaxWidth()) }
            }
            Column {
                screens.forEach { (screen, label) -> MenuLine(screen.iconRes, label, lineStyle, onClick = { onNavigate(screen) }) }
            }
        }
    }
}

@Composable
private fun MenuTile(@DrawableRes iconRes: Int, label: String, style: TextStyle, onClick: () -> Unit, modifier: Modifier) {
    RailButton(homePlateColors(LocalFrostOnAccent.current), onClick, modifier, FrostRadius.inner) {
        Column(Modifier.padding(FrostSpacing.l), verticalArrangement = Arrangement.spacedBy(FrostSpacing.m)) {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(MenuIcon))
            Text(label, style = style)
        }
    }
}

@Composable
private fun MenuLine(@DrawableRes iconRes: Int, label: String, style: TextStyle, onClick: () -> Unit) {
    // The icon stands in line with the tiles, and the plate of a press or the ring of the focus reaches past it.
    RailButton(
        FrostSurfaceColors(Color.Transparent, LocalContentColor.current), onClick,
        Modifier.fillMaxWidth().overhang(FrostSpacing.m), FrostRadius.tile,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = FrostSpacing.m, vertical = FrostSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FrostSpacing.l),
        ) {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(MenuIcon))
            Text(label, style = style)
        }
    }
}

/** Reaches [by] past both sides of its place, into the side padding of the window. */
private fun Modifier.overhang(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
