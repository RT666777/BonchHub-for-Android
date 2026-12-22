package org.bonchhub.community.navigation

import kotlin.math.floor
import kotlin.math.roundToInt

internal fun orderTabs(stored: List<String>): List<TopLevelDestination> {
    val known = stored
        .mapNotNull { name -> TopLevelDestination.entries.firstOrNull { it.name == name } }
        .distinct()
    return known + TopLevelDestination.entries.filterNot { it in known }
}

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from == to) return this
    val result = toMutableList()
    result.add(to, result.removeAt(from))
    return result
}

internal class TabSlots(private val centers: List<Float>) {
    val count: Int get() = centers.size

    fun positionOf(slot: Float): Float {
        if (centers.isEmpty()) return 0f
        if (centers.size == 1) return centers[0]
        val clamped = slot.coerceIn(0f, (centers.size - 1).toFloat())
        val lower = floor(clamped).toInt().coerceAtMost(centers.size - 2)
        val fraction = clamped - lower
        return centers[lower] + (centers[lower + 1] - centers[lower]) * fraction
    }

    fun slotAt(position: Float): Float {
        if (centers.size < 2) return 0f
        val direction = if (centers.last() < centers.first()) -1f else 1f
        val along = position * direction
        val first = centers.first() * direction
        val last = centers.last() * direction
        if (along <= first) return 0f
        if (along >= last) return (centers.size - 1).toFloat()
        val upper = centers.indexOfFirst { it * direction >= along }
        val lower = upper - 1
        val span = (centers[upper] - centers[lower]) * direction
        return lower + if (span == 0f) 0f else (along - centers[lower] * direction) / span
    }

    fun targetOf(from: Int, offset: Float): Int =
        slotAt(positionOf(from.toFloat()) + offset).roundToInt().coerceIn(0, count - 1)
}
