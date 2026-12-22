package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.testing.unusedLkCabinet
import org.bonchhub.community.testing.serverOnlyLkAccess
import org.bonchhub.community.testing.SteppingClock
import org.bonchhub.community.core.database.cache.CachedDocumentEntity
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.teacherchats.domain.MailBox
import org.bonchhub.community.feature.teacherchats.domain.TeacherThreadBuilder
import org.bonchhub.community.testing.FakeCachedDocumentDao
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant

class TeacherLetterAttachmentsTest {
    private val captured = wirePayload(SutMessagesResponseDto.serializer(), "cabinet_messages_multiple.json")
    private val message = captured.messages.single()
    private val files get() = message.files!!
    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-11-04T14:00:00Z")
    }

    @Test fun `server response preserves every file in both mailbox directions`() {
        for (box in MailBox.entries) {
            val letter = message.toDomain(box, body = null)
            assertEquals(box, letter.box)
            assertTrue(letter.hasAttachment)
            assertEquals(listOf("Один.pdf", "Одинаковое имя.pdf", "Одинаковое имя.pdf"), letter.attachments.map { it.fileName })
            assertEquals(files.map { it.fileUrl }, letter.attachments.map { it.fileUrl })
            assertNotEquals(letter.attachments[1].fileUrl, letter.attachments[2].fileUrl)
        }
    }

    @Test fun `absent or null file list uses legacy metadata but empty list overrides it`() {
        val old = message.copy(files = null)
        assertEquals(1, old.toDomain(MailBox.INBOX, null).attachments.size)
        val encoded = wireJson.encodeToString(SutMessageDto.serializer(), old)
        val absent = wireJson.decodeFromString(SutMessageDto.serializer(), encoded)
        val explicitNull = wireJson.decodeFromString(SutMessageDto.serializer(), encoded.dropLast(1) + ",\"files\":null}")
        assertEquals(absent.toDomain(MailBox.INBOX, null), explicitNull.toDomain(MailBox.INBOX, null))
        val empty = old.copy(files = emptyList()).toDomain(MailBox.INBOX, null)
        assertFalse(empty.hasAttachment)
        assertTrue(empty.attachments.isEmpty())
    }

    @Test fun `relative escaped links resolve and a missing name comes from the decoded URL`() {
        val letter = message.copy(files = listOf(SutMessageAttachmentDto(
            fileUrl = "/cabinet/ini/Файл%20с%20пробелом.pdf?a=1&amp;b=2",
        ))).toDomain(MailBox.INBOX, null)
        assertEquals("Файл с пробелом.pdf", letter.attachments.single().fileName)
        assertEquals("https://lk.sut.ru/cabinet/ini/%D0%A4%D0%B0%D0%B9%D0%BB%20%D1%81%20%D0%BF%D1%80%D0%BE%D0%B1%D0%B5%D0%BB%D0%BE%D0%BC.pdf?a=1&b=2", letter.attachments.single().fileUrl)
    }

    @Test fun `a named unavailable file stays visible without an unsafe open URL`() {
        val letter = message.copy(files = listOf(
            SutMessageAttachmentDto("Без ссылки.pdf", null),
            SutMessageAttachmentDto("Неверная ссылка.pdf", "javascript:alert(1)"),
            SutMessageAttachmentDto(),
        )).toDomain(MailBox.INBOX, null)
        assertEquals(2, letter.attachments.size)
        assertTrue(letter.attachments.all { it.fileUrl == null })
        assertTrue(letter.hasAttachment)
    }

    @Test fun `thread counter counts files and body changes keep every attachment`() {
        val inbox = message.toDomain(MailBox.INBOX, null)
        val outbox = message.toDomain(MailBox.OUTBOX, null)
        val thread = TeacherThreadBuilder.build(listOf(inbox), listOf(outbox), emptyList(), emptyList()).single()
        assertEquals(6, thread.attachmentCount)
        assertEquals(inbox.attachments, inbox.copy(body = "Полный текст").attachments)
    }

    @Test fun `wire roundtrip keeps complete unknown and empty lists distinct`() {
        val document = TeacherMailboxDto(
            inbox = listOf(message, message.copy(id = "unknown", files = null), message.copy(id = "empty", files = emptyList())),
            outbox = listOf(message),
        )
        assertEquals(document, wireJson.decodeFromString(TeacherMailboxDto.serializer(), wireJson.encodeToString(TeacherMailboxDto.serializer(), document)))
    }

    @Test fun `a fresh legacy disk cache refreshes without losing offline content`() = runTest {
        val dao = FakeCachedDocumentDao()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cache = DocumentCache(dao, clock, dispatcher)
        val legacy = TeacherMailboxDto(inbox = listOf(message.copy(files = null)), outbox = listOf(message.copy(files = null)))
        dao.upsert(CachedDocumentEntity("teacher_mailbox:alice", wireJson.encodeToString(TeacherMailboxDto.serializer(), legacy), clock.instant()))
        val remote = FakeRemote(TeacherMailboxDto(inbox = listOf(message), outbox = listOf(message)))
        var repository = repository(remote, cache, dispatcher)
        assertEquals(1, repository.mailbox.peek("alice")!!.inbox.single().attachments.size)
        assertFalse(repository.isMailboxFresh("alice"))
        remote.failure = IOException("offline")
        try { repository.refreshIfNeeded("alice"); fail("network should fail") } catch (_: IOException) { }
        assertEquals(1, repository.mailbox.peek("alice")!!.inbox.single().attachments.size)
        remote.failure = null
        repository.refreshIfNeeded("alice")
        assertEquals(3, repository.mailbox.peek("alice")!!.inbox.single().attachments.size)
        assertEquals(3, repository.mailbox.peek("alice")!!.outbox.single().attachments.size)
        assertTrue(repository.isMailboxFresh("alice"))
        repository = repository(remote, DocumentCache(dao, clock, dispatcher), dispatcher)
        val before = remote.reads
        repository.refreshIfNeeded("alice")
        assertEquals(before, remote.reads)
        assertEquals(3, repository.observeThreads("alice").first()!!.single().letters.first().attachments.size)
        assertNull(repository.mailbox.peek("bob"))
        val letter = repository.mailbox.peek("alice")!!.inbox.single()
        repository.loadBody("alice", letter.copy(body = null))
        assertTrue(repository.observeThreads("alice").first()!!.single().letters.all { it.attachments.size == 3 })
    }

    @Test fun `unknown refreshed metadata keeps known files but confirmed empty removes them`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cache = DocumentCache(FakeCachedDocumentDao(), clock, dispatcher)
        val remote = FakeRemote(TeacherMailboxDto(inbox = listOf(message), outbox = listOf(message.copy(files = files.take(2)))))
        val repository = repository(remote, cache, dispatcher)
        repository.refresh("alice")
        remote.document = TeacherMailboxDto(inbox = listOf(message.copy(files = null)), outbox = listOf(message.copy(files = null)))
        repository.refresh("alice")
        assertEquals(3, repository.mailbox.peek("alice")!!.inbox.single().attachments.size)
        assertEquals(2, repository.mailbox.peek("alice")!!.outbox.single().attachments.size)
        remote.document = TeacherMailboxDto(inbox = listOf(message.copy(files = emptyList())), outbox = listOf(message.copy(files = emptyList())))
        repository.refresh("alice")
        assertTrue(repository.mailbox.peek("alice")!!.inbox.single().attachments.isEmpty())
        assertTrue(repository.mailbox.peek("alice")!!.outbox.single().attachments.isEmpty())
    }

    @Test fun `simultaneous list and conversation opens share a refresh`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val remote = FakeRemote(TeacherMailboxDto(inbox = listOf(message)))
        remote.gate = CompletableDeferred()
        val repository = repository(remote, DocumentCache(FakeCachedDocumentDao(), clock, dispatcher), dispatcher)
        val first = async { repository.refreshIfNeeded("alice") }
        val second = async { repository.refreshIfNeeded("alice") }
        testScheduler.runCurrent()
        assertEquals(1, remote.reads)
        remote.gate!!.complete(Unit)
        first.await(); second.await()
        assertEquals(1, remote.reads)
    }

    @Test fun `sending refreshes outbox with every uploaded file`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val remote = FakeRemote(TeacherMailboxDto(outbox = listOf(message)))
        val repository = repository(remote, DocumentCache(FakeCachedDocumentDao(), clock, dispatcher), dispatcher)
        val uploads = listOf("Первый.pdf", "Второй.xlsx", "Третий.docx").map {
            TeacherAttachment(it, "application/octet-stream", byteArrayOf(1, 2, 3))
        }
        repository.send("alice", "teacher", "Тема", "", uploads)
        assertEquals(uploads, remote.uploaded)
        assertEquals(3, repository.mailbox.peek("alice")!!.outbox.single().attachments.size)
    }

    @Test fun `retrofit sends each file as a separate multipart part including duplicate names`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().addHeader("Content-Type", "application/json").body("{\"success\":true}").build())
            val retrofit = Retrofit.Builder().baseUrl(server.url("/"))
                .addConverterFactory(wireJson.asConverterFactory("application/json".toMediaType())).build()
            RetrofitTeacherChatsRemoteDataSource(retrofit.create(TeacherChatsApi::class.java), retrofit.create(TeacherLetterApi::class.java), serverOnlyLkAccess(), unusedLkCabinet(), SteppingClock()).send("alice", "teacher", "Тема", "", listOf(
                TeacherAttachment("same.pdf", "application/pdf", "FIRST-CONTENT".toByteArray()),
                TeacherAttachment("same.pdf", "application/pdf", "SECOND-CONTENT".toByteArray()),
                TeacherAttachment("third.pdf", "application/pdf", "THIRD-CONTENT".toByteArray()),
            ))
            val request = server.takeRequest()
            assertEquals("/send_teacher_message", request.target)
            val body = request.body!!.utf8()
            assertEquals(3, Regex("name=\"files\"").findAll(body).count())
            assertTrue(body.indexOf("FIRST-CONTENT") < body.indexOf("SECOND-CONTENT"))
            assertTrue(body.indexOf("SECOND-CONTENT") < body.indexOf("THIRD-CONTENT"))
        } finally { server.close() }
    }

    @Test fun `oversized document reading stops one byte after the accepted limit`() {
        val source = ByteArrayInputStream(ByteArray(MAX_ATTACHMENT_BYTES.toInt() + 1024))
        val bytes = readAttachmentBytes(source)
        assertEquals(MAX_ATTACHMENT_BYTES.toInt() + 1, bytes.size)
        assertEquals(1023, source.available())
        assertEquals(AttachmentProblem.TOO_LARGE, attachmentProblem("large.pdf", bytes.size.toLong()))
    }

    @Test fun `attachment bytes remain intact at and below the accepted limit`() {
        for (size in listOf(0, 2048, MAX_ATTACHMENT_BYTES.toInt())) {
            val expected = ByteArray(size) { (it % 127).toByte() }
            assertArrayEquals(expected, readAttachmentBytes(ByteArrayInputStream(expected)))
        }
    }

    private fun repository(remote: FakeRemote, cache: DocumentCache, dispatcher: kotlinx.coroutines.CoroutineDispatcher) =
        TeacherChatsRepository(remote, LetterBodyStore(cache), TeacherDirectoryLookup { emptyList() }, cache, dispatcher)

    private class FakeRemote(var document: TeacherMailboxDto) : TeacherChatsRemoteDataSource {
        var reads = 0
        var failure: IOException? = null
        var gate: CompletableDeferred<Unit>? = null
        var uploaded = emptyList<TeacherAttachment>()
        override suspend fun mailbox(userId: String): TeacherMailboxDto {
            reads++
            failure?.let { throw it }
            gate?.await()
            return document
        }
        override suspend fun letterBody(userId: String, messageId: String, box: MailBox) = "Полный текст"
        override suspend fun send(userId: String, recipientId: String, title: String, text: String, attachments: List<TeacherAttachment>) { uploaded = attachments }
        override suspend fun groupFiles(userId: String, cached: GroupFilesDto?) = GroupFilesDto()
    }
}
