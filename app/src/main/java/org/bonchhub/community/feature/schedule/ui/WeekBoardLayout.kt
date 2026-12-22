package org.bonchhub.community.feature.schedule.ui

enum class WeekBoardDensity {
    DETAILED,

    COMPACT,

    SCROLLING,
}

data class WeekBoardMetrics(
    val header: Float,
    val detailedLine: Float,
    val compactLine: Float,
    val cardPadding: Float,
    val headerSpacing: Float,
    val cardSpacing: Float,
    val verticalInset: Float,
)

data class WeekBoardPlan(val density: WeekBoardDensity, val extraPerRow: Float)

fun weekBoardRowLines(lessonLinesPerDay: List<Int>, columns: Int = 2): List<Int> =
    lessonLinesPerDay.chunked(columns).map { row -> row.maxOf { it.coerceAtLeast(1) } }

fun planWeekBoard(rowLines: List<Int>, availableHeight: Float, metrics: WeekBoardMetrics): WeekBoardPlan {
    if (rowLines.isEmpty()) return WeekBoardPlan(WeekBoardDensity.DETAILED, 0f)
    val space = availableHeight -
        metrics.verticalInset * 2 -
        metrics.cardSpacing * (rowLines.size - 1)

    fun needed(line: Float) = rowLines.sumOf { lines -> naturalRowHeight(lines, line, metrics).toDouble() }.toFloat()

    val detailed = needed(metrics.detailedLine)
    if (detailed <= space) {
        return WeekBoardPlan(WeekBoardDensity.DETAILED, (space - detailed) / rowLines.size)
    }
    val compact = needed(metrics.compactLine)
    if (compact <= space) {
        return WeekBoardPlan(WeekBoardDensity.COMPACT, (space - compact) / rowLines.size)
    }
    return WeekBoardPlan(WeekBoardDensity.SCROLLING, 0f)
}

fun naturalRowHeight(lines: Int, line: Float, metrics: WeekBoardMetrics): Float =
    metrics.cardPadding * 2 + metrics.header + metrics.headerSpacing + lines * line
