package org.bonchhub.community.feature.onboarding.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

internal fun valueAt(position: Float, values: List<Float>): Float {
    if (values.isEmpty()) return 0f
    val clamped = position.coerceIn(0f, values.lastIndex.toFloat())
    val lower = floor(clamped).toInt()
    val upper = ceil(clamped).toInt()
    val fraction = clamped - lower
    return values[lower] + (values[upper] - values[lower]) * fraction
}

internal fun draggedPosition(position: Float, deltaPages: Float, lastIndex: Int): Float {
    val next = position + deltaPages
    val outside = next < 0f || next > lastIndex
    return if (outside) position + deltaPages * EDGE_RESISTANCE else next
}

internal fun settledPage(position: Float, startPage: Int, velocityPagesPerSecond: Float, lastIndex: Int): Int {
    val target = when {
        velocityPagesPerSecond > FLING_PAGES_PER_SECOND -> ceil(position).toInt()
        velocityPagesPerSecond < -FLING_PAGES_PER_SECOND -> floor(position).toInt()
        else -> Math.round(position)
    }
    return target.coerceIn(startPage - 1, startPage + 1).coerceIn(0, lastIndex)
}

internal fun captionVisibility(index: Int, position: Float): Float =
    (1f - abs(index - position) * CAPTION_FADE_RATE).coerceIn(0f, 1f)

internal fun pageAt(position: Float, lastIndex: Int): Int = Math.round(position).coerceIn(0, lastIndex)

private const val EDGE_RESISTANCE = 0.3f
private const val FLING_PAGES_PER_SECOND = 0.6f

private const val CAPTION_FADE_RATE = 1.5f
