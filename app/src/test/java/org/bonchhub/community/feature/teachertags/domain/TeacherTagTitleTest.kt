package org.bonchhub.community.feature.teachertags.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeacherTagTitleTest {
    private fun validated(raw: String): TeacherTagTitle.Check = TeacherTagTitle.validate(raw)
    private fun valid(title: String) = TeacherTagTitle.Check.Valid(title)
    private fun invalid(problem: TeacherTagTitle.Problem) = TeacherTagTitle.Check.Invalid(problem)

    @Test
    fun `whitespace is collapsed and the first letter is capitalised`() {
        assertEquals(valid("Разрешает ноут"), validated("  разрешает   ноут  "))
    }

    @Test
    fun `the length bounds are two and twenty-four`() {
        assertEquals(invalid(TeacherTagTitle.Problem.TOO_SHORT), validated("а"))
        assertEquals(valid("А" + "а".repeat(23)), validated("а".repeat(24)))
        assertEquals(invalid(TeacherTagTitle.Problem.TOO_LONG), validated("а".repeat(25)))
    }

    @Test
    fun `a letter with a combining mark is one letter, as the server counts it`() {
        val decomposed = "й".repeat(24)
        assertEquals(valid("Й" + "й".repeat(23)), validated(decomposed))
    }

    @Test
    fun `emoji and symbols are refused, digits and the allowed punctuation are not`() {
        assertEquals(invalid(TeacherTagTitle.Problem.UNSUPPORTED_CHARACTERS), validated("Отмечает 🙂"))
        assertEquals(invalid(TeacherTagTitle.Problem.NO_LETTERS), validated("123"))
        assertEquals(valid("Даёт 2 попытки"), validated("Даёт 2 попытки"))
        assertEquals(valid("«Автомат» (иногда)"), validated("«Автомат» (иногда)"))
    }

    @Test
    fun `a no-break space separates words as the server's split does`() {
        assertEquals(valid("Отмечает лично"), validated("отмечает лично"))
    }

    @Test
    fun `case, punctuation, spacing and ё do not tell two tags apart`() {
        assertEquals(TeacherTagTitle.key("Отмечает лично!"), TeacherTagTitle.key("отмечает  лично"))
        assertEquals(TeacherTagTitle.key("Даёт конспект"), TeacherTagTitle.key("дает конспект"))
        assertNotEquals(TeacherTagTitle.key("Отмечает лично"), TeacherTagTitle.key("Отмечает"))
    }

    private val tags = listOf(
        tag("attendance.in_person", "Отмечает лично"),
        tag("assignments.checks_homework", "Проверяет ДЗ"),
        tag("classroom.laptops", "Можно с ноутбуком"),
        tag("classroom.ends_early", "Отпускает раньше"),
    )

    private fun titles(query: String) = TeacherTagMatcher.search(query, tags).matches.map { it.title }

    @Test
    fun `the starts of words find a tag`() {
        assertEquals("Отмечает лично", titles("отм лич").first())
        assertEquals(listOf("Можно с ноутбуком"), titles("ноутб"))
    }

    @Test
    fun `the middle of a word is searched only from four letters on`() {
        assertTrue(titles("бук").isEmpty())
        assertEquals(listOf("Можно с ноутбуком"), titles("утбук"))
    }

    @Test
    fun `a tag worded the same is an exact match, a part of it is not`() {
        assertEquals("assignments.checks_homework", TeacherTagMatcher.search("проверяет дз!", tags).exactMatch?.id)
        assertNull(TeacherTagMatcher.search("проверяет", tags).exactMatch)
    }

    @Test
    fun `a query of nothing but spaces finds nothing`() {
        assertTrue(titles("   ").isEmpty())
    }

    @Test
    fun `a tag whose first word the query starts ranks above one it only touches later`() {
        val ranked = TeacherTagMatcher.search(
            "от",
            listOf(tag("a", "Сразу отпускает"), tag("b", "Отпускает раньше")),
        ).matches.map { it.id }
        assertEquals(listOf("b", "a"), ranked)
    }

    private fun tag(id: String, title: String) =
        TeacherTag(id = id, title = title, category = TeacherTagCategory.CUSTOM, isPendingReview = false)
}
