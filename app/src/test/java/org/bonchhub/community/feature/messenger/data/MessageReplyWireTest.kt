package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.feature.messenger.data.local.mergeMessage
import org.bonchhub.community.feature.messenger.domain.quoteLine
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageReplyWireTest {
    private val viewer = "u-self"

    private val page = wirePayload(MessagesPageDto.serializer(), "messaging_reply_messages.json")

    private fun message(index: Int) = page.messages[index].toEntity(viewer).toDomain(viewer)

    @Test
    fun `a reply to words quotes its author and the words`() {
        val message = message(0)
        assertEquals(900L, message.replyToMessageId)
        val quote = message.replyTo!!
        assertEquals(900L, quote.messageId)
        assertEquals(viewer, quote.senderUserId)
        assertFalse(quote.isDeleted)
        assertEquals("Пара сегодня в 513?", quoteLine(quote))
    }

    @Test
    fun `a quoted album without a caption is named, never its stand-in`() {
        val quote = message(1).replyTo!!
        assertNull(quote.body)
        assertEquals(2, quote.photoCount)
        assertEquals(12L, quote.photo?.serverId)
        assertEquals("https://api.example.test/messaging/photos/12/thumbnail", quote.photo?.thumbnailModel)
        assertEquals("Альбом: 2 фото", quoteLine(quote))
    }

    @Test
    fun `a quoted video is read from media and shows its caption`() {
        val quote = message(2).replyTo!!
        assertEquals(1, quote.photoCount)
        assertEquals(1, quote.videoCount)
        assertEquals(4200L, quote.photo?.video?.durationMs)
        assertEquals("с лекции", quoteLine(quote))
    }

    @Test
    fun `a reply to a purged original stays a reply with nothing to quote`() {
        val message = message(3)
        assertEquals(870L, message.replyToMessageId)
        val quote = message.replyTo!!
        assertTrue(quote.isDeleted)
        assertNull(quote.senderUserId)
        assertNull(quoteLine(quote))
    }

    @Test
    fun `a deleted reply keeps which message it answered`() {
        val entity = page.messages[4].toEntity(viewer)
        assertTrue(entity.isDeleted)
        assertEquals(905L, entity.replyToMessageId)
    }

    @Test
    fun `a copy without the quote does not take it away`() {
        val reply = page.messages[0].toEntity(viewer)
        val bare = page.messages[0].copy(replyToMessageId = null, replyTo = null, version = 2).toEntity(viewer)
        val merged = mergeMessage(reply, bare)
        assertEquals(900L, merged.replyToMessageId)
        assertEquals(reply.replyJson, merged.replyJson)
    }

    @Test
    fun `the server's quote replaces the one this phone built`() {
        val sent = page.messages[0].toEntity(viewer).copy(
            messageId = null,
            replyJson = encodeStoredReply(StoredReply(senderUserId = viewer, body = "старый текст")),
        )
        val merged = mergeMessage(sent, page.messages[0].toEntity(viewer))
        assertEquals("Пара сегодня\nв 513?", decodeStoredReply(merged.replyJson)?.body)
    }

    @Test
    fun `a quote is built from this phone's copy of the original`() {
        val original = page.messages[0].toEntity(viewer)
        val stored = StoredReply.quoting(original)
        assertEquals("u-peer", stored.senderUserId)
        assertEquals("Да, в 513", stored.body)
        assertEquals(0, stored.photoCount)
    }

    @Test
    fun `replyToMessageId is sent only on a reply`() {
        val json = Json { encodeDefaults = false }
        assertEquals(
            """{"clientMessageId":"c","body":"да"}""",
            json.encodeToString(SendMessageRequest.serializer(), SendMessageRequest("c", "да")),
        )
        assertEquals(
            """{"clientMessageId":"c","body":"да","replyToMessageId":900}""",
            json.encodeToString(SendMessageRequest.serializer(), SendMessageRequest("c", "да", replyToMessageId = 900)),
        )
        assertEquals(
            """{"peerUserId":"p","clientMessageId":"c","body":"да","replyToMessageId":900}""",
            json.encodeToString(
                SendDirectMessageRequest.serializer(),
                SendDirectMessageRequest("p", "c", "да", replyToMessageId = 900),
            ),
        )
    }
}
