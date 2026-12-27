package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R

/** The peaks of [frostRidge]: the distance of the top from the end, half the width and the height, in heights of the head. */
private val RIDGE = listOf(Triple(3.5f, 0.9f, 0.52f), Triple(0.55f, 0.95f, 0.62f), Triple(2.1f, 1.45f, 0.92f))

private const val RIDGE_LIGHT = 0.04f
private const val RIDGE_SHADE = 0.06f

/**
 * The mountains of the home screen as a quiet silhouette at the end of a head filled with the accent. White over every
 * overlap of two faces stays at the plates of the home screen, so a text over them is as readable as there.
 */
internal fun Modifier.frostRidge(): Modifier = drawWithCache {
    val unit = size.height
    val rtl = layoutDirection == LayoutDirection.Rtl
    fun x(fromEnd: Float) = if (rtl) fromEnd * unit else size.width - fromEnd * unit
    val light = Path()
    val shade = Path()
    for ((top, half, height) in RIDGE) {
        val y = unit * (1f - height)
        // A broken edge between the two faces, as the peaks of the picture have.
        val edge = listOf(top - half * 0.10f to 0.64f, top + half * 0.06f to 0.38f, top - half * 0.18f to 0f)
        for ((path, foot) in listOf(light to top + half, shade to top - half)) {
            path.moveTo(x(top), y)
            for ((at, share) in edge) path.lineTo(x(at), unit * (1f - height * share))
            path.lineTo(x(foot), unit)
            path.close()
        }
    }
    onDrawBehind {
        drawPath(light, Color.White, RIDGE_LIGHT)
        drawPath(shade, Color.White, RIDGE_SHADE)
    }
}

/** The mark on its white plate, the medallion of the home picture, for a head filled with the accent. */
@Composable
internal fun FrostMedallion(modifier: Modifier = Modifier) {
    val accent = LocalFrostWindowColors.current?.accent ?: FROST_BRAND_LIGHT
    FrostSurface(FrostSurfaceColors(Color.White, accent), modifier.size(36.dp), FrostRadius.pill) {
        Icon(painterResource(R.drawable.ic_brand_mark), contentDescription = null, modifier = Modifier.align(Alignment.Center).size(22.dp))
    }
}
