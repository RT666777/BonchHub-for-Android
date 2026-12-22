package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.feature.teacherchats.domain.MailBox
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CabinetMailWireTest {
    private val letters = wirePayload(SutMessagesResponseDto.serializer(), "cabinet_messages.json")
        .messages
        .map { it.toDomain(MailBox.INBOX, body = null) }

    @Test
    fun `the cabinet's own date format is read in Moscow`() {
        assertEquals(Instant.parse("2026-08-17T06:05:45Z"), letters[0].sentAt)
    }

    @Test
    fun `a missing time is midnight, not a missing letter`() {
        assertEquals(Instant.parse("2026-08-11T21:00:00Z"), letters[1].sentAt)
    }

    @Test
    fun `a missing date is no timestamp at all`() {
        assertNull(letters[2].sentAt)
        assertEquals("", letters[2].rawDate)
    }

    @Test
    fun `an empty content field is not a body`() {
        assertTrue(letters[0].needsBody)
        assertFalse(letters[1].needsBody)
    }

    @Test
    fun `a letter with no body shows its subject instead`() {
        assertEquals("Перенос занятия", letters[0].displayText)
        assertEquals(
            "Во вложении методические указания. Отчёт принимаю до пятницы.",
            letters[1].displayText,
        )
    }

    @Test
    fun `an attachment is carried with its name and its link`() {
        assertTrue(letters[1].hasAttachment)
        assertEquals("лабораторная_4.pdf", letters[1].attachments.single().fileName)
        assertNotNull(letters[1].attachments.single().fileUrl)
        assertFalse(letters[0].hasAttachment)
    }
}
