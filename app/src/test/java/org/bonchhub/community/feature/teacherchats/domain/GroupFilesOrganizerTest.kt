package org.bonchhub.community.feature.teacherchats.domain

import org.bonchhub.community.core.time.UniversityZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

class GroupFilesOrganizerTest {
    private val today = LocalDate.of(2026, 9, 25)

    private fun file(
        name: String,
        sentAt: LocalDateTime? = null,
        sender: String = "",
        subject: String = "",
        note: String = "",
    ) = GroupFileItem(
        id = name,
        entryId = name,
        fileName = name,
        url = "https://lk.sut.ru/$name",
        kind = groupFileKindOf(name),
        sender = sender,
        subject = subject,
        message = lkMessageTextOf(null, note),
        sentAt = sentAt?.atZone(UniversityZone)?.toInstant(),
        rawDate = "",
    )

    private fun daysAgo(days: Long, hour: Int = 12) = today.minusDays(days).atTime(hour, 0)

    private val checklist = file("checklist.pdf", daysAgo(0, 12), sender = "Соколова А.В.", subject = "Лабораторная", note = "Сдать до пятницы")
    private val data = file("данные.xlsx", daysAgo(0, 9), sender = "Соколова А.В.", subject = "Лабораторная", note = "Сдать до пятницы")
    private val notes = file("notes.txt", daysAgo(1), sender = "Петров П.П.", subject = "Лекция")
    private val old = file("old.zip", LocalDateTime.of(2026, 2, 10, 10, 0), sender = "Иванов И.И.")
    private val broken = file("broken.doc")

    private val all = listOf(broken, old, notes, data, checklist)

    private fun titles(sections: List<GroupFileSection>) = sections.map { it.heading }

    @Test
    fun `by date, recent files by day and older ones by month, the undated last`() {
        val sections = organizeGroupFiles(all, today = today)
        assertEquals(
            listOf(
                GroupFileHeading.Today,
                GroupFileHeading.Yesterday,
                GroupFileHeading.Month(YearMonth.of(2026, 2), withYear = false),
                GroupFileHeading.Undated,
            ),
            titles(sections),
        )
        assertEquals(listOf("checklist.pdf", "данные.xlsx"), sections[0].files.map { it.fileName })
        assertEquals(listOf("broken.doc"), sections.last().files.map { it.fileName })
    }

    @Test
    fun `oldest first reverses the sections but keeps the undated last`() {
        val sections = organizeGroupFiles(all, sort = GroupFilesSort.OLDEST, today = today)
        assertEquals(
            listOf(
                GroupFileHeading.Month(YearMonth.of(2026, 2), withYear = false),
                GroupFileHeading.Yesterday,
                GroupFileHeading.Today,
                GroupFileHeading.Undated,
            ),
            titles(sections),
        )
        assertEquals(listOf("данные.xlsx", "checklist.pdf"), sections[2].files.map { it.fileName })
    }

    @Test
    fun `a weekday names only the six days before yesterday's neighbours, never today's weekday`() {
        assertEquals(GroupFileHeading.Weekday(DayOfWeek.MONDAY), groupFileDateHeading(today.minusDays(4), today))
        assertEquals(GroupFileHeading.Weekday(DayOfWeek.SATURDAY), groupFileDateHeading(today.minusDays(6), today))
        assertEquals(
            GroupFileHeading.Month(YearMonth.of(2026, 9), withYear = false),
            groupFileDateHeading(today.minusDays(7), today),
        )
    }

    @Test
    fun `older months are one section each, with the year only when it is not this one`() {
        val files = listOf(
            file("a.pdf", LocalDateTime.of(2026, 2, 3, 10, 0)),
            file("b.pdf", LocalDateTime.of(2026, 2, 20, 10, 0)),
            file("c.pdf", LocalDateTime.of(2026, 1, 15, 10, 0)),
            file("d.pdf", LocalDateTime.of(2025, 12, 1, 10, 0)),
        )
        assertEquals(
            listOf(
                GroupFileHeading.Month(YearMonth.of(2026, 2), withYear = false),
                GroupFileHeading.Month(YearMonth.of(2026, 1), withYear = false),
                GroupFileHeading.Month(YearMonth.of(2025, 12), withYear = true),
            ),
            titles(organizeGroupFiles(files, today = today)),
        )
    }

    @Test
    fun `a date ahead of the phone is today, not a future section`() {
        assertEquals(GroupFileHeading.Today, groupFileDateHeading(today.plusDays(2), today))
    }

    @Test
    fun `a lone undated section carries no heading`() {
        val sections = organizeGroupFiles(listOf(broken, file("x.pdf")), today = today)
        assertEquals(1, sections.size)
        assertNull(sections.single().heading)
    }

    @Test
    fun `search reaches the name, the subject, the sender and the note`() {
        fun found(query: String) = organizeGroupFiles(all, query = query, today = today)
            .flatMap { it.files }.map { it.fileName }

        assertEquals(listOf("notes.txt"), found("петров"))
        assertEquals(listOf("checklist.pdf", "данные.xlsx"), found("до пятницы"))
        assertEquals(listOf("old.zip"), found("OLD"))
    }

    @Test
    fun `every word of the query must match, in any field`() {
        val found = organizeGroupFiles(all, query = "лабораторная  соколова xlsx", today = today)
            .flatMap { it.files }.map { it.fileName }
        assertEquals(listOf("данные.xlsx"), found)
    }

    @Test
    fun `yo and ye are one letter to the search`() {
        val file = file("Отчёт.docx", daysAgo(2))
        assertEquals(1, organizeGroupFiles(listOf(file), query = "отчет", today = today).size)
        assertEquals(1, organizeGroupFiles(listOf(file("Отчет.docx")), query = "отчёт", today = today).size)
    }

    @Test
    fun `nothing found is no sections rather than an empty one`() {
        assertTrue(organizeGroupFiles(all, query = "нет такого", today = today).isEmpty())
    }

    @Test
    fun `the kind filter keeps only that kind`() {
        val found = organizeGroupFiles(all, kind = GroupFileKind.ARCHIVE, today = today).flatMap { it.files }
        assertEquals(listOf("old.zip"), found.map { it.fileName })
    }

    @Test
    fun `grouped by sender, alphabetically, with nobody last`() {
        val sections = organizeGroupFiles(all, grouping = GroupFilesGrouping.SENDER, today = today)
        assertEquals(
            listOf(
                GroupFileHeading.Sender("Иванов И.И."),
                GroupFileHeading.Sender("Петров П.П."),
                GroupFileHeading.Sender("Соколова А.В."),
                GroupFileHeading.NoSender,
            ),
            titles(sections),
        )
    }

    @Test
    fun `grouped by subject, with no subject last`() {
        val sections = organizeGroupFiles(all, grouping = GroupFilesGrouping.SUBJECT, today = today)
        assertEquals(
            listOf(GroupFileHeading.Subject("Лабораторная"), GroupFileHeading.Subject("Лекция"), GroupFileHeading.NoSubject),
            titles(sections),
        )
    }

    @Test
    fun `no grouping is one untitled section`() {
        val sections = organizeGroupFiles(all, grouping = GroupFilesGrouping.NONE, today = today)
        assertEquals(1, sections.size)
        assertNull(sections.single().heading)
        assertEquals(5, sections.single().files.size)
    }

    @Test
    fun `by name, in Russian order - Cyrillic before Latin, whatever the phone's locale`() {
        val sections = organizeGroupFiles(all, sort = GroupFilesSort.NAME, grouping = GroupFilesGrouping.NONE, today = today)
        assertEquals(
            listOf("данные.xlsx", "broken.doc", "checklist.pdf", "notes.txt", "old.zip"),
            sections.single().files.map { it.fileName },
        )
    }

    @Test
    fun `numbers in names compare as numbers`() {
        val files = listOf(file("Лекция 10.pdf"), file("Лекция 2.pdf"), file("лекция 1.pdf"))
        val sections = organizeGroupFiles(files, sort = GroupFilesSort.NAME, grouping = GroupFilesGrouping.NONE, today = today)
        assertEquals(listOf("лекция 1.pdf", "Лекция 2.pdf", "Лекция 10.pdf"), sections.single().files.map { it.fileName })
    }

    @Test
    fun `by sender, a file with no sender goes last`() {
        val sections = organizeGroupFiles(all, sort = GroupFilesSort.SENDER, grouping = GroupFilesGrouping.NONE, today = today)
        assertEquals(
            listOf("old.zip", "notes.txt", "checklist.pdf", "данные.xlsx", "broken.doc"),
            sections.single().files.map { it.fileName },
        )
    }

    @Test
    fun `a row's stamp is the time today, a word yesterday, a date this year, and a full date before`() {
        fun stamp(at: LocalDateTime) = groupFileStamp(at.atZone(UniversityZone).toInstant(), today)

        assertEquals(GroupFileStamp.Time(LocalTime.of(12, 10)), stamp(today.atTime(12, 10)))
        assertEquals(GroupFileStamp.Yesterday, stamp(daysAgo(1)))
        assertEquals(GroupFileStamp.DayMonth(LocalDate.of(2026, 6, 7)), stamp(LocalDateTime.of(2026, 6, 7, 9, 0)))
        assertEquals(GroupFileStamp.FullDate(LocalDate.of(2025, 6, 7)), stamp(LocalDateTime.of(2025, 6, 7, 9, 0)))
    }

    @Test
    fun `a kind comes from the name, or from the link when the name has none`() {
        assertEquals(GroupFileKind.SPREADSHEET, groupFileKindOf("Результаты.XLSX"))
        assertEquals(GroupFileKind.PRESENTATION, groupFileKindOf("Лекция 3", "https://lk.sut.ru/a/lekciya.pptx?x=1"))
        assertEquals(GroupFileKind.OTHER, groupFileKindOf("Лекция 3", "https://lk.sut.ru/a/"))
        assertEquals(GroupFileKind.OTHER, groupFileKindOf(".bashrc"))
    }

    @Test
    fun `a note of punctuation alone is no note`() {
        assertEquals("", lkMessageTextOf(null, " - ").plainText)
        assertEquals("", lkMessageTextOf(null, ".").plainText)
        assertEquals("См. вложение", lkMessageTextOf(null, "  См. вложение ").plainText)
    }

    @Test
    fun `a file continues the posting right above it, and not one the order pulled away`() {
        val first = file("a.pdf", daysAgo(0, 12)).copy(id = "p#0", entryId = "p")
        val second = file("b.pdf", daysAgo(0, 12)).copy(id = "p#1", entryId = "p")
        val other = file("c.pdf", daysAgo(0, 11)).copy(id = "q#0", entryId = "q")
        assertEquals(setOf("p#1"), GroupFileSection("s", null, listOf(first, second, other)).continuations)
        assertEquals(emptySet<String>(), GroupFileSection("s", null, listOf(first, other, second)).continuations)
    }
}
