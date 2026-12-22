package org.bonchhub.community.core.designsystem.component

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

fun easedScrim(
    color: Color,
    startFraction: Float,
    endFraction: Float,
    endAlpha: Float,
    startAlpha: Float = 0f,
): Brush {
    val steps = 12
    val stops = Array(steps + 1) { index ->
        val t = index / steps.toFloat()
        val eased = t * t * (3f - 2f * t)
        val position = startFraction + (endFraction - startFraction) * t
        position to color.copy(alpha = startAlpha + (endAlpha - startAlpha) * eased)
    }
    val head = if (startFraction > 0f) arrayOf(0f to color.copy(alpha = startAlpha)) else emptyArray()
    val tail = if (endFraction < 1f) arrayOf(1f to color.copy(alpha = endAlpha)) else emptyArray()
    return Brush.verticalGradient(*(head + stops + tail))
}
