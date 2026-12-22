package org.bonchhub.community.feature.semester.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class SemesterProgressTest {
    private val lectures = CourseRow(
        kind = CourseKind.LECTURE,
        occurrences = (0 until 10).map { week -> at(LocalDate.of(2026, 9, 2).plusWeeks(week.toLong()), 9, 0) },
    )
    private val labs = CourseRow(
        kind = CourseKind.LAB,
        occurrences = listOf(at(LocalDate.of(2026, 9, 4), 13, 0), at(LocalDate.of(2026, 9, 18), 13, 0)),
    )
    private val math = SubjectCourse(key = "высшая математика", title = "Высшая математика", rows = listOf(lectures, labs))

    private fun progress(complete: Boolean = true, vararg courses: SubjectCourse = arrayOf(math)) = SemesterProgress(
        groupId = "55210",
        term = SemesterTerm("2026-autumn", "Осенний семестр 2026/2027", LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 31)),
        coverage = SemesterCoverage(weeksTotal = 22, weeksKnown = if (complete) 22 else 9),
        courses = courses.toList(),
    )

    @Test
    fun `a lesson found in its row is its ordinal of the row's total`() {
        val third = lesson(LocalDate.of(2026, 9, 16), LocalTime.of(9, 0), LessonType.LECTURE)

        val standing = progress().standing(third)

        assertEquals(CourseStanding(CourseKind.LECTURE, 3, 10, TotalConfidence.EXACT, lectures.last), standing)
        assertTrue(standing!!.isTotalKnown)
        assertEquals(7, standing.remaining)
    }

    @Test
    fun `while the term is not known whole the total is a lower bound and is not named`() {
        val third = lesson(LocalDate.of(2026, 9, 16), LocalTime.of(9, 0), LessonType.LECTURE)

        val standing = progress(complete = false).standing(third)!!

        assertEquals(3, standing.ordinal)
        assertEquals(TotalConfidence.PARTIAL_SEMESTER, standing.confidence)
        assertFalse(standing.isTotalKnown)
    }

    @Test
    fun `a substitution the snapshot never saw is numbered by its neighbours`() {
        val extra = lesson(LocalDate.of(2026, 9, 18), LocalTime.of(10, 45), LessonType.LECTURE)

        val standing = progress().standing(extra)!!

        assertEquals(4, standing.ordinal)
        assertEquals(11, standing.total)
        assertEquals(TotalConfidence.ADDED_LATER, standing.confidence)
        assertFalse(standing.isTotalKnown)
    }

    @Test
    fun `exams and consultations have no row`() {
        val exam = lesson(LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), LessonType.EXAM)
        val consultation = lesson(LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), LessonType.CONSULTATION)

        assertNull(progress().standing(exam))
        assertNull(progress().standing(consultation))
    }

    @Test
    fun `a lesson with no readable hour is not placed`() {
        assertNull(progress().standing(lesson(LocalDate.of(2026, 9, 2), null, LessonType.LECTURE)))
    }

    @Test
    fun `a discipline is found however the week spelled it`() {
        val spelled = lesson(LocalDate.of(2026, 9, 2), LocalTime.of(9, 0), LessonType.LECTURE, "ВЫСШАЯ  математика (2)")

        assertEquals(1, progress().standing(spelled)?.ordinal)
        assertEquals("теория вероятностей", subjectKey("Теория  Вероятностей "))
        assertEquals("ее", subjectKey("Ёё"))
    }

    @Test
    fun `passed counts the lessons that have started, including the one under way`() {
        val duringThird = at(LocalDate.of(2026, 9, 16), 9, 30)

        assertEquals(3, lectures.passedCount(duringThird))
        assertEquals(7, lectures.remainingCount(duringThird))
        assertEquals(at(LocalDate.of(2026, 9, 23), 9, 0), lectures.next(after = duringThird))
    }

    @Test
    fun `disciplines are ordered by which ends first, the finished ones last and latest first`() {
        val soon = course("Сети", at(LocalDate.of(2026, 10, 1), 9, 0))
        val later = course("Базы данных", at(LocalDate.of(2026, 12, 1), 9, 0))
        val finishedLong = course("Физика", at(LocalDate.of(2026, 9, 3), 9, 0))
        val finishedRecent = course("Химия", at(LocalDate.of(2026, 9, 10), 9, 0))
        val now = at(LocalDate.of(2026, 9, 20), 12, 0)

        val ordered = progress(true, later, finishedLong, soon, finishedRecent).coursesByDeadline(now)

        assertEquals(listOf("Сети", "Базы данных", "Химия", "Физика"), ordered.map { it.title })
    }

    @Test
    fun `the alphabetical order reads «ё» among the «е»`() {
        val ordered = progress(true, course("Ёмкость"), course("Дизайн"), course("Жесть")).coursesByTitle()

        assertEquals(listOf("Дизайн", "Ёмкость", "Жесть"), ordered.map { it.title })
    }

    @Test
    fun `a moment is read with either separator and anything else is dropped`() {
        assertEquals(at(LocalDate.of(2026, 9, 3), 9, 0), parseOccurrence("2026-09-03 09:00"))
        assertEquals(at(LocalDate.of(2026, 9, 3), 9, 0), parseOccurrence("2026-09-03 9.00"))
        assertNull(parseOccurrence("2026-09-03"))
        assertNull(parseOccurrence("2026-02-30 09:00"))
        assertNull(parseOccurrence("сегодня 09:00"))
    }

    @Test
    fun `the share of a term gone is counted by whole days, and only inside it`() {
        val term = SemesterTerm("2026-spring", "", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 10))

        assertEquals(0.0, term.elapsedFraction(LocalDate.of(2026, 2, 1))!!, 1e-9)
        assertEquals(0.5, term.elapsedFraction(LocalDate.of(2026, 2, 6))!!, 1e-9)
        assertNull(term.elapsedFraction(LocalDate.of(2026, 1, 31)))
        assertNull(term.elapsedFraction(LocalDate.of(2026, 2, 11)))
    }

    private fun course(title: String, vararg moments: LocalDateTime) = SubjectCourse(
        key = subjectKey(title),
        title = title,
        rows = listOf(CourseRow(CourseKind.LECTURE, moments.toList().ifEmpty { listOf(at(LocalDate.of(2026, 9, 1), 9, 0)) })),
    )

    private fun lesson(date: LocalDate, start: LocalTime?, type: LessonType, subject: String = "Высшая математика") = Lesson(
        id = "$date-$start-$type",
        date = date,
        pairNumber = "1",
        startTime = start,
        endTime = start?.plusMinutes(95),
        subject = subject,
        type = type,
        teachers = emptyList(),
        rooms = emptyList(),
    )

    private fun at(date: LocalDate, hour: Int, minute: Int) = LocalDateTime.of(date, LocalTime.of(hour, minute))
}
