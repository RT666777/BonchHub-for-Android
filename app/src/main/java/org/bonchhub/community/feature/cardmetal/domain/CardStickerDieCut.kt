package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

object CardStickerDieCut {
    const val BORDER_FRACTION = 0.032f

    const val PAPER_COLOR = 0xF9F7F2

    private const val SOLID_ALPHA = 102

    fun artSide(side: Int): Int = side - 2 * (ceil(side * BORDER_FRACTION).toInt() + 4)

    class Cut(
        val pixels: IntArray,
        val outline: CardStickerOutline,
    )

    fun cut(art: IntArray, artSide: Int, side: Int): Cut {
        require(art.size == artSide * artSide && artSide <= side)
        val count = side * side
        val inset = (side - artSide) / 2

        val solid = FloatArray(count)
        for (y in 0 until artSide) {
            val from = y * artSide
            val to = (y + inset) * side + inset
            for (x in 0 until artSide) {
                if ((art[from + x] ushr 24) > SOLID_ALPHA) solid[to + x] = 1f
            }
        }
        val border = side * BORDER_FRACTION
        val sigma = border / 1.645f
        val spread = CardFinishMaskBaking.blur(solid, side, side, sigma)
        val threshold = 0.05f
        val slope = 0.103f / sigma

        val pixels = IntArray(count)
        val mask = ByteArray(count)
        val paperR = (PAPER_COLOR ushr 16) and 0xFF
        val paperG = (PAPER_COLOR ushr 8) and 0xFF
        val paperB = PAPER_COLOR and 0xFF
        for (y in 0 until side) {
            val artRow = (y - inset).takeIf { it in 0 until artSide }
            for (x in 0 until side) {
                val i = y * side + x
                val ink = if (artRow != null && x - inset in 0 until artSide) art[artRow * artSide + x - inset] else 0
                val inkAlpha = ink ushr 24
                val cut = ((spread[i] - threshold) / slope + 0.5f).coerceIn(0f, 1f)
                val cover = max((cut * 255f).roundToInt(), inkAlpha)
                if (cover == 0) continue
                mask[i] = cover.toByte()
                val keep = 255 - inkAlpha
                val r = (((ink ushr 16) and 0xFF) * inkAlpha + paperR * keep + 127) / 255
                val g = (((ink ushr 8) and 0xFF) * inkAlpha + paperG * keep + 127) / 255
                val b = ((ink and 0xFF) * inkAlpha + paperB * keep + 127) / 255
                pixels[i] = (cover shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Cut(pixels, CardStickerOutline.of(mask, side))
    }
}

class CardStickerOutline(private val points: FloatArray) {
    fun extent(rotation: Double): Pair<Float, Float> {
        val c = cos(rotation).toFloat()
        val s = sin(rotation).toFloat()
        var ex = 0f
        var ey = 0f
        for (i in points.indices step 2) {
            val x = points[i]
            val y = points[i + 1]
            ex = max(ex, abs(x * c - y * s))
            ey = max(ey, abs(x * s + y * c))
        }
        return ex to ey
    }

    companion object {
        val Square = CardStickerOutline(floatArrayOf(-0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f))

        fun of(mask: ByteArray, side: Int): CardStickerOutline {
            val step = max(1, side / 80)
            fun filled(x: Int, y: Int) =
                x in 0 until side && y in 0 until side && (mask[y * side + x].toInt() and 0xFF) > 127
            val points = ArrayList<Float>()
            var y = 0
            while (y < side) {
                var x = 0
                while (x < side) {
                    if (filled(x, y) &&
                        (!filled(x - step, y) || !filled(x + step, y) || !filled(x, y - step) || !filled(x, y + step))
                    ) {
                        points += x.toFloat() / side - 0.5f
                        points += y.toFloat() / side - 0.5f
                    }
                    x += step
                }
                y += step
            }
            return if (points.isEmpty()) Square else CardStickerOutline(points.toFloatArray())
        }
    }
}
