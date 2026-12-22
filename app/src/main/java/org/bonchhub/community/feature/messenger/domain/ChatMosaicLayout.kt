package org.bonchhub.community.feature.messenger.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class MosaicEdges(
    val top: Boolean = false,
    val bottom: Boolean = false,
    val left: Boolean = false,
    val right: Boolean = false,
) {
    companion object {
        val All = MosaicEdges(top = true, bottom = true, left = true, right = true)
    }
}

data class ChatMosaicItem(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val edges: MosaicEdges,
) {
    val right: Double get() = x + width
    val bottom: Double get() = y + height
}

data class ChatMosaicResult(val items: List<ChatMosaicItem>, val width: Double, val height: Double)

const val CHAT_MOSAIC_SPACING = 1.0

const val CHAT_MEDIA_MAX_WIDTH = 300.0
const val CHAT_MEDIA_MAX_HEIGHT = 380.0

const val CHAT_MEDIA_MIN_WIDTH = 170.0
const val CHAT_MEDIA_MIN_HEIGHT = 74.0

private const val UNKNOWN_SIDE = 256.0

fun chatAlbumLayout(pixelSizes: List<Pair<Int, Int>>, maximumWidth: Double): ChatMosaicResult {
    if (pixelSizes.isEmpty()) return ChatMosaicResult(emptyList(), 0.0, 0.0)
    if (pixelSizes.size == 1) {
        val (width, height) = displaySize(pixelSizes[0].first, pixelSizes[0].second, maximumWidth)
        return ChatMosaicResult(listOf(ChatMosaicItem(0.0, 0.0, width, height, MosaicEdges.All)), width, height)
    }
    return chatMosaicLayout(
        maxWidth = albumMaximumSize(maximumWidth).first,
        maxHeight = albumMaximumSize(maximumWidth).second,
        sizes = pixelSizes.map { (w, h) ->
            if (w > 0 && h > 0) w.toDouble() to h.toDouble() else UNKNOWN_SIDE to UNKNOWN_SIDE
        },
    )
}

fun albumMaximumSize(maximumWidth: Double): Pair<Double, Double> {
    val width = max(1.0, maximumWidth)
    if (width >= CHAT_MEDIA_MAX_WIDTH) return CHAT_MEDIA_MAX_WIDTH to CHAT_MEDIA_MAX_HEIGHT
    return width to floor(CHAT_MEDIA_MAX_HEIGHT * width / CHAT_MEDIA_MAX_WIDTH)
}

fun displaySize(pixelWidth: Int, pixelHeight: Int, maximumWidth: Double): Pair<Double, Double> {
    val maxWidth = max(1.0, min(CHAT_MEDIA_MAX_WIDTH, maximumWidth))
    if (pixelWidth <= 0 || pixelHeight <= 0) return maxWidth to floor(maxWidth * 0.75)
    val scale = min(maxWidth / pixelWidth, CHAT_MEDIA_MAX_HEIGHT / pixelHeight)
    val width = max(floor(pixelWidth * scale), min(CHAT_MEDIA_MIN_WIDTH, maxWidth))
    val height = max(floor(pixelHeight * scale), CHAT_MEDIA_MIN_HEIGHT)
    return width to height
}

private fun roundAway(value: Double): Double = if (value >= 0) floor(value + 0.5) else -floor(-value + 0.5)

private class Info(val aspect: Double) {
    var x = 0.0
    var y = 0.0
    var width = 0.0
    var height = 0.0
    var edges = MosaicEdges()

    fun set(x: Double, y: Double, width: Double, height: Double, edges: MosaicEdges) {
        this.x = x
        this.y = y
        this.width = width
        this.height = height
        this.edges = edges
    }
}

private class Attempt(val lineCounts: List<Int>, val heights: List<Double>)

fun chatMosaicLayout(
    maxWidth: Double,
    maxHeight: Double,
    sizes: List<Pair<Double, Double>>,
    spacing: Double = CHAT_MOSAIC_SPACING,
): ChatMosaicResult {
    val proportions = StringBuilder()
    var averageAspect = 1.0
    var forceCalc = false

    val infos = sizes.map { (width, height) ->
        val aspect = if (height == 0.0) 1.0 else width / height
        proportions.append(
            when {
                aspect > 1.2 -> 'w'
                aspect < 0.8 -> 'n'
                else -> 'q'
            },
        )
        if (aspect > 2) forceCalc = true
        averageAspect += aspect
        Info(aspect)
    }
    val prop = proportions.toString()

    val minWidth = 68.0
    val minHeight = 81.0
    val maxAspect = maxWidth / maxHeight
    if (infos.isNotEmpty()) averageAspect /= infos.size

    if (!forceCalc) {
        when (infos.size) {
            2 -> {
                val a0 = infos[0].aspect
                val a1 = infos[1].aspect
                if (prop == "ww" && averageAspect > 1.4 * maxAspect && a1 - a0 < 0.2) {
                    val width = maxWidth
                    val height = floor(min(width / a0, min(width / a1, (maxHeight - spacing) / 2)))
                    infos[0].set(0.0, 0.0, width, height, MosaicEdges(top = true, left = true, right = true))
                    infos[1].set(0.0, height + spacing, width, height, MosaicEdges(bottom = true, left = true, right = true))
                } else if (prop == "ww" || prop == "qq") {
                    val width = (maxWidth - spacing) / 2
                    val height = floor(min(width / a0, min(width / a1, maxHeight)))
                    infos[0].set(0.0, 0.0, width, height, MosaicEdges(top = true, left = true, bottom = true))
                    infos[1].set(width + spacing, 0.0, width, height, MosaicEdges(top = true, right = true, bottom = true))
                } else {
                    val secondWidth = floor(
                        min(0.5 * (maxWidth - spacing), roundAway((maxWidth - spacing) / a0 / (1 / a0 + 1 / a1))),
                    )
                    val firstWidth = maxWidth - secondWidth - spacing
                    val height = floor(min(maxHeight, roundAway(min(firstWidth / a0, secondWidth / a1))))
                    infos[0].set(0.0, 0.0, firstWidth, height, MosaicEdges(top = true, left = true, bottom = true))
                    infos[1].set(firstWidth + spacing, 0.0, secondWidth, height, MosaicEdges(top = true, right = true, bottom = true))
                }
            }

            3 -> {
                val a0 = infos[0].aspect
                val a1 = infos[1].aspect
                val a2 = infos[2].aspect
                if (prop.startsWith("n")) {
                    val firstHeight = maxHeight
                    val thirdHeight = min((maxHeight - spacing) * 0.5, roundAway(a1 * (maxWidth - spacing) / (a2 + a1)))
                    val secondHeight = maxHeight - thirdHeight - spacing
                    val rightWidth = max(minWidth, min((maxWidth - spacing) * 0.5, roundAway(min(thirdHeight * a2, secondHeight * a1))))
                    val leftWidth = roundAway(min(firstHeight * a0, maxWidth - spacing - rightWidth))
                    infos[0].set(0.0, 0.0, leftWidth, firstHeight, MosaicEdges(top = true, left = true, bottom = true))
                    infos[1].set(leftWidth + spacing, 0.0, rightWidth, secondHeight, MosaicEdges(right = true, top = true))
                    infos[2].set(
                        leftWidth + spacing, secondHeight + spacing, rightWidth, thirdHeight,
                        MosaicEdges(right = true, bottom = true),
                    )
                } else {
                    val firstHeight = floor(min(maxWidth / a0, (maxHeight - spacing) * 0.66))
                    infos[0].set(0.0, 0.0, maxWidth, firstHeight, MosaicEdges(top = true, left = true, right = true))
                    val width = (maxWidth - spacing) / 2
                    val secondHeight = min(maxHeight - firstHeight - spacing, roundAway(min(width / a1, width / a2)))
                    infos[1].set(0.0, firstHeight + spacing, width, secondHeight, MosaicEdges(left = true, bottom = true))
                    infos[2].set(width + spacing, firstHeight + spacing, width, secondHeight, MosaicEdges(right = true, bottom = true))
                }
            }

            4 -> {
                val a0 = infos[0].aspect
                val a1 = infos[1].aspect
                val a2 = infos[2].aspect
                val a3 = infos[3].aspect
                if (prop == "wwww" || prop.startsWith("w")) {
                    val w = maxWidth
                    val h0 = roundAway(min(w / a0, (maxHeight - spacing) * 0.66))
                    infos[0].set(0.0, 0.0, w, h0, MosaicEdges(top = true, left = true, right = true))

                    var h = roundAway((maxWidth - 2 * spacing) / (a1 + a2 + a3))
                    val w0 = max(minWidth, min((maxWidth - 2 * spacing) * 0.4, h * a1))
                    val w2 = max(max(minWidth, (maxWidth - 2 * spacing) * 0.33), h * a3)
                    val w1 = w - w0 - w2 - 2 * spacing
                    h = max(minHeight, min(maxHeight - h0 - spacing, h))
                    infos[1].set(0.0, h0 + spacing, w0, h, MosaicEdges(left = true, bottom = true))
                    infos[2].set(w0 + spacing, h0 + spacing, w1, h, MosaicEdges(bottom = true))
                    infos[3].set(w0 + w1 + 2 * spacing, h0 + spacing, w2, h, MosaicEdges(right = true, bottom = true))
                } else {
                    val h = maxHeight
                    val w0 = roundAway(min(h * a0, (maxWidth - spacing) * 0.6))
                    infos[0].set(0.0, 0.0, w0, h, MosaicEdges(top = true, left = true, bottom = true))

                    var w = roundAway((maxHeight - 2 * spacing) / (1 / a1 + 1 / a2 + 1 / a3))
                    val h0 = floor(w / a1)
                    val h1 = floor(w / a2)
                    val h2 = h - h0 - h1 - 2 * spacing
                    w = max(minWidth, min(maxWidth - w0 - spacing, w))
                    infos[1].set(w0 + spacing, 0.0, w, h0, MosaicEdges(right = true, top = true))
                    infos[2].set(w0 + spacing, h0 + spacing, w, h1, MosaicEdges(right = true))
                    infos[3].set(w0 + spacing, h0 + h1 + 2 * spacing, w, h2, MosaicEdges(right = true, bottom = true))
                }
            }
        }
    }

    if (forceCalc || infos.size >= 5) {
        layoutInRows(infos, maxWidth, maxHeight, spacing, averageAspect, minWidth)
    }

    var width = 0.0
    var height = 0.0
    for (info in infos) {
        width = max(width, roundAway(info.x + info.width))
        height = max(height, roundAway(info.y + info.height))
    }

    if (width > maxWidth && width > 0) {
        val scale = maxWidth / width
        for (info in infos) {
            info.set(info.x * scale, info.y * scale, info.width * scale, info.height * scale, info.edges)
        }
        width = maxWidth
        height = roundAway(height * scale)
    }
    return ChatMosaicResult(
        items = infos.map { ChatMosaicItem(it.x, it.y, it.width, it.height, it.edges) },
        width = width,
        height = height,
    )
}

private fun layoutInRows(
    infos: List<Info>,
    maxWidth: Double,
    maxHeight: Double,
    spacing: Double,
    averageAspect: Double,
    minWidth: Double,
) {
    val cropped = infos.map { info ->
        val ratio = if (averageAspect > 1.1) max(1.0, info.aspect) else min(1.0, info.aspect)
        max(0.66667, min(1.7, ratio))
    }
    val count = cropped.size
    if (count <= 1) {
        val height = floor(min(maxWidth / max(cropped.firstOrNull() ?: 1.0, 0.01), maxHeight))
        infos.firstOrNull()?.set(0.0, 0.0, maxWidth, height, MosaicEdges.All)
        return
    }

    fun multiHeight(from: Int, until: Int): Double {
        var sum = 0.0
        for (index in from until until) sum += cropped[index]
        return (maxWidth - (until - from - 1) * spacing) / sum
    }

    val attempts = ArrayList<Attempt>()

    for (first in 1 until count) {
        val second = count - first
        if (first > 3 || second > 3) continue
        attempts += Attempt(listOf(first, second), listOf(multiHeight(0, first), multiHeight(first, count)))
    }

    if (count - 1 > 1) {
        for (first in 1 until count - 1) {
            for (second in 1 until count - first) {
                val third = count - first - second
                if (first > 3 || second > (if (averageAspect < 0.85) 4 else 3) || third > 3) continue
                attempts += Attempt(
                    listOf(first, second, third),
                    listOf(
                        multiHeight(0, first),
                        multiHeight(first, count - third),
                        multiHeight(first + second, count),
                    ),
                )
            }
        }
    }

    if (count - 2 > 1) {
        for (first in 1 until count - 2) {
            if (count - first < 2) continue
            for (second in 1 until count - first) {
                if (count - first - second <= 1) continue
                for (third in 1 until count - first - second) {
                    val fourth = count - first - second - third
                    if (first > 3 || second > 3 || third > 3 || fourth > 3) continue
                    attempts += Attempt(
                        listOf(first, second, third, fourth),
                        listOf(
                            multiHeight(0, first),
                            multiHeight(first, count - third - fourth),
                            multiHeight(first + second, count - fourth),
                            multiHeight(first + second + third, count),
                        ),
                    )
                }
            }
        }
    }

    val targetHeight = floor(maxWidth / 3 * 4)
    var optimal: Attempt? = null
    var optimalDiff = 0.0
    for (attempt in attempts) {
        var totalHeight = spacing * (attempt.heights.size - 1)
        var minLineHeight = Double.MAX_VALUE
        for (height in attempt.heights) {
            totalHeight += floor(height)
            minLineHeight = min(minLineHeight, totalHeight)
        }
        var diff = abs(totalHeight - targetHeight)
        val lines = attempt.lineCounts
        if (lines.size > 1 &&
            (lines[0] > lines[1] || (lines.size > 2 && lines[1] > lines[2]) || (lines.size > 3 && lines[2] > lines[3]))
        ) {
            diff *= 1.5
        }
        if (minLineHeight < minWidth) diff *= 1.5
        if (optimal == null || diff < optimalDiff) {
            optimal = attempt
            optimalDiff = diff
        }
    }
    val chosen = optimal ?: return

    var index = 0
    var y = 0.0
    chosen.lineCounts.forEachIndexed { row, rowCount ->
        val lineHeight = ceil(chosen.heights[row])
        var x = 0.0
        val isTop = row == 0
        val isBottom = row == chosen.lineCounts.size - 1
        for (column in 0 until rowCount) {
            val width = ceil(cropped[index] * lineHeight)
            infos[index].set(
                x, y, width, lineHeight,
                MosaicEdges(top = isTop, bottom = isBottom, left = column == 0, right = column == rowCount - 1),
            )
            x += width + spacing
            index += 1
        }
        y += lineHeight + spacing
    }

    index = 0
    var widest = 0.0
    val lastIndices = ArrayList<Int>()
    for (rowCount in chosen.lineCounts) {
        index += rowCount
        lastIndices += index - 1
        widest = max(widest, infos[index - 1].x + infos[index - 1].width)
    }
    for (last in lastIndices) {
        val info = infos[last]
        info.set(info.x, info.y, max(info.width, widest - info.x), info.height, info.edges)
    }
}
