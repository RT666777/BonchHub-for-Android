package org.bonchhub.community.feature.awards.ui

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class AwardsGridLayout(val width: Float) {
    val columns: Int = max(MIN_COLUMNS, ceil((width + SPACING) / (MAX_TILE_SIDE + SPACING)).toInt())

    val side: Float = max(0f, floor((width - SPACING * (columns - 1)) / columns))

    fun rows(itemCount: Int): Int = if (itemCount <= 0) 0 else (itemCount + columns - 1) / columns

    fun height(itemCount: Int): Float {
        val rows = rows(itemCount)
        return if (rows == 0 || side <= 0f) 0f else rows * side + (rows - 1) * SPACING
    }

    fun contentWidth(itemCount: Int): Float {
        val used = min(columns, max(itemCount, 0))
        return if (used == 0) 0f else used * side + (used - 1) * SPACING
    }

    val centersContent: Boolean get() = columns > MIN_COLUMNS

    fun leadingInset(itemCount: Int): Float =
        if (!centersContent) 0f else max(0f, floor((width - contentWidth(itemCount)) / 2))

    companion object {
        const val MIN_COLUMNS = 3

        const val SPACING = 10f

        const val MAX_TILE_SIDE = 132f
    }
}
