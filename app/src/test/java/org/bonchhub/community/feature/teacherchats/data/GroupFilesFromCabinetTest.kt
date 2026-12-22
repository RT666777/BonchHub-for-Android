package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.core.lkdirect.LkFileLink
import org.bonchhub.community.core.lkdirect.LkGroupFileEntry
import org.bonchhub.community.core.lkdirect.LkPageParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GroupFilesFromCabinetTest {
    private val now = Instant.parse("2026-11-20T12:00:00Z")

    private fun pps(id: String, date: String) = LkGroupFileEntry(
        id = id, sender = "Иванов И.И.", date = date, time = "10:00:00", subject = "Лекция $id",
        message = "", messageMarkdown = "", files = listOf(LkFileLink("$id.pdf", "https://lk.sut.ru/$id.pdf")), source = "pps",
    )

    private fun cached(id: String, date: String, isRead: Boolean = false, sender: String = "Иванов И.И.") = GroupFileEntryDto(
        id = id, sender = sender, date = date, time = "10:00:00", subject = "Лекция $id", isRead = isRead,
        files = listOf(GroupFileAttachmentDto("$id.pdf", "https://lk.sut.ru/$id.pdf")),
    )

    @Test
    fun `postings deeper than the first page are kept from the stored list`() {
        val page = LkPageParsers.GroupFilesPage("ИКПИ-11", listOf(pps("120", "19-11-2026"), pps("110", "18-11-2026")))
        val stored = GroupFilesDto(files = listOf(cached("120", "19-11-2026"), cached("100", "01-10-2026"), cached("90", "01-09-2026")))

        val merged = groupFilesOf(page, stored, now)

        assertEquals(listOf("120", "110", "100", "90"), merged.files.map { it.id })
        assertEquals("ИКПИ-11", merged.groupName)
    }

    @Test
    fun `a stored posting newer than the oldest on the page and absent from it is gone from the cabinet`() {
        val page = LkPageParsers.GroupFilesPage(null, listOf(pps("120", "19-11-2026"), pps("110", "18-11-2026")))
        val stored = GroupFilesDto(
            groupName = "ИКПИ-11",
            files = listOf(cached("115", "18-11-2026"), cached("starosta-ab", "18-11-2026", sender = "Староста группы")),
        )

        val merged = groupFilesOf(page, stored, now)

        assertEquals(listOf("120", "110"), merged.files.map { it.id })
        assertEquals("ИКПИ-11", merged.groupName)
    }

    @Test
    fun `read marks are the app's and survive the phone's reading`() {
        val page = LkPageParsers.GroupFilesPage(null, listOf(pps("120", "19-11-2026")))
        val stored = GroupFilesDto(files = listOf(cached("120", "19-11-2026", isRead = true)))

        val merged = groupFilesOf(page, stored, now)

        assertTrue(merged.files.single().isRead)
        assertFalse(groupFilesOf(page, null, now).files.single().isRead)
    }

    @Test
    fun `the answer says it is fresh, so the server's staleness rule never fires on it`() {
        val merged = groupFilesOf(LkPageParsers.GroupFilesPage(null, emptyList()), null, now)

        assertEquals(false, merged.isCached)
        assertEquals("2026-11-20T15:00:00", merged.updatedAt)
    }
}
