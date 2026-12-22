package org.bonchhub.community.core.winter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal class SnowSprites(density: Float) {
    private val flakes = Array(SOFTNESS_STEPS) { step ->
        val softness = MIN_SOFTNESS + (1 - MIN_SOFTNESS) * step / (SOFTNESS_STEPS - 1)
        Array(LOOKS) { look -> bitmap(FLAKE_PIXELS) { SnowMasks.flake(it, softness, look / LOOKS.toFloat()) } }
    }

    private val crystals: Array<Bitmap>
    val halo: Bitmap = bitmap(FLAKE_PIXELS, SnowMasks::halo)

    init {
        val size = ceil(SnowTuning.size(0.8f) * density).toInt().coerceIn(24, 128)
        crystals = Array(CRYSTALS) { i ->
            bitmap(size) { SnowMasks.crystal(it, branch = i / (CRYSTALS - 1f), tip = (i * 5 % CRYSTALS) / (CRYSTALS - 1f)) }
        }
    }

    fun of(flake: Flake): Bitmap =
        if (flake.isCrystal) crystals[pick(flake.look, CRYSTALS)] else soft(SnowTuning.softness(flake.z), flake.look)

    fun soft(softness: Float, look: Float): Bitmap {
        val step = (softness - MIN_SOFTNESS) / (1 - MIN_SOFTNESS) * (SOFTNESS_STEPS - 1)
        return flakes[step.roundToInt().coerceIn(0, SOFTNESS_STEPS - 1)][pick(look, LOOKS)]
    }

    private fun pick(share: Float, count: Int) = min((share * count).toInt(), count - 1)

    private inline fun bitmap(size: Int, mask: (Int) -> ByteArray): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        val coverage = mask(size)
        val stride = bitmap.rowBytes
        val padded = if (stride == size) coverage else ByteArray(stride * size).also { rows ->
            for (row in 0 until size) coverage.copyInto(rows, row * stride, row * size, (row + 1) * size)
        }
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(padded))
        bitmap.prepareToDraw()
        return bitmap
    }

    private companion object {
        const val FLAKE_PIXELS = 48
        const val LOOKS = 4
        const val CRYSTALS = 6
        const val SOFTNESS_STEPS = 4
        const val MIN_SOFTNESS = 0.5f
    }
}

internal class SnowPainter(private val density: Float) {
    private val matrix = Matrix()
    private val values = FloatArray(9).also { it[Matrix.MPERSP_2] = 1f }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val groundPath = Path()
    private var gradientTop = Float.NaN
    private var gradientDark = false

    fun draw(
        canvas: Canvas,
        snow: SnowSimulation,
        sprites: SnowSprites,
        mood: WinterMood,
        isDark: Boolean,
        groundY: Float,
        strength: Float,
    ) {
        val height = snow.height
        val flakes = snow.flakes
        for (i in flakes.indices) {
            val flake = flakes[i]
            val visibility = SnowLook.visibility(flake, mood, height, groundY) * strength
            if (visibility <= 0.01f) continue
            val cool = SnowLook.coolness(flake.y, mood, isDark, height, groundY)
            val alpha = flake.alpha * visibility * (1 - 0.15f * cool)
            val facing = cos(flake.tumble)
            val squash = if (flake.isCrystal) max(0.42f, abs(facing)) else 0.8f + 0.2f * abs(facing)
            stamp(canvas, sprites.of(flake), flake.x, flake.y, flake.size / 2, flake.spin, squash, tint(cool), alpha)
            if (flake.isCrystal && facing > 0.8f) {
                val glint = facing.pow(26) * (1 - 0.6f * cool)
                stamp(canvas, sprites.halo, flake.x, flake.y, flake.size / 2, 0f, 1f, WHITE, alpha * glint * 0.5f)
            }
        }
        if (mood != WinterMood.SCENE || groundY.isNaN()) return

        val speck = sprites.soft(0.7f, 0f)
        for (i in snow.dust.indices) {
            val dust = snow.dust[i]
            if (!dust.isAlive) continue
            val alpha = 0.9f * min(1f, 2 * (1 - dust.age / dust.life)) * strength
            stamp(canvas, speck, dust.x, dust.y, dust.size / 2, 0f, 1f, tint(SnowLook.coolness(dust.y, mood, isDark, height, groundY)), alpha)
        }
        drawGround(canvas, snow, groundY, isDark, strength)
    }

    private fun stamp(
        canvas: Canvas,
        sprite: Bitmap,
        x: Float,
        y: Float,
        radius: Float,
        spin: Float,
        squash: Float,
        color: Int,
        alpha: Float,
    ) {
        val scale = 2 * radius * density / sprite.width
        val c = cos(spin) * scale
        val s = sin(spin) * scale
        val half = sprite.width / 2f
        values[Matrix.MSCALE_X] = c
        values[Matrix.MSKEW_X] = -s * squash
        values[Matrix.MTRANS_X] = x * density - half * c + half * s * squash
        values[Matrix.MSKEW_Y] = s
        values[Matrix.MSCALE_Y] = c * squash
        values[Matrix.MTRANS_Y] = y * density - half * s - half * c * squash
        matrix.setValues(values)
        paint.color = color
        paint.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        canvas.drawBitmap(sprite, matrix, paint)
    }

    private fun drawGround(canvas: Canvas, snow: SnowSimulation, groundY: Float, isDark: Boolean, strength: Float) {
        val top = groundY - SnowTuning.GROUND_LIMIT
        val bottom = groundY + SnowLook.GROUND_DEPTH
        if (top != gradientTop || isDark != gradientDark) {
            gradientTop = top
            gradientDark = isDark
            groundPaint.shader = groundGradient(top * density, bottom * density, isDark)
        }
        val ground = snow.ground
        val step = snow.width / (ground.size - 1) * density
        groundPath.rewind()
        groundPath.moveTo(0f, bottom * density)
        for (i in ground.indices) groundPath.lineTo(i * step, (groundY - ground[i]) * density)
        groundPath.lineTo((ground.size - 1) * step, bottom * density)
        groundPath.close()
        groundPaint.alpha = (strength * 255).roundToInt()
        canvas.drawPath(groundPath, groundPaint)
    }

    private fun groundGradient(top: Float, bottom: Float, isDark: Boolean): Shader {
        val crest = if (isDark) Color(0.86f, 0.91f, 1f) else Color.White
        val body = if (isDark) Color(0.42f, 0.52f, 0.72f) else Color(0.985f, 0.99f, 1f)
        val opacity = if (isDark) 0.62f else 1f
        val colors = intArrayOf(
            crest.copy(alpha = opacity).toArgb(),
            crest.copy(alpha = opacity).toArgb(),
            lerp(crest, body, 0.7f).copy(alpha = opacity * 0.85f).toArgb(),
            body.copy(alpha = opacity * 0.35f).toArgb(),
            body.copy(alpha = 0f).toArgb(),
        )
        return LinearGradient(0f, top, 0f, bottom, colors, floatArrayOf(0f, 0.2f, 0.42f, 0.7f, 1f), Shader.TileMode.CLAMP)
    }

    private fun tint(cool: Float): Int = TINTS[(cool * (TINTS.size - 1)).roundToInt()]

    private companion object {
        const val WHITE = -1

        val TINTS = IntArray(17) { lerp(Color.White, Color(0.60f, 0.71f, 0.88f), it / 16f).toArgb() }
    }
}
