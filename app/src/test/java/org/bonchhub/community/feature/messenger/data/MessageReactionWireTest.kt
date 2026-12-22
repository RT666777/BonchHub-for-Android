package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.feature.messenger.data.local.mergeMessage
import org.bonchhub.community.feature.messenger.domain.mineOf
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageReactionWireTest {
    private val viewer = "u-self"

    private val page = wirePayload(MessagesPageDto.serializer(), "messaging_reaction_messages.json")

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `chips keep the server's order, canonical, with who reacted`() {
        val message = page.messages[0].toEntity(viewer).toDomain(viewer)
        assertEquals(listOf("❤", "👍"), message.reactions.map { it.emoji })
        assertEquals(listOf("u-peer", "u-self"), message.reactions[0].userIds)
        assertEquals("❤", message.reactions.mineOf(viewer))
    }

    @Test
    fun `a tombstone has no chips`() {
        assertTrue(page.messages[1].toEntity(viewer).toDomain(viewer).reactions.isEmpty())
    }

    @Test
    fun `a copy without reactions keeps the known ones`() {
        val known = page.messages[0].toEntity(viewer)
        val fromList = page.messages[0].copy(reactions = null, reactionsVersion = null).toEntity(viewer)
        val merged = mergeMessage(known, fromList)
        assertEquals(known.reactionsJson, merged.reactionsJson)
        assertEquals(3L, merged.reactionsVersion)
    }

    @Test
    fun `an older list of reactions is dropped`() {
        val known = page.messages[0].toEntity(viewer)
        val stale = page.messages[0].copy(reactions = emptyList(), reactionsVersion = 2).toEntity(viewer)
        assertEquals(known.reactionsJson, mergeMessage(known, stale).reactionsJson)
        val newer = page.messages[0].copy(reactions = emptyList(), reactionsVersion = 4).toEntity(viewer)
        assertTrue(decodeReactions(mergeMessage(known, newer).reactionsJson).isEmpty())
    }

    @Test
    fun `an emoji with the selector is the same chip`() {
        val chips = decodeReactions(encodeReactions(listOf(MessageReactionDto("❤️", 1, listOf("a")))))
        assertEquals("❤", chips.single().emoji)
    }

    @Test
    fun `the reactions event decodes into the write's answer`() {
        val payload = """{"chatId": 7, "messageId": 42, "reactionsVersion": 3,
            "reactions": [{"emoji": "❤", "count": 2, "userIds": ["a", "b"]}]}"""
        val dto = json.decodeFromString(MessageReactionsDto.serializer(), payload)
        assertEquals(42L, dto.messageId)
        assertEquals(3L, dto.reactionsVersion)
        assertEquals(2, dto.reactions.single().count)
    }

    @Test
    fun `an unseen reaction to words quotes them`() {
        val unseen = json.decodeFromString(
            UnseenReactionDto.serializer(),
            """{"messageId": 42, "userId": "b", "emoji": "👍", "reactedAt": "2026-09-27T21:00:00",
                "messageBody": "Спасибо, проверю…"}""",
        ).toDomain()
        assertEquals("👍", unseen.emoji)
        assertEquals("Спасибо, проверю…", unseen.messageBody)
        assertEquals(0, unseen.photoCount)
    }

    @Test
    fun `an unseen reaction to an album quotes its caption, never the stand-in`() {
        val bare = json.decodeFromString(
            UnseenReactionDto.serializer(),
            """{"messageId": 42, "emoji": "❤", "messageBody": "📷 Альбом: 2 фото",
                "messageCaption": null, "messagePhotoCount": 2}""",
        ).toDomain()
        assertNull(bare.messageBody)
        assertEquals(2, bare.photoCount)
        val video = json.decodeFromString(
            UnseenReactionDto.serializer(),
            """{"messageId": 43, "emoji": "❤", "messageBody": "🎬 Видео", "messageMediaCount": 1,
                "messageMedia": {"type": "video", "id": 3, "posterUrl": "https://p"}}""",
        ).toDomain()
        assertTrue(video.isVideo)
    }

    @Test
    fun `a reaction is sent as the emoji`() {
        assertEquals("""{"emoji":"❤"}""", Json.encodeToString(ReactionRequest.serializer(), ReactionRequest("❤")))
    }
}
