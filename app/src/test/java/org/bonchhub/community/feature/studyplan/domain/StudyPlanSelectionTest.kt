package org.bonchhub.community.feature.studyplan.domain

import org.bonchhub.community.core.academic.ControlForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPlanSelectionTest {
    private val math = subject("Б1.О.01", "Высшая математика", ControlForm.EXAM, hours = 216)
    private val physics = subject("Б1.О.02", "Физика", ControlForm.GRADED_CREDIT, hours = 144)
    private val networks = subject("Б1.О.03", "Сети связи", ControlForm.CREDIT, ControlForm.COURSE_WORK, hours = 108)
    private val design = subject("Б1.В.01", "Проектирование", ControlForm.EXAM, ControlForm.COURSE_PROJECT, ControlForm.COURSE_WORK)

    private val first = StudyPlanSemester(course = 1, semester = 1, subjects = listOf(math, physics))
    private val second = StudyPlanSemester(course = 1, semester = 2, subjects = listOf(math.copy(code = "Б1.О.04"), networks))
    private val third = StudyPlanSemester(course = 2, semester = 3, subjects = listOf(design))
    private val fourth = StudyPlanSemester(course = 2, semester = 4, subjects = listOf(networks))

    @Test
    fun `a graded credit is a credit, and a project and a work are both coursework`() {
        assertTrue(StudyPlanControlFilter.CREDIT.matches(physics))
        assertTrue(StudyPlanControlFilter.COURSEWORK.matches(networks))
        assertTrue(StudyPlanControlFilter.COURSEWORK.matches(design))
        assertFalse(StudyPlanControlFilter.EXAM.matches(networks))
        assertTrue(StudyPlanControlFilter.ANY.matches(physics))
    }

    @Test
    fun `disciplines count by name across semesters, assessments by row`() {
        val summary = StudyPlanSummary.of(listOf(first, second))

        assertEquals(3, summary.disciplineCount)
        assertEquals(2, summary.examCount)
        assertEquals(2, summary.creditCount)
        assertEquals(1, summary.courseworkCount)
        assertEquals(216 + 144 + 216 + 108, summary.hoursTotal)
    }

    @Test
    fun `a project and a work in one semester are two things to hand in`() {
        assertEquals(2, StudyPlanSummary.of(listOf(third)).courseworkCount)
    }

    @Test
    fun `semesters are placed against the current one as a pair`() {
        val position = StudyPlanPosition(course = 2, semester = 3)

        assertEquals(StudyPlanSemesterStage.PAST, position.stage(second))
        assertEquals(StudyPlanSemesterStage.CURRENT, position.stage(third))
        assertEquals(StudyPlanSemesterStage.UPCOMING, position.stage(fourth))
    }

    @Test
    fun `progress counts the finished semesters and the part of the current one gone`() {
        val progress = StudyPlanProgress.of(listOf(first, second, third, fourth), StudyPlanPosition(2, 3), 0.5)

        assertEquals(4, progress.total)
        assertEquals(2, progress.passed)
        assertTrue(progress.includesCurrent)
        assertEquals(62, progress.percent)
        assertFalse(progress.isFinished)
    }

    @Test
    fun `without a calendar the current semester counts as just begun`() {
        val progress = StudyPlanProgress.of(listOf(third, fourth), StudyPlanPosition(2, 3), null)

        assertEquals(0, progress.percent)
        assertFalse(progress.isAhead)
    }

    @Test
    fun `a course entirely behind or entirely ahead says so`() {
        val position = StudyPlanPosition(2, 3)

        assertTrue(StudyPlanProgress.of(listOf(first, second), position, 0.3).isFinished)
        assertEquals(100, StudyPlanProgress.of(listOf(first, second), position, 0.3).percent)
        assertTrue(StudyPlanProgress.of(listOf(fourth), position, 0.3).isAhead)
    }

    @Test
    fun `the page opens on the student's own course only when there is a choice to make`() {
        assertEquals(StudyPlanCourseFilter.Course(2), initialCourseFilter(listOf(1, 2, 3), StudyPlanPosition(2, 3)))
        assertEquals(StudyPlanCourseFilter.All, initialCourseFilter(listOf(2), StudyPlanPosition(2, 3)))
        assertEquals(StudyPlanCourseFilter.All, initialCourseFilter(listOf(1, 2), StudyPlanPosition(5, 9)))
        assertEquals(StudyPlanCourseFilter.All, initialCourseFilter(listOf(1, 2), null))
    }

    @Test
    fun `a chosen course the plan no longer has falls back to the whole plan`() {
        assertEquals(StudyPlanCourseFilter.All, StudyPlanCourseFilter.Course(4).reconciledWith(listOf(1, 2)))
        assertEquals(StudyPlanCourseFilter.Course(2), StudyPlanCourseFilter.Course(2).reconciledWith(listOf(1, 2)))
    }

    @Test
    fun `a search reads the name and the code, case and «ё» aside`() {
        val hedgehog = subject("Б1.В.07", "Ёжики в тумане")

        assertTrue(math.matches("математ"))
        assertTrue(math.matches("б1.о.01"))
        assertTrue(hedgehog.matches("ежики"))
        assertTrue(hedgehog.matches("  "))
        assertFalse(math.matches("физ"))
    }

    private fun subject(code: String, name: String, vararg controls: ControlForm, hours: Int? = null) =
        StudyPlanSubject(code = code, name = name, hoursTotal = hours, hoursAudit = null, controls = controls.toList())
}
