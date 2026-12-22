package org.bonchhub.community.feature.wall.domain

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class MosaicTile(val x: Float, val y: Float, val width: Float, val height: Float) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height
}

data class MosaicLayout(val tiles: List<MosaicTile>, val height: Float)

fun photoMosaicLayout(aspects: List<Float>, width: Float, spacing: Float = MOSAIC_SPACING): MosaicLayout {
    val a = aspects.take(WALL_MAX_POST_PHOTOS).map { if (it.isFinite() && it > 0f) it else 1f }
    if (a.isEmpty() || width <= 0f) return MosaicLayout(emptyList(), 0f)
    val s = spacing

    return when (a.size) {
        1 -> {
            val height = floor(width / a[0].clamp(0.8f, 16f / 9f))
            MosaicLayout(listOf(MosaicTile(0f, 0f, width, height)), height)
        }

        2 -> if (a.all { it >= WIDE_ASPECT } && a.average().toFloat() >= STACKED_PAIR_ASPECT) {
            val rowHeight = min(
                floor(width / a.average().toFloat().clamp(1.6f, 2.5f)),
                floor((width * MAX_HEIGHT_RATIO - s) / 2),
            )
            MosaicLayout(
                listOf(MosaicTile(0f, 0f, width, rowHeight), MosaicTile(0f, rowHeight + s, width, rowHeight)),
                rowHeight * 2 + s,
            )
        } else {
            val secondWidth = floor((width - s) / 2)
            val firstWidth = width - secondWidth - s
            val height = floor(secondWidth / a.average().toFloat().clamp(0.8f, 1f))
            MosaicLayout(
                listOf(MosaicTile(0f, 0f, firstWidth, height), MosaicTile(firstWidth + s, 0f, secondWidth, height)),
                height,
            )
        }

        3 -> if (a[0] >= WIDE_ASPECT) {
            val topHeight = floor(width / a[0].clamp(1.5f, 2.5f))
            val tileWidth = floor((width - s) / 2)
            val bottomHeight = floor(tileWidth / a.drop(1).average().toFloat().clamp(1f, 4f / 3f))
            val y = topHeight + s
            MosaicLayout(
                listOf(
                    MosaicTile(0f, 0f, width, topHeight),
                    MosaicTile(0f, y, tileWidth, bottomHeight),
                    MosaicTile(tileWidth + s, y, width - tileWidth - s, bottomHeight),
                ),
                y + bottomHeight,
            )
        } else {
            val leftWidth = floor((width - s) * 0.6f)
            val rightWidth = width - leftWidth - s
            val height = floor(leftWidth / a[0].clamp(0.75f, 1f))
            val rightHeight = floor((height - s) / 2)
            val x = leftWidth + s
            MosaicLayout(
                listOf(
                    MosaicTile(0f, 0f, leftWidth, height),
                    MosaicTile(x, 0f, rightWidth, rightHeight),
                    MosaicTile(x, rightHeight + s, rightWidth, height - rightHeight - s),
                ),
                height,
            )
        }

        else -> if (a[0] >= WIDE_ASPECT) {
            val topHeight = floor(width / a[0].clamp(1.5f, 2.5f))
            val tileWidth = floor((width - 2 * s) / 3)
            val y = topHeight + s
            val bottomHeight = floor(tileWidth)
            MosaicLayout(
                listOf(
                    MosaicTile(0f, 0f, width, topHeight),
                    MosaicTile(0f, y, tileWidth, bottomHeight),
                    MosaicTile(tileWidth + s, y, tileWidth, bottomHeight),
                    MosaicTile(2 * (tileWidth + s), y, width - 2 * (tileWidth + s), bottomHeight),
                ),
                y + bottomHeight,
            )
        } else {
            val rightWidth = floor((width - s) / 2)
            val leftWidth = width - rightWidth - s
            val height = floor(leftWidth / a[0].clamp(0.75f, 1f))
            val topHeight = floor((height - s) / 2)
            val bottomY = topHeight + s
            val bottomHeight = height - bottomY
            val x = leftWidth + s
            val halfWidth = floor((rightWidth - s) / 2)
            MosaicLayout(
                listOf(
                    MosaicTile(0f, 0f, leftWidth, height),
                    MosaicTile(x, 0f, rightWidth, topHeight),
                    MosaicTile(x, bottomY, halfWidth, bottomHeight),
                    MosaicTile(x + halfWidth + s, bottomY, rightWidth - halfWidth - s, bottomHeight),
                ),
                height,
            )
        }
    }
}

data class MosaicCorners(val topStart: Boolean, val topEnd: Boolean, val bottomEnd: Boolean, val bottomStart: Boolean)

fun mosaicCorners(tile: MosaicTile, width: Float, height: Float): MosaicCorners {
    val epsilon = 0.5f
    val left = tile.x <= epsilon
    val top = tile.y <= epsilon
    val right = tile.right >= width - epsilon
    val bottom = tile.bottom >= height - epsilon
    return MosaicCorners(
        topStart = left && top,
        topEnd = right && top,
        bottomEnd = right && bottom,
        bottomStart = left && bottom,
    )
}

const val MOSAIC_SPACING = 2f

private const val WIDE_ASPECT = 1.2f

private const val STACKED_PAIR_ASPECT = 1.5f

private const val MAX_HEIGHT_RATIO = 1.25f

private fun Float.clamp(lower: Float, upper: Float): Float = min(max(this, lower), upper)
