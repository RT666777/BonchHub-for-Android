package org.bonchhub.community.feature.schedule.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.core.time.normalizeToStudyDay
import org.bonchhub.community.core.time.plusStudyDays
import org.bonchhub.community.core.time.studyDaysUntil
import java.time.LocalDate
import kotlin.math.abs

private const val WEEKS_EACH_WAY = 1_000

internal const val SCHEDULE_PAGE_COUNT = STUDY_DAYS_PER_WEEK * WEEKS_EACH_WAY * 2
internal const val SCHEDULE_CENTER_PAGE = STUDY_DAYS_PER_WEEK * WEEKS_EACH_WAY

private const val LAST_DAY_OFFSET = (STUDY_DAYS_PER_WEEK - 1).toFloat()

@Immutable
internal data class StudyDayPages(
    val originPage: Int,
    val originDate: LocalDate,
    val seam: Seam? = null,
) {
    fun dateAt(page: Int): LocalDate = when {
        seam != null && seam.covers(page) -> seam.dateAt(page)
        else -> originDate.plusStudyDays(page - originPage)
    }

    fun jumpTo(date: LocalDate, fromPage: Int): Jump {
        val from = dateAt(fromPage)
        val forward = date > from
        val pivot = if (forward) fromPage + 1 else fromPage - 1
        val rebased = StudyDayPages(fromPage, from)
        val pages = when (date) {
            rebased.dateAt(pivot) -> rebased
            else -> rebased.copy(seam = Seam(pivot, forward, date))
        }
        return Jump(pages, pivot)
    }

    fun settledAt(page: Int): StudyDayPages =
        if (seam == null) this else StudyDayPages(page, dateAt(page))

    fun selectionOffsetWithin(weekStart: LocalDate, page: Int, pageOffset: Float): Float {
        val neighbour = if (pageOffset >= 0f) page + 1 else page - 1
        val from = weekStart.studyDaysUntil(dateAt(page)).toFloat()
        val to = weekStart.studyDaysUntil(dateAt(neighbour)).toFloat()
        return (from + (to - from) * abs(pageOffset)).coerceIn(0f, LAST_DAY_OFFSET)
    }

    @Immutable
    internal data class Seam(val pivotPage: Int, val forward: Boolean, val date: LocalDate) {
        fun covers(page: Int): Boolean = if (forward) page >= pivotPage else page <= pivotPage

        fun dateAt(page: Int): LocalDate = date.plusStudyDays(page - pivotPage)
    }

    internal data class Jump(val pages: StudyDayPages, val page: Int)

    companion object {
        fun startingAt(date: LocalDate): StudyDayPages =
            StudyDayPages(SCHEDULE_CENTER_PAGE, date.normalizeToStudyDay())
    }
}
