package org.bonchhub.community.feature.schedule.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WeekBoardLayoutTest {
    private val metrics = WeekBoardMetrics(
        header = 20f,
        detailedLine = 38f,
        compactLine = 24f,
        cardPadding = 10f,
        headerSpacing = 6f,
        cardSpacing = 10f,
        verticalInset = 12f,
    )

    @Test
    fun `a row is as tall as the busier of its two days, and a free day still takes a line`() {
        assertEquals(listOf(3, 4, 1), weekBoardRowLines(listOf(3, 2, 0, 4, 0, 0)))
    }

    @Test
    fun `on a wide window the week is two rows of three, each as tall as its busiest day`() {
        assertEquals(listOf(3, 4), weekBoardRowLines(listOf(3, 2, 0, 4, 0, 0), columns = 3))
        assertEquals(listOf(1, 1), weekBoardRowLines(List(6) { 0 }, columns = 3))
    }

    @Test
    fun `an ordinary week fits in two lines a pair, with the slack shared between the rows`() {
        val rows = listOf(3, 3, 2)
        val natural = rows.sumOf { naturalRowHeight(it, metrics.detailedLine, metrics).toDouble() }.toFloat()
        val available = 700f

        val plan = planWeekBoard(rows, available, metrics)

        assertEquals(WeekBoardDensity.DETAILED, plan.density)
        val space = available - metrics.verticalInset * 2 - metrics.cardSpacing * 2
        assertEquals((space - natural) / 3, plan.extraPerRow, 0.01f)
    }

    @Test
    fun `a heavy week drops to one line a pair before it scrolls`() {
        assertEquals(WeekBoardDensity.COMPACT, planWeekBoard(listOf(5, 5, 4), 600f, metrics).density)
        assertEquals(WeekBoardDensity.SCROLLING, planWeekBoard(listOf(6, 6, 6), 400f, metrics).density)
        assertEquals(0f, planWeekBoard(listOf(6, 6, 6), 400f, metrics).extraPerRow)
    }
}
