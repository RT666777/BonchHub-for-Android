package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object CardStickerBaking {
    const val PAPER_EDGE_SIGMA = 0.35

    const val PAPER_SHADOW_SIGMA = 0.9

    const val DRAPE_TENSION = 0.22

    const val DRAPE_SIGMA = 0.9

    private const val EDGE_HEIGHT = 0.35f

    const val DRAPE_SLOPE_RANGE = 0.4f

    const val EDGE_SLOPE_RANGE = 0.5f

    private const val CREASE_REACH = 1.2f

    const val HOLO_STEP = 4

    const val MARGIN_DP = 3.0 + 1.0 / DRAPE_TENSION + 3.0 * DRAPE_SIGMA

    class Baked(val width: Int, val height: Int, val relief: IntArray, val edge: IntArray)

    fun bake(coverage: FloatArray, elements: FloatArray?, width: Int, height: Int, scale: Float): Baked {
        val count = width * height
        require(coverage.size == count && (elements == null || elements.size == count))
        val edgeHeight = CardFinishMaskBaking.blur(coverage, width, height, (PAPER_EDGE_SIGMA * scale).toFloat())
        val shadow = CardFinishMaskBaking.blur(coverage, width, height, (PAPER_SHADOW_SIGMA * scale).toFloat())
        val drape = elements?.let { drape(it, width, height, scale) }

        val relief = IntArray(count)
        val edge = IntArray(count)
        val perDp = scale / 2f
        val reach = CREASE_REACH * scale
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                edge[i] = opaque(
                    signed(-slopeX(edgeHeight, x, row, width) * perDp * EDGE_HEIGHT / EDGE_SLOPE_RANGE),
                    signed(-slopeY(edgeHeight, x, y, width, height) * perDp * EDGE_HEIGHT / EDGE_SLOPE_RANGE),
                    unit(shadow[i]),
                )
                if (drape == null || coverage[i] == 0f) {
                    relief[i] = FLAT
                    continue
                }
                val around = (
                    sample(drape, x - reach, y.toFloat(), width, height) +
                        sample(drape, x + reach, y.toFloat(), width, height) +
                        sample(drape, x.toFloat(), y - reach, width, height) +
                        sample(drape, x.toFloat(), y + reach, width, height)
                    ) * 0.25f
                relief[i] = opaque(
                    signed(-slopeX(drape, x, row, width) * perDp / DRAPE_SLOPE_RANGE),
                    signed(-slopeY(drape, x, y, width, height) * perDp / DRAPE_SLOPE_RANGE),
                    unit((around - drape[i]) * 3f),
                )
            }
        }
        return Baked(width, height, relief, edge)
    }

    fun drape(elements: FloatArray, width: Int, height: Int, scale: Float): FloatArray {
        val slope = (DRAPE_TENSION / scale).toFloat()
        val reach = ceil(1f / slope).toInt()
        val rows = FloatArray(elements.size)
        val rowHasRelief = BooleanArray(height)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val v = elements[row + x]
                if (v == 0f) continue
                rowHasRelief[y] = true
                val from = max(0, x - reach)
                val to = min(width - 1, x + reach)
                for (xx in from..to) {
                    val h = v - (if (xx < x) x - xx else xx - x) * slope
                    if (h > rows[row + xx]) rows[row + xx] = h
                }
            }
        }
        val tent = FloatArray(elements.size)
        for (y in 0 until height) {
            if (!rowHasRelief[y]) continue
            val row = y * width
            val from = max(0, y - reach)
            val to = min(height - 1, y + reach)
            for (yy in from..to) {
                val fall = (if (yy < y) y - yy else yy - y) * slope
                val target = yy * width
                for (x in 0 until width) {
                    val h = rows[row + x] - fall
                    if (h > tent[target + x]) tent[target + x] = h
                }
            }
        }
        return CardFinishMaskBaking.blur(tent, width, height, (DRAPE_SIGMA * scale).toFloat())
    }

    fun holoShares(left: Int, top: Int, width: Int, height: Int, scale: Float, seed: Float): Shares {
        val mark = CardFinishSeed.of(seed)
        val w = (width + HOLO_STEP - 1) / HOLO_STEP
        val h = (height + HOLO_STEP - 1) / HOLO_STEP
        val out = IntArray(w * h)
        val cell = 16f * mark.scale
        for (y in 0 until h) {
            val cy = ((top + (y + 0.5f) * HOLO_STEP) / scale + mark.shiftY) / cell + 23.9f
            for (x in 0 until w) {
                val cx = ((left + (x + 0.5f) * HOLO_STEP) / scale + mark.shiftX) / cell + 23.9f
                val w0 = CardFinishNoise.valueNoise(cx, cy).pow(6) + 1e-4f
                val w1 = CardFinishNoise.valueNoise(cx + 7.31f, cy + 7.31f).pow(6) + 1e-4f
                val w2 = CardFinishNoise.valueNoise(cx + 14.62f, cy + 14.62f).pow(6) + 1e-4f
                val sum = w0 + w1 + w2
                out[y * w + x] = opaque(unit(w0 / sum), unit(w1 / sum), unit(w2 / sum))
            }
        }
        return Shares(w, h, out)
    }

    class Shares(val width: Int, val height: Int, val pixels: IntArray)

    private val FLAT = (0xFF shl 24) or (128 shl 16) or (128 shl 8)

    private fun slopeX(field: FloatArray, x: Int, row: Int, width: Int): Float {
        val left = if (x > 0) field[row + x - 1] else 0f
        val right = if (x < width - 1) field[row + x + 1] else 0f
        return right - left
    }

    private fun slopeY(field: FloatArray, x: Int, y: Int, width: Int, height: Int): Float {
        val top = if (y > 0) field[(y - 1) * width + x] else 0f
        val bottom = if (y < height - 1) field[(y + 1) * width + x] else 0f
        return bottom - top
    }

    private fun sample(field: FloatArray, x: Float, y: Float, width: Int, height: Int): Float {
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        fun at(xx: Int, yy: Int) = if (xx in 0 until width && yy in 0 until height) field[yy * width + xx] else 0f
        val top = at(x0, y0) + (at(x0 + 1, y0) - at(x0, y0)) * fx
        val bottom = at(x0, y0 + 1) + (at(x0 + 1, y0 + 1) - at(x0, y0 + 1)) * fx
        return top + (bottom - top) * fy
    }

    private fun unit(value: Float): Int = (value * 255f).roundToInt().coerceIn(0, 255)

    private fun signed(value: Float): Int = unit(value * 0.5f + 0.5f)

    private fun opaque(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
