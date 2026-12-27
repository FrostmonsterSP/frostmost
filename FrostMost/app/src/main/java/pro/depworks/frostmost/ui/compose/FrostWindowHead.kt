package pro.depworks.frostmost.ui.compose

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import pro.depworks.frostmost.R

/** The peaks of [frostRidge]: the distance of the top from the end, half the width and the height, in heights of the head. */
private val RIDGE = listOf(Triple(3.5f, 0.9f, 0.52f), Triple(0.55f, 0.95f, 0.62f), Triple(2.1f, 1.45f, 0.92f))

private const val RIDGE_LIGHT = 0.04f
private const val RIDGE_SHADE = 0.06f

/**
 * The mountains of the home screen at the foot of a window that is filled with the accent as a whole. They are as wide as
 * the window and never higher than half of it. A text, on a plate of the home screen too, stays readable over either face
 * ([RANGE_LIGHT] with that plate is 4.68:1 on the palest accent), so no two of them lie over each other.
 */
internal fun Modifier.frostRange(): Modifier = drawWithCache {
    val unit = minOf(size.width, size.height * 0.5f / RANGE_TOP)
    val light = Path()
    val shade = Path()
    val front = Path()
    // From the front one: each next hides behind those before it.
    for ((top, half, height) in RANGE) {
        val x = size.width * top
        val high = unit * height
        val wide = size.width * half
        val edge = listOf(x + wide * 0.10f to 0.64f, x - wide * 0.06f to 0.38f, x + wide * 0.18f to 0f)
        val whole = Path().apply {
            moveTo(x, size.height - high)
            lineTo(x + wide, size.height)
            lineTo(x - wide, size.height)
            close()
        }
        for ((path, foot) in listOf(light to x - wide, shade to x + wide)) {
            val face = Path().apply {
                moveTo(x, size.height - high)
                for ((at, share) in edge) lineTo(at, size.height - high * share)
                lineTo(foot, size.height)
                close()
            }
            path.addPath(Path.combine(PathOperation.Difference, face, front))
        }
        front.addPath(whole)
    }
    onDrawBehind {
        drawPath(light, Color.White, RANGE_LIGHT)
        drawPath(shade, Color.Black, RANGE_SHADE)
    }
}

/** The peaks of [frostRange]: the place of the top and half the width in widths of the window, and the height. */
private val RANGE = listOf(Triple(0.52f, 0.44f, 0.54f), Triple(0.88f, 0.30f, 0.40f), Triple(0.14f, 0.32f, 0.34f))
private const val RANGE_TOP = 0.54f

internal const val RANGE_LIGHT = 0.05f
private const val RANGE_SHADE = 0.12f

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
