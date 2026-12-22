package org.bonchhub.community.feature.widgets.ui

import androidx.compose.ui.unit.TextUnit
import kotlin.math.ceil

internal fun textHeight(size: TextUnit, fontScale: Float, lines: Int = 1): Float =
    size.value * fontScale * (ROBOTO_LINE_ADVANCE * lines + ROBOTO_FONT_PADDING)

internal fun baselineDrop(size: TextUnit, fontScale: Float): Float =
    size.value * fontScale * ROBOTO_BOX_DESCENT

internal fun textWidth(text: String, size: TextUnit, fontScale: Float, bold: Boolean = false): Float {
    val advances = if (bold) BoldAdvances else RegularAdvances
    val fallback = if (bold) BOLD_FALLBACK_ADVANCE else REGULAR_FALLBACK_ADVANCE
    val units = text.sumOf { char ->
        val index = MeasuredGlyphs.indexOf(char)
        when {
            char == ' ' -> SPACE_ADVANCE
            index >= 0 -> advances[index]
            else -> fallback
        }
    }
    return units / ADVANCE_UNITS * size.value * fontScale * WIDTH_SAFETY
}

internal fun wrappedLines(
    text: String,
    size: TextUnit,
    fontScale: Float,
    width: Float,
    maxLines: Int,
    bold: Boolean = false,
): Int {
    if (width <= 0f) return maxLines
    val space = textWidth(" ", size, fontScale, bold)
    var lines = 1
    var used = 0f
    text.split(' ').filter(String::isNotEmpty).forEach { word ->
        val wordWidth = textWidth(word, size, fontScale, bold)
        val joined = if (used == 0f) wordWidth else used + space + wordWidth
        if (joined <= width) {
            used = joined
        } else {
            if (used != 0f) lines++
            val spans = ceil(wordWidth / width).toInt().coerceAtLeast(1)
            lines += spans - 1
            used = wordWidth - (spans - 1) * width
        }
        if (lines >= maxLines) return maxLines
    }
    return lines.coerceAtMost(maxLines)
}

private const val MeasuredGlyphs =
    "абвгдеёжзийклмнопрстуфхцчшщъыьэюяАБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯabcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.,:;!?-–—·/()№«»'\"+%"

private val RegularAdvances = intArrayOf(
    543, 553, 571, 393, 603, 530, 530, 766, 507, 577, 577, 540, 578, 741, 576, 570, 577, 561, 523, 486,
    466, 718, 496, 584, 543, 809, 827, 620, 776, 542, 538, 816, 548, 652, 630, 623, 471, 751, 568, 568,
    907, 593, 713, 713, 642, 708, 873, 713, 687, 713, 630, 636, 596, 628, 771, 626, 717, 684, 940, 968,
    758, 864, 627, 674, 894, 636, 543, 561, 523, 563, 530, 335, 561, 550, 243, 239, 506, 243, 876, 552,
    570, 561, 568, 338, 516, 327, 551, 484, 751, 496, 473, 496, 652, 623, 650, 656, 568, 552, 681, 713,
    271, 551, 627, 538, 873, 713, 687, 630, 687, 616, 593, 596, 648, 636, 887, 626, 600, 599, 562, 562,
    562, 562, 562, 562, 562, 562, 562, 562, 263, 196, 242, 211, 257, 472, 276, 656, 780, 261, 412, 342,
    348, 1028, 469, 468, 122, 320, 567, 732,
)

private val BoldAdvances = intArrayOf(
    535, 570, 564, 360, 630, 540, 540, 857, 514, 566, 566, 562, 567, 759, 565, 564, 566, 562, 520, 515,
    497, 724, 508, 600, 553, 827, 878, 658, 828, 558, 519, 811, 559, 671, 626, 638, 477, 745, 562, 562,
    999, 617, 699, 699, 645, 706, 875, 706, 689, 707, 644, 640, 619, 631, 816, 634, 745, 694, 958, 1021,
    772, 869, 624, 648, 946, 593, 535, 562, 520, 562, 540, 346, 571, 560, 264, 260, 534, 264, 866, 560,
    564, 562, 563, 366, 513, 338, 560, 506, 734, 508, 503, 508, 671, 638, 654, 649, 562, 548, 681, 706,
    292, 558, 635, 541, 875, 705, 689, 644, 689, 640, 615, 619, 659, 653, 875, 634, 619, 606, 573, 573,
    573, 573, 573, 573, 573, 573, 573, 573, 290, 246, 281, 263, 270, 497, 394, 630, 761, 301, 371, 349,
    351, 1013, 500, 500, 132, 318, 544, 739,
)

private const val ADVANCE_UNITS = 1000f
private const val SPACE_ADVANCE = 248

private const val REGULAR_FALLBACK_ADVANCE = 720
private const val BOLD_FALLBACK_ADVANCE = 760

private const val ROBOTO_LINE_ADVANCE = 1.172f
private const val ROBOTO_FONT_PADDING = 0.156f
private const val ROBOTO_BOX_DESCENT = 0.2715f

private const val WIDTH_SAFETY = 1.06f
