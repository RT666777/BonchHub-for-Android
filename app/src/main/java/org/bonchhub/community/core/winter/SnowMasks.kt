package org.bonchhub.community.core.winter

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

internal object SnowMasks {
    fun flake(size: Int, softness: Float, look: Float): ByteArray = mask(size) { x, y, _ ->
        val angle = atan2(y, x)
        val bump = 0.1f * sin(3 * angle + look * TAU) + 0.06f * sin(5 * angle + look * 2.7f * TAU)
        val edge = hypot(x, y) / (0.86f + bump * (1 - softness * 0.6f))
        1 - smoothstep(1 - softness, 1f, edge)
    }

    fun crystal(size: Int, branch: Float, tip: Float): ByteArray = mask(size) { x, y, pixel ->
        val sector = TAU / 6
        var angle = atan2(y, x)
        angle = abs(angle - sector * floor(angle / sector + 0.5f))
        val r = hypot(x, y)
        val qx = r * cos(angle)
        val qy = r * sin(angle)

        val inner = mix(0.26f, 0.42f, branch)
        val outer = mix(0.54f, 0.68f, tip)
        var d = arm(qx, qy, 0f, 0.92f, 1f, 0f)
        d = minOf(d, arm(qx, qy, inner, mix(0.16f, 0.34f, tip), TWIG_X, TWIG_Y))
        d = minOf(d, arm(qx, qy, outer, mix(0.12f, 0.26f, branch), TWIG_X, TWIG_Y))
        if (branch > 0.5f) d = minOf(d, arm(qx, qy, 0.8f, 0.11f, TWIG_X, TWIG_Y))

        val width = max(mix(0.075f, 0.04f, r), pixel * 0.6f)
        val line = 1 - smoothstep(width - pixel * 0.6f, width + pixel * 0.6f, d)
        val plate = if (tip > 0.5f) {
            0.55f * (1 - smoothstep(0.2f - pixel, 0.2f + pixel, qx * TWIG_Y + qy * TWIG_X))
        } else {
            0f
        }
        max(max(line, plate), 0.13f * (1 - smoothstep(0f, 1f, r)))
    }

    fun halo(size: Int): ByteArray = mask(size) { x, y, _ -> 1 - smoothstep(0f, 1f, hypot(x, y)) }

    private fun arm(x: Float, y: Float, from: Float, length: Float, dx: Float, dy: Float): Float {
        val along = ((x - from) * dx + y * dy).coerceIn(0f, length)
        return hypot(x - from - dx * along, y - dy * along)
    }

    private inline fun mask(size: Int, coverage: (x: Float, y: Float, pixel: Float) -> Float): ByteArray {
        val pixel = 2f / size
        return ByteArray(size * size) { i ->
            val x = (i % size + 0.5f) * pixel - 1
            val y = (i / size + 0.5f) * pixel - 1
            (coverage(x, y, pixel).coerceIn(0f, 1f) * 255).roundToInt().toByte()
        }
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun smoothstep(low: Float, high: Float, x: Float): Float {
        val t = ((x - low) / (high - low)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private const val TAU = (2 * PI).toFloat()

    private const val TWIG_X = 0.5f
    private const val TWIG_Y = 0.8660254f
}
