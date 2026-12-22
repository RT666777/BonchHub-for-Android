package org.bonchhub.community.feature.semester.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class SemesterRecordTest {
    private val term = SemesterTerm("2026-autumn", "Осенний семестр 2026/2027", LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 31))

    private val networks = course(
        "Сети связи",
        CourseKind.LECTURE to listOf("2026-09-07 09:00", "2026-09-14 09:00", "2026-09-21 09:00", "2026-09-28 09:00"),
        CourseKind.PRACTICE to listOf("2026-09-07 10:45", "2026-09-14 10:45", "2026-09-21 10:45", "2026-09-28 10:45"),
    )
    private val databases = course(
        "Базы данных",
        CourseKind.LAB to listOf("2026-09-08 13:00", "2026-09-15 13:00", "2026-09-22 13:00"),
    )
    private val discrete = course("Дискретная математика", CourseKind.LECTURE to listOf("2026-09-09 09:00"))
    private val higher = course("Высшая математика", CourseKind.LECTURE to listOf("2026-09-10 09:00"))
    private val courses = listOf(networks, databases, discrete, higher)

    private val record = SemesterRecord.build(
        term = term,
        courses = courses,
        journal = listOf(
            cell("2026-09-08", "БАЗЫ ДАННЫХ (1)", "5"),
            cell("2026-09-15", "Базы данных", "Н"),
            cell("2026-09-07", "Сети связи", "4"),
            cell("2026-09-14", "Сети связи", "нн"),
            cell("2026-09-21", "Сети связи", "Н, 5"),
            cell("2026-09-28", "Сети связи", "5, 5"),
            cell("2026-09-25", "Сети связи", "3"),
            cell("2026-05-20", "Сети связи", "2"),
            cell("2026-09-09", "Математика", "5"),
        ),
        attendance = listOf(
            mark("2026-09-08", "3 (13:00-14:35)", "Базы данных", automatic = true),
            mark("2026-09-21", "2 (10:45-12:20)", "Сети связи"),
            mark("2026-09-28", "2 (10:45-12:20)", "Сети связи"),
            mark("2026-09-22", "18:30-20:05", "Базы данных"),
        ),
    )

    private fun lesson(course: SubjectCourse, kind: CourseKind, index: Int): LessonRecord =
        record.lesson(course, kind, course.row(kind)!!.occurrences[index])

    @Test
    fun `an automatic mark lands on its own pair`() {
        assertTrue(record.hasAttendanceData)
        assertEquals(LessonPresence.MARKED_AUTOMATICALLY, lesson(databases, CourseKind.LAB, 0).presence)
    }

    @Test
    fun `the only pair of the day gets the day's grade and the day's absence`() {
        assertEquals(listOf("5"), lesson(databases, CourseKind.LAB, 0).grades)
        assertEquals(LessonPresence.ABSENT, lesson(databases, CourseKind.LAB, 1).presence)
    }

    @Test
    fun `a mark at an hour of no pair lands nowhere`() {
        assertEquals(LessonRecord.Empty, lesson(databases, CourseKind.LAB, 2))
    }

    @Test
    fun `a grade on a day of two pairs is not guessed and stays the day's mark on both`() {
        val lecture = lesson(networks, CourseKind.LECTURE, 0)
        val practice = lesson(networks, CourseKind.PRACTICE, 0)

        assertTrue(lecture.grades.isEmpty() && practice.grades.isEmpty())
        assertEquals(listOf("4"), lecture.sharedDayMarks)
        assertEquals(listOf("4"), practice.sharedDayMarks)
    }

    @Test
    fun `two absences in one cell for two pairs miss both`() {
        assertEquals(LessonPresence.ABSENT, lesson(networks, CourseKind.LECTURE, 1).presence)
        assertEquals(LessonPresence.ABSENT, lesson(networks, CourseKind.PRACTICE, 1).presence)
    }

    @Test
    fun `an absence goes to the unmarked pair and the grade to the one attended`() {
        val lecture = lesson(networks, CourseKind.LECTURE, 2)
        val practice = lesson(networks, CourseKind.PRACTICE, 2)

        assertEquals(LessonPresence.ABSENT, lecture.presence)
        assertEquals(LessonPresence.MARKED, practice.presence)
        assertEquals(listOf("5"), practice.grades)
        assertTrue(lecture.grades.isEmpty())
        assertTrue(lecture.sharedDayMarks.isEmpty() && practice.sharedDayMarks.isEmpty())
    }

    @Test
    fun `an attendance mark does not address a grade`() {
        val lecture = lesson(networks, CourseKind.LECTURE, 3)
        val practice = lesson(networks, CourseKind.PRACTICE, 3)

        assertTrue(practice.grades.isEmpty())
        assertEquals(listOf("5", "5"), practice.sharedDayMarks)
        assertEquals(listOf("5", "5"), lecture.sharedDayMarks)
    }

    @Test
    fun `a mark on a day without pairs is kept outside the timetable`() {
        assertEquals(
            listOf(UnplacedJournalDay(LocalDate.of(2026, 9, 25), listOf("3"))),
            record.unplacedDays(networks),
        )
    }

    @Test
    fun `the discipline's totals count every absence and only this term's grades`() {
        val summary = record.summary(networks, now = LocalDateTime.of(2026, 9, 30, 0, 0))

        assertEquals(3, summary.absences)
        assertEquals(listOf(3, 4, 5, 5, 5), summary.gradeValues.sorted())
        assertEquals(2, summary.markedCount)
        assertEquals(8, summary.passedCount)
        assertEquals(4.4, summary.average!!, 1e-9)
    }

    @Test
    fun `an ambiguous name goes to no discipline`() {
        assertFalse(record.hasData(discrete))
        assertFalse(record.hasData(higher))
    }

    @Test
    fun `without a single attendance mark nothing reads as attended`() {
        val journalOnly = SemesterRecord.build(
            term = term,
            courses = courses,
            journal = listOf(cell("2026-09-08", "Базы данных", "4")),
            attendance = emptyList(),
        )

        assertFalse(journalOnly.hasAttendanceData)
        assertEquals(LessonPresence.UNKNOWN, journalOnly.lesson(databases, CourseKind.LAB, databases.row(CourseKind.LAB)!!.occurrences[0]).presence)
        assertTrue(journalOnly.isShownFor(databases))
        assertFalse(journalOnly.isShownFor(networks))
    }

    @Test
    fun `«Н» and «нн» are absences and a digit is not`() {
        assertEquals(1, JournalMarks.absenceCount("Н"))
        assertEquals(2, JournalMarks.absenceCount("нн"))
        assertEquals(0, JournalMarks.absenceCount("5"))
        assertEquals(listOf("Н", "5"), JournalMarks.split(" Н , 5,"))
        assertNull(JournalMarks.gradeValue("зач"))
        assertNull(JournalMarks.gradeValue("1"))
    }

    @Test
    fun `the pair number is not taken for the hour and a dot is a time too`() {
        assertEquals(540, SemesterRecord.startMinute("1 (9:00-10:35)"))
        assertEquals(630, SemesterRecord.startMinute("10.30-12.05"))
        assertNull(SemesterRecord.startMinute("пара"))
    }

    @Test
    fun `a name is matched by key, by letters, then by a single containing name`() {
        val matcher = SemesterSubjectMatcher(courses)

        assertEquals("сети связи", matcher.courseKey("Сети связи (лек)"))
        assertEquals("сети связи", matcher.courseKey("Сети-связи"))
        assertEquals("базы данных", matcher.courseKey("Базы данных и СУБД"))
        assertNull(matcher.courseKey("Математика"))
        assertNull(matcher.courseKey("Сети"))
    }

    private fun course(title: String, vararg rows: Pair<CourseKind, List<String>>) = SubjectCourse(
        key = subjectKey(title),
        title = title,
        rows = rows.map { (kind, moments) -> CourseRow(kind, moments.map { parseOccurrence(it)!! }) },
    )

    private fun cell(date: String, subject: String, text: String) =
        SemesterJournalCell(LocalDate.parse(date), subject, text)

    private fun mark(date: String, time: String, subject: String, automatic: Boolean = false) =
        SemesterAttendanceMark(LocalDate.parse(date), time, subject, automatic)
}
