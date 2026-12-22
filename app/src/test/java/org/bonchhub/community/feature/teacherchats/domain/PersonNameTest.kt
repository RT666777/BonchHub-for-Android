package org.bonchhub.community.feature.teacherchats.domain

import org.bonchhub.community.core.time.UniversityZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PersonNameTest {
    private val ivanov = GroupFileSenderFilter.of("Иванов Илья Игоревич")!!

    @Test
    fun `the chip reads the way the teachers' correspondence shortens a name`() {
        assertEquals("Иванов И.И.", ivanov.title)
    }

    @Test
    fun `every way the cabinet signs one teacher is that teacher`() {
        assertTrue(ivanov.matches("Иванов И.И."))
        assertTrue(ivanov.matches("Иванов И. И."))
        assertTrue(ivanov.matches("Иванов Илья Игоревич"))
        assertTrue(ivanov.matches("ИВАНОВ И.И."))
        assertTrue(ivanov.matches("И.И. Иванов"))
        assertTrue(ivanov.matches("Иванов И."))
    }

    @Test
    fun `a namesake, a surname alone or a given name alone is nobody`() {
        assertFalse(ivanov.matches("Иванов А.Б."))
        assertFalse(ivanov.matches("Иванов И.А."))
        assertFalse(ivanov.matches("Иванов"))
        assertFalse(ivanov.matches("Илья Игоревич"))
        assertFalse(ivanov.matches("Иванова И.И."))
        assertFalse(ivanov.matches(""))
    }

    @Test
    fun `ё and е are one letter, and a hyphenated surname is one word`() {
        assertTrue(GroupFileSenderFilter.of("Семёнов П.А.")!!.matches("Семенов Пётр Андреевич"))
        assertTrue(
            GroupFileSenderFilter.of("Римский-Корсаков Н.А.")!!.matches("Римский-Корсаков Николай Андреевич"),
        )
    }

    @Test
    fun `no filter is made from a name without initials or from something that is not a name`() {
        assertNull(GroupFileSenderFilter.of("Иванов"))
        assertNull(GroupFileSenderFilter.of("Кафедра №2"))
        assertNull(PersonName.parse("И.И."))
    }

    private fun file(id: String, sender: String, name: String = "$id.pdf", daysAgo: Long = 0) = GroupFileItem(
        id = id,
        entryId = id,
        fileName = name,
        url = "https://lk.sut.ru/$id",
        kind = groupFileKindOf(name),
        sender = sender,
        subject = "",
        sentAt = LocalDate.of(2026, 9, 25).minusDays(daysAgo).atTime(10, 0).atZone(UniversityZone).toInstant(),
        rawDate = "",
    )

    private val teacherFiles = listOf(
        file("a", "Иванов И.И."),
        file("b", "Иванов И.И."),
        file("c", "Иванов Илья Игоревич", name = "c.docx", daysAgo = 1),
        file("d", "Иванов А.Б.", daysAgo = 2),
        file("e", "Соколова А.В.", daysAgo = 3),
    )

    @Test
    fun `the filter keeps both of a teacher's signatures and drops the namesake`() {
        val found = filterGroupFiles(teacherFiles, query = "", kind = null, sender = ivanov).map { it.id }
        assertEquals(listOf("a", "b", "c"), found)
    }

    @Test
    fun `text and kind are searched among the teacher's files only`() {
        assertEquals(listOf("c"), filterGroupFiles(teacherFiles, "docx", null, ivanov).map { it.id })
        assertEquals(2, filterGroupFiles(teacherFiles, "", GroupFileKind.PDF, ivanov).size)
    }

    @Test
    fun `one person's signatures fold into one suggestion under the fullest of them`() {
        val suggestions = groupFileSenderSuggestions("ива", teacherFiles)
        assertEquals(2, suggestions.size)
        assertEquals("Иванов Илья Игоревич", suggestions.first().title)
        assertEquals(3, suggestions.first().fileCount)
        assertEquals(listOf("Иванов Илья Игоревич"), groupFileSenderSuggestions("илья", teacherFiles).map { it.title })
    }

    @Test
    fun `one letter, or a word that is no name, suggests nobody`() {
        assertTrue(groupFileSenderSuggestions("и", teacherFiles).isEmpty())
        assertTrue(groupFileSenderSuggestions("pdf", teacherFiles).isEmpty())
    }

    private val patronymics = listOf(
        file("p1", "Долгая Нина Александровна"),
        file("p2", "Алексеев Александр Борисович", daysAgo = 5),
        file("p3", "Алексеев А.Б.", daysAgo = 1),
    )

    @Test
    fun `the patronymic is not searched, the surname and the given name are`() {
        val byAl = groupFileSenderSuggestions("Ал", patronymics)
        assertEquals(listOf("Алексеев Александр Борисович"), byAl.map { it.title })
        assertEquals(2, byAl.single().fileCount)
        assertEquals(listOf("Долгая Нина Александровна"), groupFileSenderSuggestions("Нина", patronymics).map { it.title })
        assertEquals(1, groupFileSenderSuggestions("алексеев  ал", patronymics).size)
        assertTrue(groupFileSenderSuggestions("Александровна", patronymics).isEmpty())
    }

    private val directory = listOf(
        TeacherReference(1, "Алексеев Александр Борисович", "https://e/a.jpg"),
        TeacherReference(2, "Долгая Нина Александровна", "https://e/d1.jpg"),
        TeacherReference(3, "Долгая Надежда Андреевна", "https://e/d2.jpg"),
    )

    @Test
    fun `a face comes from the directory only when it names exactly one such person`() {
        assertEquals("https://e/a.jpg", groupFileSenderSuggestions("Ал", patronymics, directory).first().avatarUrl)
        assertNull(groupFileSenderSuggestions("Дол", listOf(file("q", "Долгая Н.А.")), directory).first().avatarUrl)
    }
}
