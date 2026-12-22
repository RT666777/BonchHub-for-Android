package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CardFinishLayout(
    val widthPx: Int,
    val heightPx: Int,
    val pixelsPerDp: Float,
    val headerBottom: Float,
    val footerTop: Float,
    val photoX: Float,
    val photoY: Float,
    val photoWidth: Float,
    val photoHeight: Float,
    val photoCorner: Float,
    val corner: Float,
)

object CardFinishMaskBaking {
    const val BEVEL_SIGMA = 0.65
    const val SHADOW_SIGMA = 1.8
    private const val RELIEF_HEIGHT = 1.1f
    const val SLOPE_RANGE = 2f
    const val FIELD_STEP = 8

    class Baked(
        val width: Int,
        val height: Int,
        val ink: IntArray,
        val relief: IntArray,
        val detail: IntArray,
        val detail2: IntArray,
        val fieldWidth: Int,
        val fieldHeight: Int,
        val field: IntArray,
        val weights: IntArray,
        val elementHeight: FloatArray,
    )

    fun bake(layout: CardFinishLayout, seed: Float, color: IntArray?, classes: IntArray?): Baked {
        val width = layout.widthPx
        val height = layout.heightPx
        val count = width * height
        val scale = layout.pixelsPerDp
        val mark = CardFinishSeed.of(seed)

        val bump = FloatArray(count)
        val ink = IntArray(count)
        val foil = IntArray(count)
        if (color != null && classes != null) {
            require(color.size == count && classes.size == count)
            for (i in 0 until count) {
                val c = classes[i]
                val a = (c ushr 24) and 0xFF
                if (a == 0) continue
                bump[i] = ((c ushr 8) and 0xFF) / 255f * (a / 255f)
                ink[i] = (a shl 24) or (color[i] and 0xFFFFFF)
                foil[i] = (c ushr 16) and 0xFF
            }
        }
        val bevel = blur(bump, width, height, (BEVEL_SIGMA * scale).toFloat())
        val shadow = blur(bump, width, height, (SHADOW_SIGMA * scale).toFloat())

        val relief = IntArray(count)
        val perDp = scale / 2f * RELIEF_HEIGHT / SLOPE_RANGE
        for (y in 0 until height) {
            val row = y * width
            val up = if (y > 0) row - width else -1
            val down = if (y < height - 1) row + width else -1
            for (x in 0 until width) {
                val i = row + x
                val left = if (x > 0) bevel[i - 1] else 0f
                val right = if (x < width - 1) bevel[i + 1] else 0f
                val top = if (up >= 0) bevel[up + x] else 0f
                val bottom = if (down >= 0) bevel[down + x] else 0f
                if (left == 0f && right == 0f && top == 0f && bottom == 0f) {
                    relief[i] = FLAT_RELIEF or (foil[i] shl 16)
                    continue
                }
                relief[i] = opaque(foil[i], signed(-(right - left) * perDp), signed(-(bottom - top) * perDp))
            }
        }

        val detail = IntArray(count)
        val detail2 = IntArray(count)
        val cover = FloatArray(count)
        val across = FloatArray(count)
        scratches(layout, seed, cover, across)
        val fiber60 = CardFinishNoise.Row()
        val fiber14 = CardFinishNoise.Row()
        val fiber4 = CardFinishNoise.Row()
        val satin14 = CardFinishNoise.Row()
        val satin31 = CardFinishNoise.Row()
        val blotch = CardFinishNoise.Row()
        val halfW = layout.photoWidth / 2
        val halfH = layout.photoHeight / 2
        for (y in 0 until height) {
            val dpY = (y + 0.5f) / scale
            val py = dpY + mark.shiftY
            val band = dpY < layout.headerBottom || dpY > layout.footerTop
            val photoRow = dpY >= layout.photoY && dpY <= layout.photoY + layout.photoHeight
            if (band) {
                satin14.start(py * 1.4f)
                satin31.start(py * 3.1f)
            } else {
                fiber60.start(py * 3f)
                fiber14.start(py * 5.5f)
                fiber4.start(py * 9f)
            }
            blotch.start(py / 5.5f + 17.3f)
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val dpX = (x + 0.5f) / scale
                val px = dpX + mark.shiftX
                val photo = photoRow && dpX >= layout.photoX && dpX <= layout.photoX + layout.photoWidth &&
                    roundedRectDistance(dpX - layout.photoX - halfW, dpY - layout.photoY - halfH, halfW, halfH, layout.photoCorner) < 0f
                val texture = when {
                    photo -> 0f
                    band -> (satin14.at(px * 1.4f) * 0.6f + satin31.at(px * 3.1f) * 0.4f) * 2f - 1f
                    else -> (fiber60.at(px / 60f) * 0.55f + fiber14.at(px / 14f) * 0.30f + fiber4.at(px / 4f) * 0.15f) * 2f - 1f
                }
                detail[i] = opaque(signed(texture), unit(cover[i]), unit(across[i] / PI.toFloat()))
                val grainFoil = if (foil[i] == 0) {
                    0f
                } else {
                    0.6f + 0.4f * CardFinishNoise.valueNoise(px / 2.6f + 3.7f, py / 2.6f + 3.7f)
                }
                detail2[i] = opaque(unit(grainFoil), unit(shadow[i]), unit(blotch.at(px / 5.5f + 17.3f)))
            }
        }

        val fieldWidth = (width + FIELD_STEP - 1) / FIELD_STEP
        val fieldHeight = (height + FIELD_STEP - 1) / FIELD_STEP
        val field = IntArray(fieldWidth * fieldHeight)
        val weights = IntArray(fieldWidth * fieldHeight)
        for (y in 0 until fieldHeight) {
            val py = (y + 0.5f) * FIELD_STEP / scale + mark.shiftY
            for (x in 0 until fieldWidth) {
                val px = (x + 0.5f) * FIELD_STEP / scale + mark.shiftX
                val mottle = (
                    CardFinishNoise.valueNoise(px / 38f + 5.1f, py / 38f + 5.1f) * 0.65f +
                        CardFinishNoise.valueNoise(px / 11f + 2.3f, py / 11f + 2.3f) * 0.35f
                    ) * 2f - 1f
                val scuffNoise = CardFinishNoise.valueNoise(px / 64f + 13.7f, py / 64f + 13.7f) * 0.6f +
                    CardFinishNoise.valueNoise(px / 21f + 7.9f, py / 21f + 7.9f) * 0.4f
                val scuff = CardFinishNoise.smoothstep(0.58f, 0.78f, scuffNoise)
                field[y * fieldWidth + x] = opaque(signed(mottle), unit(scuff), 0)
                val cx = px / (45f * mark.scale)
                val cy = py / (45f * mark.scale)
                val w0 = CardFinishNoise.valueNoise(cx, cy).pow(6) + 1e-4f
                val w1 = CardFinishNoise.valueNoise(cx + 7.31f, cy + 7.31f).pow(6) + 1e-4f
                val w2 = CardFinishNoise.valueNoise(cx + 14.62f, cy + 14.62f).pow(6) + 1e-4f
                val sum = w0 + w1 + w2
                weights[y * fieldWidth + x] = opaque(unit(w0 / sum), unit(w1 / sum), unit(w2 / sum))
            }
        }

        return Baked(width, height, ink, relief, detail, detail2, fieldWidth, fieldHeight, field, weights, bump)
    }

    private val FLAT_RELIEF = (0xFF shl 24) or (128 shl 8) or 128

    private fun scratches(layout: CardFinishLayout, seed: Float, cover: FloatArray, across: FloatArray) {
        val width = layout.widthPx
        val height = layout.heightPx
        val scale = layout.pixelsPerDp
        val cellSize = 26f
        val h = FloatArray(2)
        CardFinishNoise.hash22(seed * 137f, 4.2f, h)
        val mainAngle = h[0] * 3.14159f
        CardFinishNoise.hash22(seed * 251f, 9.4f, h)
        val seedCellX = floor(h[0] * 97f)
        val seedCellY = floor(h[1] * 97f)
        val pixel = 1f / scale
        val h1 = FloatArray(2)
        val h2 = FloatArray(2)
        val h3 = FloatArray(2)
        val cellsX = ceil(width / scale / cellSize).toInt()
        val cellsY = ceil(height / scale / cellSize).toInt()
        for (cj in -1..cellsY) for (ci in -1..cellsX) for (k in 0..1) {
            val keyX = ci + seedCellX + k * 41f
            val keyY = cj + seedCellY + k * 17f
            CardFinishNoise.hash22(keyX, keyY, h1)
            if (h1[0] > 0.17f) continue
            CardFinishNoise.hash22(keyX + 71.3f, keyY + 71.3f, h2)
            CardFinishNoise.hash22(keyX + 19.7f, keyY + 19.7f, h3)
            val centerX = (ci + h2[0]) * cellSize
            val centerY = (cj + h2[1]) * cellSize
            val angle = if (h1[1] < 0.65f) mainAngle + (h3[0] - 0.5f) * 0.7f else h3[0] * 3.14159f
            val alongX = cos(angle)
            val alongY = sin(angle)
            val acrossX = -alongY
            val acrossY = alongX
            val reach = 2.5f + (15f - 2.5f) * h3[1] * h3[1]
            val lineWidth = 0.18f + (0.42f - 0.18f) * h2[0]
            val s = max(lineWidth, pixel)
            val strength = min(1f, lineWidth / s)
            val depth = 0.35f + 0.65f * h2[1]
            val direction = ((atan2Positive(acrossY, acrossX)) % PI.toFloat())
            val pad = reach + 4f * s
            val reject = 4f * s
            val x0 = max(0, floor((centerX - pad) * scale).toInt())
            val x1 = min(width - 1, ceil((centerX + pad) * scale).toInt())
            val y0 = max(0, floor((centerY - pad) * scale).toInt())
            val y1 = min(height - 1, ceil((centerY + pad) * scale).toInt())
            for (y in y0..y1) {
                val vy = (y + 0.5f) / scale - centerY
                for (x in x0..x1) {
                    val vx = (x + 0.5f) / scale - centerX
                    val n = vx * acrossX + vy * acrossY
                    if (n > reject || n < -reject) continue
                    val t = vx * alongX + vy * alongY
                    if (t > reach || t < -reach) continue
                    val d2 = n * n
                    val line = exp(-d2 / (2f * s * s)) * strength
                    val taper = CardFinishNoise.smoothstep(0f, 0.4f, 1f - abs(t) / reach)
                    val c = line * taper * depth
                    val i = y * width + x
                    if (c > cover[i]) {
                        cover[i] = c
                        across[i] = direction
                    }
                }
            }
        }
    }

    private fun atan2Positive(y: Float, x: Float): Float {
        val a = kotlin.math.atan2(y, x)
        return if (a < 0) a + 2 * PI.toFloat() else a
    }

    private fun roundedRectDistance(x: Float, y: Float, halfW: Float, halfH: Float, radius: Float): Float {
        val qx = abs(x) - halfW + radius
        val qy = abs(y) - halfH + radius
        val ox = max(qx, 0f)
        val oy = max(qy, 0f)
        return sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - radius
    }

    fun halve(pixels: IntArray, width: Int, height: Int): IntArray {
        val w = (width + 1) / 2
        val h = (height + 1) / 2
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            var n = 0
            for (dy in 0..1) for (dx in 0..1) {
                val sx = x * 2 + dx
                val sy = y * 2 + dy
                if (sx >= width || sy >= height) continue
                val c = pixels[sy * width + sx]
                val ca = (c ushr 24) and 0xFF
                a += ca
                r += ((c ushr 16) and 0xFF) * ca
                g += ((c ushr 8) and 0xFF) * ca
                b += (c and 0xFF) * ca
                n += 1
            }
            if (a == 0) continue
            out[y * w + x] = ((a / n) shl 24) or ((r / a) shl 16) or ((g / a) shl 8) or (b / a)
        }
        return out
    }

    private fun unit(value: Float): Int = (value * 255f).roundToInt().coerceIn(0, 255)

    private fun signed(value: Float): Int = unit(value * 0.5f + 0.5f)

    private fun opaque(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    fun blur(source: FloatArray, width: Int, height: Int, sigma: Float): FloatArray {
        if (sigma <= 0.01f) return source.copyOf()
        val radius = maxOf(1, ceil(sigma * 3).toInt())
        val kernel = FloatArray(radius * 2 + 1) { exp(-((it - radius) * (it - radius)) / (2f * sigma * sigma)) }
        val sum = kernel.sum()
        for (i in kernel.indices) kernel[i] /= sum

        val horizontal = FloatArray(source.size)
        val rowHasInk = BooleanArray(height)
        for (y in 0 until height) {
            val row = y * width
            var any = false
            for (x in 0 until width) if (source[row + x] != 0f) { any = true; break }
            if (!any) continue
            rowHasInk[y] = true
            for (x in 0 until width) {
                val v = source[row + x]
                if (v == 0f) continue
                val from = maxOf(0, x - radius)
                val to = minOf(width - 1, x + radius)
                for (xx in from..to) horizontal[row + xx] += v * kernel[xx - x + radius]
            }
        }

        val out = FloatArray(source.size)
        for (y in 0 until height) {
            if (!rowHasInk[y]) continue
            val row = y * width
            val from = maxOf(0, y - radius)
            val to = minOf(height - 1, y + radius)
            for (yy in from..to) {
                val k = kernel[yy - y + radius]
                val target = yy * width
                for (x in 0 until width) {
                    val v = horizontal[row + x]
                    if (v != 0f) out[target + x] += v * k
                }
            }
        }
        return out
    }
}
