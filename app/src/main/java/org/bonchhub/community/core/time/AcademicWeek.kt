package org.bonchhub.community.core.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class AcademicWeek(
    val number: Int,
    val term: Term,
) {
    enum class Term { AUTUMN, SPRING }

    val isEven: Boolean get() = number % 2 == 0

    companion object {
        fun containing(date: LocalDate): AcademicWeek? {
            val monday = date.startOfStudyWeek()
            val autumnStart = autumnStart(monday.year)
            if (monday >= autumnStart) return weekOf(Term.AUTUMN, autumnStart, monday)

            if (monday >= autumnStart.minusWeeks(1)) return null
            val previousAutumn = autumnStart(monday.year - 1)
            val springStart = previousAutumn.plusWeeks(AUTUMN_TERM_WEEKS.toLong())
            return if (monday >= springStart) {
                weekOf(Term.SPRING, springStart, monday)
            } else {
                weekOf(Term.AUTUMN, previousAutumn, monday)
            }
        }

        fun autumnStart(year: Int): LocalDate {
            val septemberFirst = LocalDate.of(year, 9, 1)
            val monday = septemberFirst.startOfStudyWeek()
            return if (septemberFirst.dayOfWeek <= DayOfWeek.THURSDAY) monday else monday.plusWeeks(1)
        }

        private fun weekOf(term: Term, termStart: LocalDate, monday: LocalDate) =
            AcademicWeek(
                number = (ChronoUnit.DAYS.between(termStart, monday) / 7).toInt() + 1,
                term = term,
            )
    }
}

const val AUTUMN_TERM_WEEKS = 23
