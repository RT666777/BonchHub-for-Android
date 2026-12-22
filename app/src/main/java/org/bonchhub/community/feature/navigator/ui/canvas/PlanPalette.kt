package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

internal class PlanPalette(private val scheme: ColorScheme, private val isDark: Boolean) {
    private val cache = HashMap<Int, Color>()

    fun resolve(argb: Int): Color = cache.getOrPut(argb) { compute(argb) }

    private fun compute(argb: Int): Color {
        val lab = Lab.ofArgb(argb)
        val chroma = hypot(lab.a, lab.b)

        if (chroma < NEUTRAL_CHROMA) return neutral(lab.l)

        val hue = kotlin.math.atan2(lab.b, lab.a)
        val lightness = if (isDark) DARK_FILL_LIGHTNESS else LIGHT_FILL_LIGHTNESS
        val ceiling = if (isDark) DARK_FILL_CHROMA else LIGHT_FILL_CHROMA
        return Lab(lightness, cos(hue) * minOf(chroma, ceiling), sin(hue) * minOf(chroma, ceiling))
            .toColor()
    }

    private fun neutral(lightness: Float): Color = when {
        lightness < WALL_LIGHTNESS -> scheme.onSurfaceVariant
        lightness < LINE_LIGHTNESS -> scheme.outline
        lightness >= 99f -> scheme.surfaceContainerLowest
        lightness >= 95f -> scheme.surfaceContainerLow
        lightness >= 92f -> scheme.surfaceContainer
        lightness >= 88f -> scheme.surfaceContainerHigh
        else -> scheme.surfaceContainerHighest
    }

    private companion object {
        const val NEUTRAL_CHROMA = 6f

        const val LIGHT_FILL_LIGHTNESS = 92f
        const val LIGHT_FILL_CHROMA = 18f
        const val DARK_FILL_LIGHTNESS = 26f
        const val DARK_FILL_CHROMA = 16f

        const val WALL_LIGHTNESS = 35f
        const val LINE_LIGHTNESS = 60f
    }
}

internal class Lab(val l: Float, val a: Float, val b: Float) {
    fun toColor(): Color {
        var scale = 1f
        repeat(GAMUT_STEPS) {
            val candidate = toLinearRgb(l, a * scale, b * scale)
            if (candidate.all { it in -GAMUT_EPSILON..(1f + GAMUT_EPSILON) }) {
                return Color(
                    red = gamma(candidate[0]),
                    green = gamma(candidate[1]),
                    blue = gamma(candidate[2]),
                )
            }
            scale -= 1f / GAMUT_STEPS
        }
        val grey = gamma(linearOf(l))
        return Color(red = grey, green = grey, blue = grey)
    }

    companion object {
        private const val GAMUT_STEPS = 24
        private const val GAMUT_EPSILON = 0.002f

        private const val WHITE_X = 0.95047f
        private const val WHITE_Y = 1.0f
        private const val WHITE_Z = 1.08883f

        fun ofArgb(argb: Int): Lab {
            val r = linear(((argb shr 16) and 0xFF) / 255f)
            val g = linear(((argb shr 8) and 0xFF) / 255f)
            val b = linear((argb and 0xFF) / 255f)

            val x = (0.4124f * r + 0.3576f * g + 0.1805f * b) / WHITE_X
            val y = (0.2126f * r + 0.7152f * g + 0.0722f * b) / WHITE_Y
            val z = (0.0193f * r + 0.1192f * g + 0.9505f * b) / WHITE_Z

            val fx = pivot(x)
            val fy = pivot(y)
            val fz = pivot(z)

            return Lab(
                l = 116f * fy - 16f,
                a = 500f * (fx - fy),
                b = 200f * (fy - fz),
            )
        }

        private fun toLinearRgb(l: Float, a: Float, b: Float): FloatArray {
            val fy = (l + 16f) / 116f
            val fx = fy + a / 500f
            val fz = fy - b / 200f

            val x = unpivot(fx) * WHITE_X
            val y = unpivot(fy) * WHITE_Y
            val z = unpivot(fz) * WHITE_Z

            return floatArrayOf(
                3.2406f * x - 1.5372f * y - 0.4986f * z,
                -0.9689f * x + 1.8758f * y + 0.0415f * z,
                0.0557f * x - 0.2040f * y + 1.0570f * z,
            )
        }

        private fun linearOf(l: Float): Float = unpivot((l + 16f) / 116f)

        private fun pivot(value: Float): Float =
            if (value > 0.008856f) cbrt(value) else (7.787f * value + 16f / 116f)

        private fun unpivot(value: Float): Float {
            val cubed = value * value * value
            return if (cubed > 0.008856f) cubed else (value - 16f / 116f) / 7.787f
        }

        private fun linear(channel: Float): Float =
            if (channel <= 0.04045f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)

        private fun gamma(channel: Float): Float {
            val clamped = channel.coerceIn(0f, 1f)
            return if (clamped <= 0.0031308f) {
                clamped * 12.92f
            } else {
                1.055f * clamped.pow(1f / 2.4f) - 0.055f
            }
        }
    }
}
