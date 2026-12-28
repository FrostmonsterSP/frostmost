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

/** The mark on its white plate, the medallion of the home picture, for a head filled with the accent. */
@Composable
internal fun FrostMedallion(modifier: Modifier = Modifier) {
    val accent = LocalFrostWindowColors.current?.accent ?: FROST_BRAND_LIGHT
    FrostSurface(FrostSurfaceColors(Color.White, accent), modifier.size(36.dp), FrostRadius.pill) {
        Icon(painterResource(R.drawable.ic_brand_mark), contentDescription = null, modifier = Modifier.align(Alignment.Center).size(22.dp))
    }
}
