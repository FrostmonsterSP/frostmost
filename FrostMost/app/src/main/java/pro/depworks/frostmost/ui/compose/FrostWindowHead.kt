package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R

/** The mark on its plate: a white one on the accent, like the medallion of the home picture, and an accent one on a neutral head. */
@Composable
internal fun FrostMedallion(modifier: Modifier = Modifier) {
    val window = LocalFrostWindowColors.current
    val accent = window?.accent ?: FROST_BRAND_LIGHT
    val colors = if (window?.onAccent == true) FrostSurfaceColors(Color.White, accent) else FrostSurfaceColors(accent, Color.White)
    FrostSurface(colors, modifier.size(36.dp), FrostRadius.pill) {
        Icon(painterResource(R.drawable.ic_brand_mark), contentDescription = null, modifier = Modifier.align(Alignment.Center).size(22.dp))
    }
}
