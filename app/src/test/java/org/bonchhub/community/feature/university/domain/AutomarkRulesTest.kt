package org.bonchhub.community.feature.university.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomarkRulesTest {
    private val catalog = listOf(
        CabinetSubject(
            "Высшая математика",
            listOf("Практическое занятие", "Лекция"),
        ),
        CabinetSubject("Физика", listOf("Лекция", "Лабораторная работа")),
    )

    @Test
    fun `a rule with no type is the subject whole`() {
        val rules = listOf(AutomarkRule("Физика"))

        assertEquals(SubjectSelection.EveryLesson, rules.selectionFor("Физика"))
    }

    @Test
    fun `a subject named by no rule is not selected`() {
        val rules = listOf(AutomarkRule("Физика"))

        assertTrue(rules.selectionFor("Высшая математика").isEmpty)
    }

    @Test
    fun `the whole subject wins over types stored beside it`() {
        val rules = listOf(
            AutomarkRule("Физика", "Лекция"),
            AutomarkRule("Физика"),
        )

        assertEquals(SubjectSelection.EveryLesson, rules.selectionFor("Физика"))
    }

    @Test
    fun `choosing types replaces the whole subject rather than adding to it`() {
        val rules = listOf(AutomarkRule("Физика")).withSelection(
            subject = "Физика",
            selection = SubjectSelection(types = setOf("Лекция")),
        )

        assertEquals(listOf(AutomarkRule("Физика", "Лекция")), rules)
    }

    @Test
    fun `clearing a subject leaves the others alone`() {
        val rules = listOf(
            AutomarkRule("Высшая математика", "Лекция"),
            AutomarkRule("Физика"),
        ).withSelection("Физика", SubjectSelection.None)

        assertEquals(listOf(AutomarkRule("Высшая математика", "Лекция")), rules)
    }

    @Test
    fun `the list is sorted, so the same selection always sends the same body`() {
        val rules = emptyList<AutomarkRule>()
            .withSelection("Физика", SubjectSelection(types = setOf("Лекция", "Лабораторная работа")))
            .withSelection("Высшая математика", SubjectSelection.EveryLesson)

        assertEquals(
            listOf(
                AutomarkRule("Высшая математика"),
                AutomarkRule("Физика", "Лабораторная работа"),
                AutomarkRule("Физика", "Лекция"),
            ),
            rules,
        )
    }

    @Test
    fun `a subject is matched however it was spelled`() {
        val rules = listOf(AutomarkRule(" физика "))

        assertEquals(SubjectSelection.EveryLesson, rules.selectionFor("Физика"))
        assertEquals(emptyList<AutomarkRule>(), rules.withSelection("Физика", SubjectSelection.None))
    }

    @Test
    fun `the rows are the cabinet's subjects, with the kinds in a week's order`() {
        val subjects = buildAutomarkSubjects(catalog, rules = emptyList())

        assertEquals(listOf("Высшая математика", "Физика"), subjects.map { it.name })
        assertEquals(listOf("Лекция", "Практическое занятие"), subjects.first().types)
        assertTrue(subjects.all { it.selection.isEmpty })
    }

    @Test
    fun `a rule for a subject the cached weeks no longer hold is still a row`() {
        val subjects = buildAutomarkSubjects(
            catalog = catalog,
            rules = listOf(AutomarkRule("История", "Семинар")),
        )

        val history = subjects.single { it.name == "История" }
        assertEquals(listOf("Семинар"), history.types)
        assertEquals(setOf("Семинар"), history.selection.types)
    }

    @Test
    fun `a kind the timetable and a rule spell differently is one row, in the timetable's spelling`() {
        val subjects = buildAutomarkSubjects(
            catalog = listOf(CabinetSubject("Физика", listOf("Лекция"))),
            rules = listOf(AutomarkRule("физика", "ЛЕКЦИЯ")),
        )

        assertEquals(listOf("Лекция"), subjects.single().types)
        assertEquals(setOf("Лекция"), subjects.single().selection.types)
    }

    @Test
    fun `a row already on screen survives the rule that put it there being cleared`() {
        val listed = buildAutomarkSubjects(catalog, listOf(AutomarkRule("История")))

        val afterClearing = buildAutomarkSubjects(
            catalog = catalog,
            rules = emptyList(),
            keeping = listed.map { it.name },
        )

        assertTrue(afterClearing.any { it.name == "История" })
        assertTrue(afterClearing.single { it.name == "История" }.selection.isEmpty)
    }

    @Test
    fun `a kind the server has no word for is still offered, in the server's own words`() {
        val subjects = buildAutomarkSubjects(
            catalog = listOf(
                CabinetSubject("Физика", listOf("Консультация", "Лекция", "Аттестация")),
            ),
            rules = emptyList(),
        )

        assertEquals(listOf("Лекция", "Консультация", "Аттестация"), subjects.single().types)
    }
}
