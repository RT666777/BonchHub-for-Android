package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.studyplan.domain.StudyPlan
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSemester
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSubject
import org.bonchhub.community.feature.studyplan.domain.gradedCreditSubjects
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class GradedCreditsTest {
    @Test
    fun `the timetable and the plan spell a discipline one way once keyed`() {
        assertEquals(
            assessmentSubjectKey("Физическая культура и спорт"),
            assessmentSubjectKey("Физическая  культура и спорт (зач)"),
        )
        assertEquals(assessmentSubjectKey("Ёмкость сетей."), assessmentSubjectKey("емкость сетей"))
        assertEquals(assessmentSubjectKey("Теория игр"), assessmentSubjectKey("Теория-игр"))
    }

    @Test
    fun `a discipline graded in every term that credits it is graded`() {
        val plan = plan(
            listOf(subject("История России", ControlForm.GRADED_CREDIT)),
            listOf(subject("История России", ControlForm.EXAM), subject("Физика", ControlForm.EXAM)),
        )
        assertEquals(setOf("история россии"), plan.gradedCreditSubjects())
    }

    @Test
    fun `a discipline credited both ways stays a plain credit`() {
        val plan = plan(
            listOf(subject("Физкультура", ControlForm.CREDIT)),
            listOf(subject("Физкультура", ControlForm.GRADED_CREDIT)),
            listOf(subject("Право", ControlForm.CREDIT, ControlForm.GRADED_CREDIT)),
        )
        assertEquals(emptySet<String>(), plan.gradedCreditSubjects())
    }

    @Test
    fun `only a plain credit of a graded discipline turns graded`() {
        val graded = setOf(assessmentSubjectKey("История России"))
        val lessons = listOf(
            lesson("История России (зач)", LessonType.CREDIT),
            lesson("История России", LessonType.EXAM),
            lesson("История России", LessonType.CONSULTATION),
            lesson("Философия", LessonType.CREDIT),
        )
        assertEquals(
            listOf(LessonType.GRADED_CREDIT, LessonType.EXAM, LessonType.CONSULTATION, LessonType.CREDIT),
            lessons.withGradedCredits(graded).map { it.type },
        )
    }

    private fun plan(vararg semesters: List<StudyPlanSubject>) = StudyPlan(
        semesters = semesters.mapIndexed { index, subjects -> StudyPlanSemester(1, index + 1, subjects) },
        isGroupWide = true,
        updatedAt = null,
        groupId = "55210",
    )

    private fun subject(name: String, vararg controls: ControlForm) =
        StudyPlanSubject(code = name, name = name, hoursTotal = null, hoursAudit = null, controls = controls.toList())

    private fun lesson(subject: String, type: LessonType) = Lesson(
        id = subject + type,
        date = LocalDate.of(2026, 12, 28),
        pairNumber = "1",
        startTime = null,
        endTime = null,
        subject = subject,
        type = type,
        teachers = emptyList(),
        rooms = emptyList(),
    )
}
