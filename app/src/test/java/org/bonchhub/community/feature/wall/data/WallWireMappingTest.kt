package org.bonchhub.community.feature.wall.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.wall.domain.CommentPhoto
import org.bonchhub.community.feature.wall.domain.CommentThreadEvent
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.ReactionCount
import org.bonchhub.community.feature.wall.domain.WallEvent
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.feature.wall.domain.WallPostThreadEvent
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class WallWireMappingTest {
    private val receivedAt = Instant.parse("2026-09-24T10:00:00Z")
    private val page = wirePayload(WallPageDto.serializer(), "wall_page.json").toDomain(receivedAt)

    @Test
    fun `the page carries the rights and the refusal in the server's words`() {
        assertFalse(page.capabilities.canPost)
        assertEquals("owner_only", page.capabilities.postDenial?.code)
        assertEquals("Владелец закрыл стену для записей.", page.capabilities.postDenial?.message)
        assertTrue(page.capabilities.canReact)
        assertEquals(12, page.postsCount)
        assertEquals(345L, page.nextBeforeId)
        assertTrue(page.pinned!!.isPinned)
    }

    @Test
    fun `a nameless author is a student and an empty avatar is none`() {
        val author = page.posts.single().author
        assertEquals("Студент", author.name)
        assertNull(author.avatarUrl)
    }

    @Test
    fun `a broken photo is left out rather than drawn as an empty tile`() {
        val photos = page.posts.single().photos
        assertEquals(listOf(11L), photos.map { it.id })
        assertEquals(1600f / 1200f, photos.single().aspectRatio, 0.001f)
    }

    @Test
    fun `reactions are canonical, empty ones dropped, and the viewer's own known`() {
        val reactions = page.posts.single().reactions
        assertEquals(
            listOf(ReactionCount("🔥", 2), ReactionCount(ReactionCatalog.canonical("❤️"), 1)),
            reactions.counts,
        )
        assertEquals(ReactionCatalog.canonical("❤️"), reactions.knownMine)
        assertEquals(3L, reactions.version)
    }

    @Test
    fun `the times are Moscow wall clocks and an edit is noticed`() {
        val post = page.posts.single()
        assertEquals(Instant.parse("2026-09-24T09:00:00Z"), post.createdAt)
        assertEquals(Instant.parse("2026-09-25T09:00:00Z"), post.editableUntil)
        assertTrue(post.editedAt != null)
        assertTrue(post.isEditableBy("u-friend", Instant.parse("2026-09-24T20:00:00Z")))
        assertFalse(post.isEditableBy("u-friend", Instant.parse("2026-09-25T10:00:00Z")))
        assertFalse(post.isEditableBy("u-owner", Instant.parse("2026-09-24T20:00:00Z")))
    }

    @Test
    fun `a tombstone has no words, photo or reactions, and one's own comment is known`() {
        val comments = wirePayload(WallCommentsPageDto.serializer(), "wall_comments.json").toPage("u-me", receivedAt).comments
        val (tombstone, mine) = comments
        assertTrue(tombstone.isDeleted)
        assertEquals("", tombstone.body)
        assertTrue(tombstone.reactions.isEmpty)
        assertTrue(mine.isMine)
        assertEquals("c:k-11", mine.key)
        assertEquals("https://example.org/preview.jpg", (mine.photo as CommentPhoto.Remote).displayModel)
        assertEquals("👍", mine.reactions.knownMine)
    }

    @Test
    fun `a frame is one for everybody, so it never knows the viewer's reaction`() {
        val frame = frame(
            """{"topic":"wall:u-owner","type":"wall_post_reactions","ownerUserId":"u-owner","postId":345,
               "reactions":[{"emoji":"🔥","count":3}],"reactionsVersion":4}""",
        )
        val event = frame.toWallEvent("u-owner", receivedAt) as WallEvent.Reactions
        assertFalse(event.reactions.isMineKnown)
        assertEquals(4L, event.reactions.version)
        assertNull(frame.toWallEvent("u-other", receivedAt))
    }

    @Test
    fun `an unpin is a pin of nothing, and an unknown kind is ignored`() {
        assertEquals(
            WallEvent.Pinned(null),
            frame("""{"type":"wall_post_pinned","ownerUserId":"o","pinnedPostId":null}""").toWallEvent("o", receivedAt),
        )
        assertNull(frame("""{"type":"wall_post_teleported","ownerUserId":"o"}""").toWallEvent("o", receivedAt))
        assertEquals(
            WallEvent.CapabilitiesChanged,
            frame("""{"type":"wall_capabilities_changed","ownerUserId":"o"}""").toWallEvent("o", receivedAt),
        )
    }

    @Test
    fun `one's own comment in a thread frame is recognised by the author`() {
        val event = frame(
            """{"type":"wall_comment_created","postId":345,"commentsCount":2,
               "comment":{"id":12,"postId":345,"body":"ок","createdAt":"2026-09-24T12:07:00","isDeleted":false,
               "clientCommentId":"k-12","author":{"userId":"u-me","name":"Я"},"isMine":false,
               "photo":null,"reactions":[],"myReaction":null,"reactionsVersion":0}}""",
        ).toThreadEvent(345, viewerId = "u-me", receivedAt = receivedAt)
        val created = (event as WallPostThreadEvent.Comment).event as CommentThreadEvent.Created
        assertTrue(created.comment.isMine)
        assertEquals(2, created.commentsCount)
    }

    @Test
    fun `an edit is matched by the post inside it`() {
        val event = frame(
            """{"type":"wall_post_updated","ownerUserId":"o","post":{"id":7,"ownerUserId":"o",
               "author":{"userId":"o","name":"А"},"body":"новый текст","createdAt":"2026-09-24T12:00:00"}}""",
        ).toThreadEvent(7, viewerId = null, receivedAt = receivedAt)
        assertEquals("новый текст", (event as WallPostThreadEvent.PostUpdated).post.body)
        assertFalse(event.post.reactions.isMineKnown)
    }

    @Test
    fun `a refusal is told in the server's words only when it came with a code`() {
        val refused = wallFailure(ApiException(403, code = "blocked", serverMessage = "Вы не можете писать здесь."))
        assertEquals("Вы не можете писать здесь.", (refused as WallException.Refused).serverMessage)
        assertTrue(wallFailure(ApiException(401, serverMessage = "Not authenticated")) is WallException.SignInRequired)
        assertTrue(wallFailure(ApiException(404, code = "post_not_found", serverMessage = "…")) is WallException.NotFound)
        assertTrue(wallFailure(ApiException(409, code = "photo_unavailable", serverMessage = "…")) is WallException.PhotoUnavailable)
        assertTrue(wallFailure(ApiException(502)) is WallException.Unavailable)
        assertTrue(wallFailure(IOException("reset")) is WallException.Unavailable)
    }

    private fun frame(text: String): WallFrameDto =
        checkNotNull(decodeWallFrame(wireJson, wireJson.parseToJsonElement(text).jsonObject))
}
