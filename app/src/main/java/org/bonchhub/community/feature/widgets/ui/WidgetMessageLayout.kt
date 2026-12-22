package org.bonchhub.community.feature.widgets.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

@Immutable
internal data class MessagePlan(
    val titleSize: TextUnit,
    val titleLines: Int,
    val eyebrow: String?,
    val hintLines: Int,
    val centred: Boolean,
    val usedHeight: Float,
    val contentHeight: Float,
)

internal fun planMessage(
    width: Dp,
    height: Dp,
    fontScale: Float,
    title: String,
    hint: String?,
    eyebrows: List<String>,
): MessagePlan {
    val content = height.value - HEIGHT_MARGIN
    val available = width.value
    val attempts = MessageTitleSizes.map { it to MAX_TITLE_LINES } + (MessageTitleSizes.last() to MAX_TITLE_LINES + 1)
    val sized = attempts.firstNotNullOfOrNull { (size, allowed) ->
        val lines = wrappedLines(title, size, fontScale, available, maxLines = MAX_MEASURED_LINES, bold = true)
        (size to lines).takeIf { lines <= allowed && textHeight(size, fontScale, lines) <= content }
    }
    val titleSize = sized?.first ?: MessageTitleSizes.last()
    val titleLines = sized?.second ?: (1..MAX_TITLE_LINES + 1).lastOrNull { textHeight(titleSize, fontScale, it) <= content } ?: 1
    var used = textHeight(titleSize, fontScale, titleLines)
    fun fits(extra: Float) = used + extra <= content

    val eyebrowLine = textHeight(WidgetText.Eyebrow, fontScale) + MESSAGE_EYEBROW_GAP
    val eyebrow = if (eyebrows.isNotEmpty() && fits(eyebrowLine)) {
        used += eyebrowLine
        eyebrows.firstOrNull { textWidth(it, WidgetText.Eyebrow, fontScale, bold = true) <= available } ?: eyebrows.last()
    } else {
        null
    }

    val hintWants = hint?.let { wrappedLines(it, WidgetText.Meta, fontScale, available, maxLines = MAX_MEASURED_LINES) } ?: 0
    val hintHeight = MESSAGE_HINT_GAP + textHeight(WidgetText.Meta, fontScale, hintWants)
    val hintLines = if (hintWants in 1..MAX_HINT_LINES && fits(hintHeight)) { used += hintHeight; hintWants } else 0

    return MessagePlan(
        titleSize = titleSize,
        titleLines = titleLines,
        eyebrow = eyebrow,
        hintLines = hintLines,
        centred = eyebrow == null && hintLines == 0 && titleLines == 1,
        usedHeight = used,
        contentHeight = content,
    )
}

private val MessageTitleSizes = listOf(20.sp, WidgetText.Subject, WidgetText.Body)

private const val MAX_TITLE_LINES = 2
private const val MAX_HINT_LINES = 3
private const val MAX_MEASURED_LINES = 5
private const val HEIGHT_MARGIN = 2f
internal const val MESSAGE_EYEBROW_GAP = 6f
internal const val MESSAGE_HINT_GAP = 4f
