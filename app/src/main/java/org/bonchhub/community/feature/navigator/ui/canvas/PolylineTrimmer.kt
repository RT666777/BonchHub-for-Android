package org.bonchhub.community.feature.navigator.ui.canvas

import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

object PolylineTrimmer {
    fun trimmed(points: List<Offset>, fraction: Float): List<Offset> {
        if (points.size < 2) return points

        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped <= 0f) return listOf(points.first())
        if (clamped >= 1f) return points

        val lengths = points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
        val total = lengths.sum()
        if (total <= 0f) return listOf(points.first())

        var remaining = total * clamped
        val result = mutableListOf(points.first())

        for ((index, length) in lengths.withIndex()) {
            if (remaining >= length) {
                result += points[index + 1]
                remaining -= length
                if (remaining <= 0f) break
                continue
            }
            val ratio = if (length > 0f) remaining / length else 0f
            val start = points[index]
            val end = points[index + 1]
            result += Offset(
                x = start.x + (end.x - start.x) * ratio,
                y = start.y + (end.y - start.y) * ratio,
            )
            break
        }

        return result
    }
}
