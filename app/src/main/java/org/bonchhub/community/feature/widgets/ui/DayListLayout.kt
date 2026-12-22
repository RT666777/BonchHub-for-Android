package org.bonchhub.community.feature.widgets.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

@Immutable
internal data class DayListPlan(
    val padding: Dp,
    val showHeader: Boolean,
    val header: DayHeaderPlan,
    val rows: List<DayListRow>,
    val hiddenCount: Int,
    val ended: EndedFold,
    val timeWidth: Dp,
    val roomOnLine: Boolean,
    val showTeacher: Boolean,
    val blockWidth: Dp,
    val usedHeight: Float,
    val contentHeight: Float,
)

@Immutable
internal data class DayHeaderText(val title: String, val date: String?, val group: String?)

@Immutable
internal data class DayHeaderPlan(val showDate: Boolean, val showGroup: Boolean)

internal fun planDayHeader(width: Float, fontScale: Float, text: DayHeaderText): DayHeaderPlan {
    var used = textWidth(text.title, WidgetText.Subject, fontScale, bold = true)
    val date = text.date?.let { HEADER_ITEM_GAP + textWidth(it, WidgetText.Meta, fontScale) }
    val showDate = date != null && used + date <= width
    if (showDate) used += date!!
    val group = text.group?.let { HEADER_ITEM_GAP + textWidth(it, WidgetText.Meta, fontScale) }
    return DayHeaderPlan(showDate = showDate, showGroup = group != null && used + group <= width)
}

@Immutable
internal data class DayListRow(val index: Int, val detailed: Boolean)

internal enum class EndedFold { NONE, SUMMARY, LINES }

internal fun planDayList(
    width: Dp,
    height: Dp,
    fontScale: Float,
    lessonCount: Int,
    endedCount: Int,
    showEnded: Boolean,
    compactRows: Boolean,
    showTeacher: Boolean,
    headerText: DayHeaderText,
): DayListPlan {
    val padding = (MIN_PADDING + (height.value - PADDING_FROM_HEIGHT) * PADDING_SLOPE)
        .coerceIn(MIN_PADDING, MAX_PADDING).dp
    val content = (height - padding * 2).value - HEIGHT_MARGIN
    fun line(size: TextUnit) = textHeight(size, fontScale)
    val roomy = width >= ROOMY_WIDTH
    val timeWidth = textWidth(TIME_SAMPLE, WidgetText.Time, fontScale, bold = true) + TIME_SLACK
    val rowWidth = (width - padding * 2).value - 2 * ROW_PADDING_HORIZONTAL - timeWidth - TIME_GAP - TYPE_BAR_INSET
    val roomColumn = ROOM_GAP + textWidth(ROOM_SAMPLE, WidgetText.Body, fontScale, bold = true)
    val roomOnLine = rowWidth - roomColumn >= MIN_SUBJECT_EMS * WidgetText.Body.value * fontScale

    val header = line(WidgetText.Subject) + HEADER_GAP
    val compact = 2 * COMPACT_ROW_PADDING + maxOf(line(WidgetText.Time), line(WidgetText.Body), MARK_GLYPH_SIZE) + ROW_GAP
    val secondLine = line(WidgetText.Eyebrow) + 2 * InlinePillPaddingVertical.value
    val detailedContent = max(
        line(WidgetText.Time) + line(WidgetText.Eyebrow),
        line(WidgetText.Body) + DETAIL_LINE_GAP + secondLine,
    )
    val detailed = 2 * DETAILED_ROW_PADDING + detailedContent + ROW_GAP
    val endedLine = 2 * ENDED_ROW_PADDING + max(line(WidgetText.Meta), MARK_GLYPH_SIZE)
    val overflow = OVERFLOW_TOP + line(WidgetText.Meta)

    val pending = (lessonCount - endedCount).coerceAtLeast(0)
    val keepsEnded = showEnded && endedCount > 0
    val firstRow = when {
        pending > 1 -> compact + overflow
        pending == 1 -> compact
        keepsEnded -> endedLine
        else -> 0f
    }
    val showHeader = header + firstRow <= content
    var used = if (showHeader) header else 0f

    var shown = 0
    while (shown < min(pending, MAX_PENDING_ROWS)) {
        val candidate = shown + 1
        val needed = used + compact * candidate + if (candidate < pending) overflow else 0f
        if (needed > content && shown > 0) break
        shown = candidate
        if (needed > content) break
    }
    used += compact * shown + if (shown < pending) overflow else 0f

    val upgrade = detailed - compact
    val nextDetailed = !compactRows && shown > 0 && used + upgrade <= content
    if (nextDetailed) used += upgrade

    var ended = EndedFold.NONE
    if (keepsEnded && used + endedLine <= content) {
        ended = if (endedCount == 1) EndedFold.LINES else EndedFold.SUMMARY
        used += endedLine
    }

    var detailedRows = if (nextDetailed) 1 else 0
    while (nextDetailed && detailedRows < shown && used + upgrade <= content) {
        used += upgrade
        detailedRows++
    }

    if (ended == EndedFold.SUMMARY && endedCount <= MAX_ENDED_LINES) {
        val more = endedLine * (endedCount - 1)
        if (used + more <= content) {
            ended = EndedFold.LINES
            used += more
        }
    }

    return DayListPlan(
        padding = padding,
        showHeader = showHeader,
        header = planDayHeader((width - padding * 2).value, fontScale, headerText),
        rows = List(shown) { offset -> DayListRow(index = endedCount + offset, detailed = offset < detailedRows) },
        hiddenCount = pending - shown,
        ended = ended,
        timeWidth = timeWidth.dp,
        roomOnLine = roomOnLine,
        showTeacher = showTeacher && roomy,
        blockWidth = (if (roomOnLine) rowWidth - roomColumn else rowWidth).dp,
        usedHeight = used,
        contentHeight = content,
    )
}

private const val ROOM_SAMPLE = "000/0"
internal const val ROOM_GAP = 8f

private const val MIN_SUBJECT_EMS = 5f

internal const val HEADER_ITEM_GAP = 8f

private const val MIN_PADDING = 10f
private const val MAX_PADDING = 14f
private const val PADDING_FROM_HEIGHT = 110f
private const val PADDING_SLOPE = 0.1f

private const val HEIGHT_MARGIN = 2f

internal const val MAX_PENDING_ROWS = 7

private const val MAX_ENDED_LINES = 4

private const val TIME_SAMPLE = "00:00"
private const val TIME_SLACK = 2f

internal const val HEADER_GAP = 8f
internal const val ROW_GAP = 3f
internal const val ROW_PADDING_HORIZONTAL = 10f
internal const val COMPACT_ROW_PADDING = 6f
internal const val DETAILED_ROW_PADDING = 7f
internal const val DETAIL_LINE_GAP = 1f
internal const val ENDED_ROW_PADDING = 3f
internal const val OVERFLOW_TOP = 4f

internal const val TIME_GAP = 10f
