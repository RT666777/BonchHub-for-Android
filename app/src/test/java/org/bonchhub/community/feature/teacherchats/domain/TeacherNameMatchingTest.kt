package org.bonchhub.community.feature.teacherchats.domain

import org.bonchhub.community.testing.wirePayload
import org.bonchhub.community.feature.teacherchats.data.SutMessagesResponseDto
import org.bonchhub.community.feature.teacherchats.data.TeacherRecipientsDto
import org.bonchhub.community.feature.teacherchats.data.toDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TeacherNameMatchingTest {
    private val inbox = wirePayload(SutMessagesResponseDto.serializer(), "cabinet_messages.json")
        .messages
        .map { it.toDomain(MailBox.INBOX, body = null) }

    private val recipients = wirePayload(
        TeacherRecipientsDto.serializer(),
        "cabinet_recipients.json",
    ).recipients.map { it.toDomain() }

    private val directory = listOf(
        TeacherReference(id = 7, fullName = "Ковалёва Наталья Александровна"),
        TeacherReference(id = 8, fullName = "Тихонов Игорь Петрович"),
    )

    @Test
    fun `ё and е are the same letter`() {
        assertEquals(
            TeacherNameKey.normalize("Ковалёва Н.А."),
            TeacherNameKey.normalize("Ковалева Н. А."),
        )
    }

    @Test
    fun `an abbreviated name and a full one share a key`() {
        val short = TeacherNameKey.candidates("Ковалёва Н.А.")
        val full = TeacherNameKey.candidates("Ковалева Наталья Александровна")
        assertTrue((short intersect full).isNotEmpty())
    }

    @Test
    fun `the surname can be written first or last`() {
        val surnameFirst = TeacherNameKey.candidates("Тихонов Игорь Петрович")
        val surnameLast = TeacherNameKey.candidates("Игорь Петрович Тихонов")
        assertTrue((surnameFirst intersect surnameLast).isNotEmpty())
    }

    @Test
    fun `two spellings of one teacher are one thread`() {
        val threads = TeacherThreadBuilder.build(inbox, emptyList(), recipients, directory)
        val kovaleva = threads.single { it.counterparty.teacherId == 7 }
        assertEquals(2, kovaleva.letters.size)
    }

    @Test
    fun `the fuller spelling is the one shown`() {
        val threads = TeacherThreadBuilder.build(inbox, emptyList(), recipients, directory)
        assertEquals(
            "Ковалёва Наталья Александровна",
            threads.single { it.counterparty.teacherId == 7 }.counterparty.displayName,
        )
    }

    @Test
    fun `a matched teacher gains both ids and can be replied to`() {
        val threads = TeacherThreadBuilder.build(inbox, emptyList(), recipients, directory)
        val counterparty = threads.single { it.counterparty.teacherId == 7 }.counterparty
        assertEquals("5512", counterparty.recipientId)
        assertTrue(counterparty.canReply)
    }

    @Test
    fun `a sender in neither list still gets a thread, and no reply button`() {
        val threads = TeacherThreadBuilder.build(inbox, emptyList(), recipients, directory)
        val dean = threads.single { it.counterparty.displayName == "Деканат ФИТ" }
        assertNull(dean.counterparty.recipientId)
        assertNull(dean.counterparty.teacherId)
        assertFalse(dean.counterparty.canReply)
    }

    @Test
    fun `threads are ordered by their newest letter`() {
        val threads = TeacherThreadBuilder.build(inbox, emptyList(), recipients, directory)
        val dates = threads.map { it.latest?.sentAt ?: Instant.EPOCH }
        assertEquals(dates.sortedDescending(), dates)
    }

    @Test
    fun `a letter the cabinet dated unreadably still opens its thread`() {
        val letter = inbox.single { it.senderName == "Деканат ФИТ" }
        assertNull(letter.sentAt)
        val threads = TeacherThreadBuilder.build(listOf(letter), emptyList(), recipients, directory)
        assertNotNull(threads.single().latest)
    }

    @Test
    fun `a full spelling wins over a short one whatever the length`() {
        assertEquals(
            "Ковалёва Наталья Александровна",
            TeacherNameKey.preferred("Ковалёва Н.А.", "Ковалёва Наталья Александровна"),
        )
        assertEquals(
            "Ковалёва Наталья Александровна",
            TeacherNameKey.preferred("Ковалёва Наталья Александровна", "Ковалёва Н.А."),
        )
    }

    @Test
    fun `a nameless sender is not matched to whoever happens to be first`() {
        assertEquals(setOf(TeacherNameKey.UNKNOWN), TeacherNameKey.candidates("   "))
    }
}
