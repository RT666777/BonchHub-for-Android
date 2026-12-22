package org.bonchhub.community.feature.schedule.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SchedulePagingTest {
    private val monday = LocalDate.of(2026, 2, 9)
    private val pages = StudyDayPages.startingAt(monday)

    @Test
    fun `the centre page is the day the mapping starts on`() {
        assertEquals(monday, pages.dateAt(SCHEDULE_CENTER_PAGE))
    }

    @Test
    fun `consecutive pages walk the study week`() {
        val dates = (0..5).map { pages.dateAt(SCHEDULE_CENTER_PAGE + it) }

        assertEquals(monday.datesUntil(monday.plusDays(6)).toList(), dates)
    }

    @Test
    fun `the page after Saturday is the next Monday, never Sunday`() {
        assertEquals(monday.plusWeeks(1), pages.dateAt(SCHEDULE_CENTER_PAGE + 6))
    }

    @Test
    fun `the page before the starting Monday is the previous Saturday`() {
        assertEquals(monday.minusDays(2), pages.dateAt(SCHEDULE_CENTER_PAGE - 1))
    }

    @Test
    fun `a jump to the neighbouring day needs no seam`() {
        val jump = pages.jumpTo(monday.plusDays(1), SCHEDULE_CENTER_PAGE)

        assertEquals(SCHEDULE_CENTER_PAGE + 1, jump.page)
        assertNull(jump.pages.seam)
    }

    @Test
    fun `a distant day is moved next door so the slide is a single page`() {
        val friday = monday.plusDays(4)

        val jump = pages.jumpTo(friday, SCHEDULE_CENTER_PAGE)

        assertEquals(SCHEDULE_CENTER_PAGE + 1, jump.page)
        assertEquals(friday, jump.pages.dateAt(jump.page))
    }

    @Test
    fun `the page being left keeps its day while the jump is in flight`() {
        val jump = pages.jumpTo(monday.plusDays(4), SCHEDULE_CENTER_PAGE)

        assertEquals(monday, jump.pages.dateAt(SCHEDULE_CENTER_PAGE))
    }

    @Test
    fun `a backwards jump moves the target to the page on the left`() {
        val start = pages.jumpTo(monday.plusDays(4), SCHEDULE_CENTER_PAGE).pages
            .settledAt(SCHEDULE_CENTER_PAGE + 1)

        val jump = start.jumpTo(monday, SCHEDULE_CENTER_PAGE + 1)

        assertEquals(SCHEDULE_CENTER_PAGE, jump.page)
        assertEquals(monday, jump.pages.dateAt(jump.page))
        assertEquals(monday.plusDays(4), jump.pages.dateAt(SCHEDULE_CENTER_PAGE + 1))
    }

    @Test
    fun `settling folds the seam away and leaves the visible day alone`() {
        val jump = pages.jumpTo(monday.plusDays(4), SCHEDULE_CENTER_PAGE)

        val settled = jump.pages.settledAt(jump.page)

        assertNull(settled.seam)
        assertEquals(monday.plusDays(4), settled.dateAt(jump.page))
        assertEquals(monday.plusDays(3), settled.dateAt(jump.page - 1))
    }

    @Test
    fun `settling a mapping without a seam changes nothing`() {
        assertEquals(pages, pages.settledAt(SCHEDULE_CENTER_PAGE + 2))
    }

    @Test
    fun `the indicator sits on the day the pager rests on`() {
        val offset = pages.selectionOffsetWithin(monday, SCHEDULE_CENTER_PAGE + 3, pageOffset = 0f)

        assertEquals(3f, offset, TOLERANCE)
    }

    @Test
    fun `the indicator is halfway between the days a half-finished swipe joins`() {
        val offset = pages.selectionOffsetWithin(monday, SCHEDULE_CENTER_PAGE, pageOffset = 0.5f)

        assertEquals(0.5f, offset, TOLERANCE)
    }

    @Test
    fun `the indicator crosses the days a jump joins, not the pages`() {
        val jumping = pages.jumpTo(monday.plusDays(4), SCHEDULE_CENTER_PAGE).pages

        val offset = jumping.selectionOffsetWithin(monday, SCHEDULE_CENTER_PAGE, pageOffset = 0.25f)

        assertEquals(1f, offset, TOLERANCE)
    }

    @Test
    fun `the indicator stops at the edge of the week it is drawn in`() {
        val nextWeek = pages.selectionOffsetWithin(
            weekStart = monday.plusWeeks(1),
            page = SCHEDULE_CENTER_PAGE,
            pageOffset = 0f,
        )
        val previousWeek = pages.selectionOffsetWithin(
            weekStart = monday.minusWeeks(1),
            page = SCHEDULE_CENTER_PAGE,
            pageOffset = 0f,
        )

        assertEquals(0f, nextWeek, TOLERANCE)
        assertEquals(5f, previousWeek, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
