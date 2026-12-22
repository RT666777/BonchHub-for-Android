package org.bonchhub.community.feature.teachers.domain

import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TeacherLessonMergeTest {
    private val monday: LocalDate = LocalDate.of(2026, 9, 7)

    @Test
    fun `a lecture published once per group is one pair`() {
        val folded = listOf(
            row(subject = "Высшая математика", group = 1 to "ИКПИ-11", room = "501/1"),
            row(subject = "Высшая математика", group = 2 to "ИКПИ-12", room = "501/1"),
            row(subject = "Высшая математика", group = 3 to "ИКПИ-13", room = "501/1"),
        ).mergeGroupDuplicates()

        assertEquals(1, folded.size)
        assertEquals(3, folded.single().groups.size)
        assertEquals(listOf("501/1"), folded.single().rooms)
        assertFalse(folded.single().hasSplitRooms)
    }

    @Test
    fun `subgroups in different rooms are one pair, not two`() {
        val folded = listOf(
            row(subject = "Программирование", group = 1 to "ИКПИ-11", room = "308/2"),
            row(subject = "Программирование", group = 2 to "ИКПИ-12", room = "310/2"),
        ).mergeGroupDuplicates()

        assertEquals(1, folded.size)
        assertTrue(folded.single().hasSplitRooms)
        assertEquals(listOf("308/2", "310/2"), folded.single().rooms)
    }

    @Test
    fun `one subject in two slots of a day stays two pairs`() {
        val folded = listOf(
            row(subject = "Физика", start = "09:00", group = 1 to "ИКПИ-11"),
            row(subject = "Физика", start = "10:45", group = 1 to "ИКПИ-11"),
        ).mergeGroupDuplicates()

        assertEquals(2, folded.size)
    }

    @Test
    fun `a lecture and a practical at one hour are two pairs`() {
        val folded = listOf(
            row(subject = "Физика", type = LessonType.LECTURE, group = 1 to "ИКПИ-11"),
            row(subject = "Физика", type = LessonType.PRACTICE, group = 2 to "ИКПИ-12"),
        ).mergeGroupDuplicates()

        assertEquals(2, folded.size)
    }

    @Test
    fun `two spellings of one subject are one pair`() {
        val folded = listOf(
            row(subject = "Основы  чЁрчения", group = 1 to "ИКПИ-11"),
            row(subject = "основы черчения", group = 2 to "ИКПИ-12"),
        ).mergeGroupDuplicates()

        assertEquals(1, folded.size)
        assertEquals("Основы  чЁрчения", folded.single().subject)
    }

    @Test
    fun `the same group twice on one pair is a duplicate`() {
        val folded = listOf(
            row(group = 1 to "ИКПИ-11", room = "501/1"),
            row(group = 1 to "ИКПИ-11", room = "501/1"),
        ).mergeGroupDuplicates()

        assertEquals(1, folded.single().groups.size)
    }

    @Test
    fun `a group with no id is deduplicated by its name`() {
        val folded = listOf(
            row(group = null to "ИКПИ-11"),
            row(group = null to "ИКПИ-11"),
            row(group = null to "ИКПИ-12"),
        ).mergeGroupDuplicates()

        assertEquals(2, folded.single().groups.size)
    }

    @Test
    fun `the same slot on two days is two pairs`() {
        val folded = listOf(
            row(date = monday, group = 1 to "ИКПИ-11"),
            row(date = monday.plusDays(1), group = 1 to "ИКПИ-11"),
        ).mergeGroupDuplicates()

        assertEquals(2, folded.size)
    }

    @Test
    fun `entries published without an hour are identified by their pair number`() {
        val folded = listOf(
            row(subject = "Консультация", start = null, number = "1", group = 1 to "ИКПИ-11"),
            row(subject = "Консультация", start = null, number = "2", group = 1 to "ИКПИ-11"),
        ).mergeGroupDuplicates()

        assertEquals(2, folded.size)
    }

    @Test
    fun `a pair with no hour sorts to the end of its day`() {
        val folded = listOf(
            row(subject = "Консультация", start = null, number = "9", group = 1 to "ИКПИ-11"),
            row(subject = "Физика", start = "09:00", group = 1 to "ИКПИ-11"),
        ).mergeGroupDuplicates()

        assertEquals(listOf("Физика", "Консультация"), folded.map { it.subject })
    }

    @Test
    fun `pairs without hours are ordered by number as a number`() {
        val folded = listOf(
            row(subject = "Десятая", start = null, number = "10", group = 1 to "ИКПИ-11"),
            row(subject = "Вторая", start = null, number = "2", group = 1 to "ИКПИ-11"),
        ).mergeGroupDuplicates()

        assertEquals(listOf("Вторая", "Десятая"), folded.map { it.subject })
    }

    @Test
    fun `groups are ordered with their numbers read as numbers`() {
        val folded = listOf(
            row(group = 1 to "ИКПИ-11"),
            row(group = 2 to "ИКПИ-2"),
            row(group = 3 to "ИКПИ-02"),
            row(group = 4 to "ИКТ-1"),
        ).mergeGroupDuplicates()

        assertEquals(
            listOf("ИКПИ-2", "ИКПИ-02", "ИКПИ-11", "ИКТ-1"),
            folded.single().groups.map { it.name },
        )
    }

    @Test
    fun `a group the feed did not name comes last`() {
        val folded = listOf(
            row(group = 1 to ""),
            row(group = 2 to "ИКПИ-12"),
        ).mergeGroupDuplicates()

        assertEquals(listOf("ИКПИ-12", ""), folded.single().groups.map { it.name })
    }

    @Test
    fun `an empty room is not one of the pair's rooms`() {
        val folded = listOf(
            row(group = 1 to "ИКПИ-11", room = "501/1"),
            row(group = 2 to "ИКПИ-12", room = ""),
        ).mergeGroupDuplicates()

        assertEquals(listOf("501/1"), folded.single().rooms)
        assertFalse(folded.single().hasSplitRooms)
    }

    @Test
    fun `the pair keeps its identity when a group joins it`() {
        val alone = listOf(row(group = 1 to "ИКПИ-11")).mergeGroupDuplicates().single()
        val crowded = listOf(
            row(group = 1 to "ИКПИ-11"),
            row(group = 2 to "ИКПИ-12"),
        ).mergeGroupDuplicates().single()

        assertEquals(alone.id, crowded.id)
    }

    private fun row(
        date: LocalDate = monday,
        subject: String = "Высшая математика",
        type: LessonType = LessonType.LECTURE,
        start: String? = "10:45",
        number: String = "2",
        group: Pair<Int?, String> = 1 to "ИКПИ-11",
        room: String = "501/1",
    ) = TeacherLesson(
        date = date,
        pairNumber = number,
        startTime = start?.let(LocalTime::parse),
        endTime = null,
        subject = subject,
        type = type,
        groups = listOf(TeacherLessonGroup(id = group.first, name = group.second, room = room)),
    )
}
