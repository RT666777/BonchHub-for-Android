package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.feature.teacherchats.domain.GroupFileKind
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class GroupFilesWireTest {
    private val files = wirePayload(GroupFilesDto.serializer(), "group_files.json").toDomain()

    @Test
    fun `postings unfold into their files in order, and one without attachments leaves nothing`() {
        assertEquals(
            listOf("Rezyltati_KR-1.xlsx", "planraboti_04.12.docx", "Лекция 3", "zadanie5_25.pdf"),
            files.files.map { it.fileName },
        )
        assertEquals("ИКВТ-31", files.groupName)
    }

    @Test
    fun `a file is keyed by its posting and position, not by its link`() {
        assertEquals(listOf("3857010#0", "3689945#0", "3689945#1", "star-2f1c#0"), files.files.map { it.id })
    }

    @Test
    fun `every file carries its posting's context`() {
        val second = files.files[1]
        assertEquals("Курсовая работа", second.subject)
        assertEquals("Смирнов Олег Викторович", second.sender)
        assertEquals(Instant.parse("2026-09-21T09:04:48Z"), second.sentAt)
        assertEquals("3689945", second.entryId)
    }

    @Test
    fun `a dash in the text field is not a note`() {
        assertEquals("", files.files[1].note)
        assertEquals("Проверьте свои баллы.", files.files[0].note)
    }

    @Test
    fun `a relative, escaped link resolves against the cabinet and a script link is dropped`() {
        val lecture = files.files[2]
        assertEquals(
            "https://lk.sut.ru/cabinet/ini/subconto/sendto/101/3689945/lekciya%203.pptx?download=1&v=2",
            lecture.url,
        )
        assertEquals(GroupFileKind.PRESENTATION, lecture.kind)
        assertEquals(2, files.files.count { it.entryId == "3689945" })
    }

    @Test
    fun `the starosta's tab has no subject and no text, and still lists its files`() {
        val starosta = files.files.last()
        assertEquals("Староста группы", starosta.sender)
        assertEquals("", starosta.subject)
        assertEquals("", starosta.note)
        assertEquals(GroupFileKind.PDF, starosta.kind)
    }

    @Test
    fun `kinds come from the extension`() {
        assertEquals(
            listOf(GroupFileKind.SPREADSHEET, GroupFileKind.DOCUMENT, GroupFileKind.PRESENTATION, GroupFileKind.PDF),
            files.files.map { it.kind },
        )
    }

    @Test
    fun `an unreadable date is kept as the cabinet wrote it`() {
        val undated = GroupFilesDto(
            files = listOf(
                GroupFileEntryDto(
                    id = "1",
                    date = "не дата",
                    files = listOf(GroupFileAttachmentDto("a.pdf", "https://lk.sut.ru/a.pdf")),
                ),
            ),
        ).toDomain().files.single()
        assertNull(undated.sentAt)
        assertEquals("не дата", undated.rawDate)
    }

    @Test
    fun `a posting of links alone is a row of its own, named by its link or counted`() {
        val rows = GroupFilesDto(
            files = listOf(
                GroupFileEntryDto(
                    id = "7",
                    message = "Актуальный список",
                    messageMarkdown = "[Актуальный список](<https://docs.google.com/t>)",
                ),
                GroupFileEntryDto(id = "8", message = "https://a.org/1 и https://b.org/2"),
                GroupFileEntryDto(id = "9", message = "Занятие переносится"),
            ),
        ).toDomain().files
        assertEquals(listOf("7#links", "8#links"), rows.map { it.id })
        assertEquals(GroupFileKind.LINK, rows[0].kind)
        assertEquals("Актуальный список", rows[0].fileName)
        assertEquals("https://docs.google.com/t", rows[0].url)
        assertEquals("", rows[1].fileName)
        assertEquals("", rows[1].url)
        assertEquals(2, rows[1].message.links.size)
    }
}
