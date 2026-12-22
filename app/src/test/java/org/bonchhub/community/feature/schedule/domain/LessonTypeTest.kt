package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Test

class LessonTypeTest {
    @Test
    fun `maps the wordings the university actually sends`() {
        assertEquals(LessonType.LECTURE, LessonType.fromRawServerType("Лекция"))
        assertEquals(LessonType.PRACTICE, LessonType.fromRawServerType("Практическое занятие"))
        assertEquals(LessonType.PRACTICE, LessonType.fromRawServerType("Практич. занятие"))
        assertEquals(LessonType.PRACTICE, LessonType.fromRawServerType("Практические занятия"))
        assertEquals(LessonType.LAB, LessonType.fromRawServerType("Лабораторная работа"))
        assertEquals(LessonType.CONSULTATION, LessonType.fromRawServerType("Консультация"))
    }

    @Test
    fun `a credit, a graded credit and an exam are three kinds`() {
        assertEquals(LessonType.CREDIT, LessonType.fromRawServerType("Зачет"))
        assertEquals(LessonType.CREDIT, LessonType.fromRawServerType("Зачёт"))
        assertEquals(LessonType.GRADED_CREDIT, LessonType.fromRawServerType("Зачет с оценкой"))
        assertEquals(LessonType.GRADED_CREDIT, LessonType.fromRawServerType("Дифференцированный зачёт"))
        assertEquals(LessonType.GRADED_CREDIT, LessonType.fromRawServerType("Диф. зачет"))
        assertEquals(LessonType.EXAM, LessonType.fromRawServerType("Экзамен"))
    }

    @Test
    fun `a consultation before an exam is a consultation`() {
        assertEquals(LessonType.CONSULTATION, LessonType.fromRawServerType("Консультация перед экзаменом"))
    }

    @Test
    fun `all three assessments mark a session day`() {
        assertEquals(
            setOf(LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT),
            LessonType.entries.filter { it.isAssessment }.toSet(),
        )
    }

    @Test
    fun `is case insensitive`() {
        assertEquals(LessonType.LECTURE, LessonType.fromRawServerType("ЛЕКЦИЯ"))
    }

    @Test
    fun `falls back rather than throwing on an unknown wording`() {
        assertEquals(LessonType.OTHER, LessonType.fromRawServerType("Военная подготовка"))
        assertEquals(LessonType.OTHER, LessonType.fromRawServerType(""))
    }
}
