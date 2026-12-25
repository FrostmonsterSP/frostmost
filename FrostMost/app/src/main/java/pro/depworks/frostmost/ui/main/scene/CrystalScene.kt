package pro.depworks.frostmost.ui.main.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** The same seed gives the same numbers on every device and in every run; `kotlin.random` promises neither. */
internal class SceneRandom(private var state: Int) {
    fun next(): Float {
        state += 0x6D2B79F5
        var t = (state xor (state ushr 15)) * (1 or state)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toFloat() / 4294967296f
    }
}

/** The pattern of one crystal: where its branches leave an arm and how long they are, as shares of the arm. */
internal class CrystalForm(seed: Int) {
    val branchAt: FloatArray
    val branchLength: FloatArray
    val ring: Float
    val pointed: Boolean

    init {
        val random = SceneRandom(seed)
        val count = 4 + floor(random.next() * 2).toInt()
        branchAt = FloatArray(count)
        branchLength = FloatArray(count)
        for (i in 0 until count) {
            branchAt[i] = 0.33f + 0.55f * (i / (count - 1f)) + (random.next() - 0.5f) * 0.05f
            branchLength[i] = (0.2f + 0.27f * random.next()) * (1.12f - branchAt[i]) * 1.25f + 0.05f
        }
        ring = 0.4f + 0.14f * random.next()
        pointed = random.next() > 0.5f
    }
}

private val SIXTH = (PI / 3).toFloat()

/** "Crystal": a pattern of the subscription's own that grows from the logo; at a break one arm stays short. */
internal class CrystalScene(width: Float, height: Float, seed: Int) : SceneDrawing {
    private val unit = height / sceneVisibleUnits(HomeSceneKind.CRYSTAL, height)
    private val middle = Offset(width / 2, height / 2)
    private val glow = SceneGlow(123f * unit, 123f * unit, 0.7f)
    private val main = Crystal(middle, 104f * unit, CrystalForm(seed), isMain = true)
    private val small = buildList {
        val random = SceneRandom(seed * 7 + 3)
        val count = (width / unit / 62f).roundToInt()
        for (i in 0 until count) {
            val x = (i + 0.5f) / count * width + (random.next() - 0.5f) * 24f * unit
            val y = (if (i % 2 == 1) 0.2f else 0.8f) * height + (random.next() - 0.5f) * 34f * unit
            if (hypot(x - middle.x, y - middle.y) > 122f * unit) {
                val radius = (13f + random.next() * 15f) * unit
                add(Crystal(Offset(x, y), radius, CrystalForm(floor(random.next() * 1e6f).toInt()), false) to random.next() * 60f)
            }
        }
    }
    private val ring = Stroke(2f * unit)

    override fun DrawScope.draw(frame: SceneFrame, ink: SceneInk) {
        with(glow) { draw(middle.x, middle.y, frame.lit * 0.75f) }
        val faint = ink.tone(0.17f, 0.26f, frame.lit)
        val faintPlate = ink.tone(0.07f, 0.07f, frame.lit)
        small.forEach { (crystal, angle) ->
            with(crystal) { draw(mix(0.5f, 1f, frame.link), angle + frame.turn * 0.5f, faint, faint, faintPlate, frame, ink) }
        }
        val grown = mix(0.3f, 1f, frame.link) + frame.busy * sin(frame.time * 3f) * 0.035f
        with(main) {
            draw(
                grown, frame.turn, ink.tone(0.52f, 0.74f, frame.lit), ink.tone(1f, 1f, frame.lit),
                ink.tone(0.13f, 0.14f, frame.lit), frame, ink,
            )
        }
        if (frame.spark > 0f && frame.spark < 1f) {
            drawCircle(Color.White, mix(20f, 170f, frame.spark) * unit, middle, (1 - frame.spark) * 0.6f, ring)
        }
        with(ink) { medallion(middle, 21f * unit) }
    }

    private class Crystal(val at: Offset, val radius: Float, val form: CrystalForm, val isMain: Boolean) {
        private val weight = radius / 104f
        private val hexagon = Path().apply {
            for (i in 0 until 6) {
                val a = i * SIXTH - SIXTH * 1.5f
                if (i == 0) moveTo(cos(a), sin(a)) else lineTo(cos(a), sin(a))
            }
            close()
        }
        /** The end of an arm: a small rhombus of unit size, stretched into place. */
        private val rhombus = Path().apply {
            moveTo(-1f, 0f); lineTo(0f, -0.8f); lineTo(1.25f, 0f); lineTo(0f, 0.8f); close()
        }

        fun DrawScope.draw(grown: Float, rotation: Float, line: Color, bright: Color, plate: Color, frame: SceneFrame, ink: SceneInk) =
            withTransform({
                translate(at.x, at.y)
                rotate(rotation, Offset.Zero)
            }) {
                val inner = radius * form.ring * (grown / form.ring).coerceIn(0f, 1f)
                withTransform({ scale(inner, inner, Offset.Zero) }) { drawPath(hexagon, plate) }
                for (i in 0 until 6) withTransform({ rotate(i * 60f - 90f, Offset.Zero) }) {
                    arm(grown, if (isMain && i == 1) frame.error else 0f, line, bright, frame, ink)
                }
            }

        private fun DrawScope.arm(grown: Float, broken: Float, line: Color, bright: Color, frame: SceneFrame, ink: SceneInk) {
            val q = mix(grown, max(0.34f, grown * 0.48f), broken)
            val light = if (isMain && frame.spark > 0f && frame.spark < 1f) frame.spark * 1.35f else -9f
            fun tint(share: Float) = if (abs(light - share) < 0.16f) bright else line
            drawLine(tint(q * 0.9f), Offset.Zero, Offset(radius * q, 0f), 5.4f * weight, StrokeCap.Round)
            for (b in form.branchAt.indices) {
                val share = form.branchAt[b]
                val v = easeOutCubic(((q - share) / 0.17f).coerceIn(0f, 1f))
                if (v <= 0f) continue
                val x = radius * share
                val length = form.branchLength[b] * radius * v
                val end = x + cos(SIXTH) * length
                val y = sin(SIXTH) * length
                drawLine(tint(share), Offset(x, 0f), Offset(end, y), 3.8f * weight, StrokeCap.Round)
                drawLine(tint(share), Offset(x, 0f), Offset(end, -y), 3.8f * weight, StrokeCap.Round)
            }
            val side = ((minOf(q, grown) - form.ring) / 0.16f).coerceIn(0f, 1f)
            if (side > 0f) {
                val r = radius * form.ring
                drawLine(line, Offset(r, 0f), Offset(mix(r, cos(SIXTH) * r, side), sin(SIXTH) * r * side), 3.2f * weight, StrokeCap.Round)
            }
            val marked = broken > 0.01f
            val z = if (marked) 1f else ((q - 0.93f) / 0.07f).coerceIn(0f, 1f)
            if (z <= 0f) return
            val size = (if (marked) 7f else if (form.pointed) 6.5f else 5f) * weight * z
            withTransform({
                translate(radius * q, 0f)
                scale(size, size, Offset.Zero)
            }) { drawPath(rhombus, if (marked) ink.error(frame.danger) else tint(1f)) }
        }
    }
}
