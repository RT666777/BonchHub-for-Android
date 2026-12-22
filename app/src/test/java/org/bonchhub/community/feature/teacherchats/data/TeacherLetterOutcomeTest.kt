package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.lkdirect.LkDirectException
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.teacherchats.domain.MailBox
import org.bonchhub.community.testing.FakeCachedDocumentDao
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant

class TeacherLetterOutcomeTest {
    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-11-21T13:00:00Z")
    }

    private fun row(id: String, subject: String) = SutMessageDto(id = id, subject = subject, sender = "Иванов И. И.")

    @Test fun `a timeout or a dropped connection may have sent the letter`() {
        assertTrue(letterMayHaveGone(SocketTimeoutException("timeout")))
        assertTrue(letterMayHaveGone(IOException("unexpected end of stream")))
        assertTrue(letterMayHaveGone(LkDirectException.Unreachable(requestMayHaveArrived = true)))
    }

    @Test fun `an answer or a connection that never opened is a verdict`() {
        assertFalse(letterMayHaveGone(ApiException(statusCode = 500, serverMessage = "Внутренняя ошибка сервера")))
        assertFalse(letterMayHaveGone(ApiException(statusCode = 400)))
        assertFalse(letterMayHaveGone(UnknownHostException("api")))
        assertFalse(letterMayHaveGone(ConnectException("refused")))
        assertFalse(letterMayHaveGone(LkDirectException.Unreachable(requestMayHaveArrived = false)))
        assertFalse(letterMayHaveGone(LkDirectException.Rejected("Тема сообщения обязательна.")))
        assertFalse(letterMayHaveGone(IllegalStateException()))
    }

    @Test fun `a new outbox row under the same subject confirms the letter`() {
        val before = listOf(row("1", "Курсовая"))
        assertTrue(letterAppeared(before, before + row("2", "  Вопрос  по   лабе "), "Вопрос по лабе"))
        assertTrue(letterAppeared(before, before + row("2", "вопрос по лабе"), "Вопрос по лабе"))
    }

    @Test fun `an old row with the same subject or a new row with another does not`() {
        val before = listOf(row("1", "Вопрос по лабе"))
        assertFalse(letterAppeared(before, before, "Вопрос по лабе"))
        assertFalse(letterAppeared(before, before + row("2", "Курсовая"), "Вопрос по лабе"))
    }

    @Test fun `with nothing cached before any row under the subject confirms it`() {
        assertTrue(letterAppeared(null, listOf(row("9", "Вопрос по лабе")), "Вопрос по лабе"))
    }

    @Test fun `a send that timed out but reached the outbox is a success`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val remote = TimingOutRemote(sentRow = row("2", "Вопрос по лабе"))
        val repository = repository(remote, dispatcher)

        repository.send("alice", "teacher", "Вопрос по лабе", "Текст", emptyList())

        assertEquals(listOf("2"), repository.mailbox.peek("alice")!!.outbox.map { it.id })
    }

    @Test fun `a send that timed out and is not in the outbox is unknown, not a network error`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = repository(TimingOutRemote(sentRow = null), dispatcher)

        try {
            repository.send("alice", "teacher", "Вопрос по лабе", "Текст", emptyList())
            fail("expected LetterOutcomeUnknownException")
        } catch (expected: LetterOutcomeUnknownException) {
            assertFalse(expected is IOException)
        }
    }

    @Test fun `a refusal from the server stays a refusal`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val remote = TimingOutRemote(sentRow = row("2", "Вопрос по лабе"), failure = ApiException(statusCode = 500))
        val repository = repository(remote, dispatcher)

        try {
            repository.send("alice", "teacher", "Вопрос по лабе", "Текст", emptyList())
            fail("expected ApiException")
        } catch (expected: ApiException) {
            assertEquals(0, remote.reads)
        }
    }

    private fun repository(remote: TeacherChatsRemoteDataSource, dispatcher: kotlinx.coroutines.CoroutineDispatcher): TeacherChatsRepository {
        val cache = DocumentCache(FakeCachedDocumentDao(), clock, dispatcher)
        return TeacherChatsRepository(remote, LetterBodyStore(cache), TeacherDirectoryLookup { emptyList() }, cache, dispatcher)
    }

    private class TimingOutRemote(
        private val sentRow: SutMessageDto?,
        private val failure: Exception = SocketTimeoutException("timeout"),
    ) : TeacherChatsRemoteDataSource {
        var reads = 0
        override suspend fun mailbox(userId: String): TeacherMailboxDto {
            reads++
            return TeacherMailboxDto(outbox = listOfNotNull(sentRow))
        }
        override suspend fun letterBody(userId: String, messageId: String, box: MailBox) = ""
        override suspend fun send(userId: String, recipientId: String, title: String, text: String, attachments: List<TeacherAttachment>) {
            throw failure
        }
        override suspend fun groupFiles(userId: String, cached: GroupFilesDto?) = GroupFilesDto()
    }
}
