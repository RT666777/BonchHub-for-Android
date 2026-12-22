package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.feature.messenger.domain.DeliveryState
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MessengerWireMappingTest {
    private val viewer = "u-self"

    private val chats = wirePayload(ListSerializer(ChatDto.serializer()), "messaging_chats.json")

    private val page = wirePayload(MessagesPageDto.serializer(), "messaging_messages.json")

    @Test
    fun `a naive timestamp is Moscow, not UTC`() {
        val entity = chats[0].lastMessage!!.toEntity(viewer)
        assertEquals(Instant.parse("2026-08-17T18:05:00Z"), entity.sentAt)
    }

    @Test
    fun `the peer is the one the server named`() {
        val chat = chats[0].toEntity(viewer, chatId = 11)
        assertEquals("u-peer", chat.peerUserId)
        assertEquals(StatusEmoji.Unicode("🎧"), chat.peer().emoji)
        assertEquals("Аркадий Белов", chat.peer().displayName)
        assertFalse(chat.peer().isDeleted)
    }

    @Test
    fun `a chat with no peer field falls back to whoever is not the viewer`() {
        val chat = chats[2].toEntity(viewer, chatId = 13)
        assertEquals("u-third", chat.peerUserId)
        assertEquals("Пётр Гринёв", chat.peer().displayName)
    }

    @Test
    fun `a deleted account is a peer, not an absence`() {
        val chat = chats[1].toEntity(viewer, chatId = 12)
        assertTrue(chat.peerIsDeleted)
        assertEquals("Удалённый аккаунт", chat.peer().displayName)
    }

    @Test
    fun `a deleted message carries no body and says so`() {
        val message = chats[1].lastMessage!!.toEntity(viewer).toDomain(viewer)
        assertTrue(message.isDeleted)
        assertNull(message.body)
        assertFalse(message.isEdited)
    }

    @Test
    fun `the unread count is the server's`() {
        assertEquals(2, chats[0].toEntity(viewer, chatId = 11).unreadCount)
        assertEquals(0, chats[1].toEntity(viewer, chatId = 12).unreadCount)
    }

    @Test
    fun `updatedAt never trails the last message`() {
        val chat = chats[0].toEntity(viewer, chatId = 11)
        assertEquals(Instant.parse("2026-08-17T18:05:00Z"), chat.updatedAt)
    }

    @Test
    fun `a message is stored under its client id, whoever generated it`() {
        val own = page.messages[1]
        assertEquals("local-${own.clientMessageId}", own.localId())
    }

    @Test
    fun `an outgoing message that was read shows two ticks, and an incoming one shows none`() {
        val own = page.messages[1].toEntity(viewer).toDomain(viewer)
        assertEquals(DeliveryState.READ, own.deliveryState)
        assertTrue(own.isOutgoing)
        assertTrue(own.isEdited)

        val theirs = page.messages[0].toEntity(viewer).toDomain(viewer)
        assertFalse(theirs.isOutgoing)
    }

    @Test
    fun `a page that is not the end names the message to page before`() {
        assertEquals(902L, page.nextBeforeMessageId)
    }

    @Test
    fun `a chat that has never been written in has no preview`() {
        assertNull(chats[2].lastMessage)
    }
}
