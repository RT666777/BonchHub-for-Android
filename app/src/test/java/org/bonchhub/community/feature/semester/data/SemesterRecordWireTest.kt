package org.bonchhub.community.feature.semester.data

import org.bonchhub.community.feature.semester.domain.CourseKind
import org.bonchhub.community.feature.semester.domain.CourseRow
import org.bonchhub.community.feature.semester.domain.LessonPresence
import org.bonchhub.community.feature.semester.domain.SemesterCoverage
import org.bonchhub.community.feature.semester.domain.SemesterJournalCell
import org.bonchhub.community.feature.semester.domain.SemesterProgress
import org.bonchhub.community.feature.semester.domain.SemesterTerm
import org.bonchhub.community.feature.semester.domain.SubjectCourse
import org.bonchhub.community.feature.semester.ui.semesterRecordOf
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class SemesterRecordWireTest {
    private val attendance = wirePayload(TermAttendanceMarksDto.serializer(), "term_attendance_marks.json").toDomain()

    private val progress = SemesterProgress(
        groupId = "55210",
        term = SemesterTerm("2026-autumn", "Осенний семестр 2026/2027", LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 31)),
        coverage = SemesterCoverage(22, 22),
        courses = listOf(
            SubjectCourse(
                key = "базы данных",
                title = "Базы данных",
                rows = listOf(CourseRow(CourseKind.LAB, listOf(LocalDateTime.of(2026, 9, 8, 13, 0)))),
            ),
        ),
    )

    private val inputs = SemesterRecordInputs(
        journal = listOf(SemesterJournalCell(LocalDate.of(2026, 9, 8), "Базы данных", "5")),
        attendance = attendance,
    )

    @Test
    fun `the term, the cabinet's group and the readable marks arrive`() {
        assertEquals("2026-autumn", attendance.termKey)
        assertEquals("55210", attendance.groupId)
        assertEquals(3, attendance.marks.size)
        assertEquals(listOf(true, false, false), attendance.marks.map { it.isAutomatic })
    }

    @Test
    fun `the record is laid over the student's own group and term`() {
        val record = semesterRecordOf(progress, inputs)!!
        val course = progress.courses.single()
        val lab = record.lesson(course, CourseKind.LAB, course.rows.single().occurrences.single())

        assertEquals(LessonPresence.MARKED_AUTOMATICALLY, lab.presence)
        assertEquals(listOf("5"), lab.grades)
    }

    @Test
    fun `another group's timetable gets none of the student's marks`() {
        assertNull(semesterRecordOf(progress.copy(groupId = "55211"), inputs))
    }

    @Test
    fun `a term the marks are not about gets none of them`() {
        assertNull(semesterRecordOf(progress.copy(term = progress.term!!.copy(key = "2027-spring")), inputs))
    }

    @Test
    fun `an unknown cabinet group shows nothing rather than guessing`() {
        assertNull(semesterRecordOf(progress, inputs.copy(attendance = attendance.copy(groupId = null))))
    }

    @Test
    fun `the journal alone is not enough — the marks decide whose term it is`() {
        assertNull(semesterRecordOf(progress, inputs.copy(attendance = null)))
        assertTrue(semesterRecordOf(progress, inputs.copy(journal = null))!!.hasAttendanceData)
    }
}
