package org.bonchhub.community.feature.cardmetal.domain

import kotlin.math.floor

internal object CardFinishNoise {
    fun ffloor(x: Float): Float = if (x >= 0f) x.toInt().toFloat() else floor(x)

    private fun fract(x: Float) = x - ffloor(x)

    fun hash21(x: Float, y: Float): Float {
        var px = fract(x * 123.34f)
        var py = fract(y * 456.21f)
        val d = px * (px + 45.32f) + py * (py + 45.32f)
        px += d
        py += d
        return fract(px * py)
    }

    fun hash22(x: Float, y: Float, out: FloatArray) {
        var a = fract(x * 0.1031f)
        var b = fract(y * 0.1030f)
        var c = fract(x * 0.0973f)
        val d = a * (b + 33.33f) + b * (c + 33.33f) + c * (a + 33.33f)
        a += d
        b += d
        c += d
        out[0] = fract((a + b) * c)
        out[1] = fract((a + c) * b)
    }

    fun valueNoise(x: Float, y: Float): Float {
        val ix = ffloor(x)
        val iy = ffloor(y)
        val fx = x - ix
        val fy = y - iy
        val ux = fx * fx * (3f - 2f * fx)
        val uy = fy * fy * (3f - 2f * fy)
        val a = hash21(ix, iy)
        val b = hash21(ix + 1f, iy)
        val c = hash21(ix, iy + 1f)
        val d = hash21(ix + 1f, iy + 1f)
        val top = a + (b - a) * ux
        val bottom = c + (d - c) * ux
        return top + (bottom - top) * uy
    }

    class Row {
        private var iy = 0f
        private var uy = 0f
        private var cell = Float.NaN
        private var a = 0f
        private var b = 0f
        private var c = 0f
        private var d = 0f

        fun start(y: Float) {
            iy = ffloor(y)
            val fy = y - iy
            uy = fy * fy * (3f - 2f * fy)
            cell = Float.NaN
        }

        fun at(x: Float): Float {
            val ix = ffloor(x)
            if (ix != cell) {
                cell = ix
                a = hash21(ix, iy)
                b = hash21(ix + 1f, iy)
                c = hash21(ix, iy + 1f)
                d = hash21(ix + 1f, iy + 1f)
            }
            val fx = x - ix
            val ux = fx * fx * (3f - 2f * fx)
            val top = a + (b - a) * ux
            val bottom = c + (d - c) * ux
            return top + (bottom - top) * uy
        }
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

data class CardFinishSeed(val shiftX: Float, val shiftY: Float, val turn: Float, val scale: Float, val hue: Float) {
    companion object {
        fun of(seed: Float): CardFinishSeed = CardFinishSeed(
            shiftX = CardFinishNoise.hash21(seed * 97f, 1.3f) * 37f,
            shiftY = CardFinishNoise.hash21(seed * 89f, 7.9f) * 37f,
            turn = (CardFinishNoise.hash21(seed * 71f, 3.1f) - 0.5f) * 0.5f,
            scale = 0.88f + 0.24f * CardFinishNoise.hash21(seed * 53f, 5.7f),
            hue = CardFinishNoise.hash21(seed * 61f, 9.2f) * 0.3f,
        )
    }
}
