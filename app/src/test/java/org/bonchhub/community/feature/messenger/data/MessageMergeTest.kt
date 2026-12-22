package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.feature.messenger.data.local.ChatMessageEntity
import org.bonchhub.community.feature.messenger.data.local.mergeMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MessageMergeTest {
    private val pending = ChatMessageEntity(
        ownerUserId = "u-self",
        localId = "local-cid",
        chatId = 11,
        messageId = null,
        senderUserId = "u-self",
        clientMessageId = "cid",
        body = "Уже еду",
        messageType = "text",
        sentAt = Instant.parse("2026-08-17T18:00:00Z"),
        deliveredAt = null,
        readAt = null,
        editedAt = null,
        deletedAt = null,
        version = 1,
        isDeleted = false,
        failure = "Нет соединения",
    )

    private val fromServer = pending.copy(
        messageId = 903,
        sentAt = Instant.parse("2026-08-17T18:00:04Z"),
        deliveredAt = Instant.parse("2026-08-17T18:00:06Z"),
        failure = null,
    )

    @Test
    fun `the row keeps the identity it was drawn under`() {
        assertEquals("local-cid", mergeMessage(pending, fromServer).localId)
    }

    @Test
    fun `a server copy clears a failure this phone had concluded`() {
        assertNull(mergeMessage(pending, fromServer).failure)
    }

    @Test
    fun `a pending message adopts the server's time, and only then`() {
        assertEquals(Instant.parse("2026-08-17T18:00:04Z"), mergeMessage(pending, fromServer).sentAt)

        val local = fromServer.copy(messageId = null, sentAt = Instant.parse("2026-08-17T19:00:00Z"))
        assertEquals(fromServer.sentAt, mergeMessage(fromServer, local).sentAt)
    }

    @Test
    fun `delivery stamps only ever move forward`() {
        val stale = fromServer.copy(deliveredAt = null, readAt = null)
        val read = fromServer.copy(readAt = Instant.parse("2026-08-17T18:05:00Z"))

        val merged = mergeMessage(read, stale)
        assertEquals(Instant.parse("2026-08-17T18:05:00Z"), merged.readAt)
        assertEquals(fromServer.deliveredAt, merged.deliveredAt)
    }

    @Test
    fun `deletion is absorbing and takes the body with it`() {
        val deleted = fromServer.copy(
            isDeleted = true,
            deletedAt = Instant.parse("2026-08-17T18:10:00Z"),
            body = null,
            version = 3,
        )
        val merged = mergeMessage(deleted, fromServer)
        assertTrue(merged.isDeleted)
        assertNull(merged.body)
    }

    @Test
    fun `an older version does not overwrite a newer body`() {
        val edited = fromServer.copy(body = "Уже подъезжаю", version = 2)
        assertEquals("Уже подъезжаю", mergeMessage(edited, fromServer).body)
        assertEquals(2, mergeMessage(edited, fromServer).version)
    }

    @Test
    fun `the chat id moves only when the server names it`() {
        val materialised = fromServer.copy(chatId = 42)
        assertEquals(42, mergeMessage(pending.copy(chatId = -1), materialised).chatId)

        val localGuess = fromServer.copy(chatId = 99, messageId = null)
        assertEquals(11, mergeMessage(fromServer, localGuess).chatId)
    }
}
