package org.bonchhub.community.feature.messenger.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MessageRepliesTest {
    private fun message(
        id: Long?,
        body: String? = "текст",
        from: String = "ivan",
        replyTo: Long? = null,
        snippet: MessageReply? = null,
        isDeleted: Boolean = false,
        photos: List<MessagePhoto> = emptyList(),
        service: MessageService? = null,
    ) = ChatMessage(
        localId = "m-$id-$body",
        messageId = id,
        chatId = 1,
        senderUserId = from,
        isOutgoing = from == "u-self",
        body = if (isDeleted) null else body,
        sentAt = Instant.parse("2026-11-26T10:00:00Z"),
        isEdited = false,
        isDeleted = isDeleted,
        deliveryState = DeliveryState.READ,
        service = service,
        photos = photos,
        replyToMessageId = replyTo,
        replyTo = snippet,
    )

    private fun photo(id: Long, video: Boolean = false) = MessagePhoto(
        key = "remote-$id",
        serverId = id,
        fullUrl = null,
        previewUrl = null,
        thumbnailUrl = "https://t/$id",
        localFile = null,
        width = 10,
        height = 10,
        placeholder = null,
        video = if (video) MessageVideo(durationMs = 1000, hasAudio = true) else null,
    )

    private val staleSnippet = MessageReply(messageId = 10, senderUserId = "ivan", body = "старое", isDeleted = false)

    @Test
    fun `a loaded original is quoted as it is now, not as the snippet says`() {
        val resolved = resolveQuotes(
            listOf(
                message(10, body = "исправлено"),
                message(11, from = "u-self", replyTo = 10, snippet = staleSnippet),
            ),
        )
        assertEquals("исправлено", resolved[1].replyTo?.body)
    }

    @Test
    fun `an original deleted here shows in the reply at once`() {
        val resolved = resolveQuotes(
            listOf(
                message(10, isDeleted = true),
                message(11, replyTo = 10, snippet = staleSnippet),
            ),
        )
        assertTrue(resolved[1].replyTo!!.isDeleted)
        assertNull(quoteLine(resolved[1].replyTo!!))
    }

    @Test
    fun `an original not loaded is quoted from the snippet`() {
        val resolved = resolveQuotes(listOf(message(11, replyTo = 10, snippet = staleSnippet)))
        assertEquals("старое", resolved[0].replyTo?.body)
    }

    @Test
    fun `a reply with neither the original nor a snippet quotes a deleted message`() {
        val resolved = resolveQuotes(listOf(message(11, replyTo = 10)))
        assertTrue(resolved[0].replyTo!!.isDeleted)
        assertEquals(10L, resolved[0].replyTo!!.messageId)
    }

    @Test
    fun `a deleted reply quotes nothing`() {
        val resolved = resolveQuotes(
            listOf(message(10), message(11, replyTo = 10, snippet = staleSnippet, isDeleted = true)),
        )
        assertNull(resolved[1].replyTo)
    }

    @Test
    fun `a conversation without replies is handed back untouched`() {
        val messages = listOf(message(10), message(11))
        assertSame(messages, resolveQuotes(messages))
    }

    @Test
    fun `a quoted album counts its videos`() {
        val resolved = resolveQuotes(
            listOf(
                message(10, body = null, photos = listOf(photo(1), photo(2, video = true))),
                message(11, replyTo = 10),
            ),
        )
        val quote = resolved[1].replyTo!!
        assertEquals(2, quote.photoCount)
        assertEquals(1, quote.videoCount)
        assertEquals("Альбом: 1 фото, 1 видео", quoteLine(quote))
    }

    @Test
    fun `the timeline draws the resolved quote`() {
        val timeline = buildChatTimeline(
            listOf(message(10, body = "новое"), message(11, replyTo = 10, snippet = staleSnippet)),
        )
        val reply = timeline.filterIsInstance<ChatTimelineItem.Bubble>().last().message
        assertEquals("новое", reply.replyTo?.body)
    }

    @Test
    fun `only a named, living message of somebody speaking can be answered`() {
        assertTrue(message(10).canBeRepliedTo)
        assertFalse(message(null).canBeRepliedTo)
        assertFalse(message(10, isDeleted = true).canBeRepliedTo)
        assertFalse(message(10, service = MessageService(ServiceAction.UNKNOWN)).canBeRepliedTo)
    }

    @Test
    fun `a quote is one line`() {
        val quote = MessageReply(messageId = 1, senderUserId = "a", body = "  первая\n\nвторая  ", isDeleted = false)
        assertEquals("первая вторая", quoteLine(quote))
    }
}
