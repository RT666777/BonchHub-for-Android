package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedAuthor
import org.bonchhub.community.feature.feed.domain.FeedCapabilities
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedReply
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.wall.domain.PostPhoto
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant

class FeedReportsTest {
    private val author = FeedAuthor("u1", "Анна Иванова", "anna", null, null, isOfficial = false, profileVisible = true)

    private fun post(body: String, photos: List<PostPhoto> = emptyList()) = FeedPost(
        id = 118, author = author, body = body, createdAt = Instant.EPOCH, editedAt = null, editableUntil = null,
        clientPostId = null, audience = FeedAudience.EVERYONE,
        replyPolicy = FeedReplyPolicy.EVERYONE, photos = photos, poll = null,
        lesson = null, reactions = ReactionSummary.None, replyCount = 0, views = 0, topReply = null, isSeen = false,
        capabilities = FeedCapabilities.None, readAt = 1,
    )

    private fun reply(body: String) = FeedReply(
        id = 501, postId = 118, rootId = null, author = author.copy(userId = "u2"), body = body, createdAt = Instant.EPOCH,
        isDeleted = false, replyTo = null, clientReplyId = null, reactions = ReactionSummary.None, children = emptyList(),
    )

    @Test
    fun `a post is reported as a feed post, by its id, with what the reporter saw`() {
        val request = feedPostReportRequest(
            post("Текст", listOf(PostPhoto(5, "https://x/1.webp", "p1", 10, 10, null), PostPhoto(6, "https://x/2.webp", "p2", 10, 10, null))),
            "Спам",
        )

        assertEquals("feed_post", request.locationType)
        assertEquals("118", request.locationId)
        assertEquals("Жалоба на запись в ленте", request.subject)
        assertEquals("Спам", request.description)
        val metadata = request.metadata!!
        assertEquals(118L, metadata.getValue("post_id").jsonPrimitive.content.toLong())
        assertEquals("u1", metadata.getValue("post_author").jsonPrimitive.content)
        assertEquals("Текст", metadata.getValue("post_text_preview").jsonPrimitive.content)
        assertEquals("https://x/1.webp https://x/2.webp", metadata.getValue("post_photo_urls").jsonPrimitive.content)
        assertEquals("feed", metadata.getValue("screen").jsonPrimitive.content)
        assertEquals(setOf("post_id", "post_author", "post_text_preview", "post_photo_urls", "screen"), metadata.keys)
    }

    @Test
    fun `a post without photos has an empty list of them, not a missing key`() {
        val metadata = feedPostReportRequest(post("Текст"), "x").metadata!!

        assertEquals(JsonPrimitive(""), metadata.getValue("post_photo_urls"))
    }

    @Test
    fun `a reply is reported as a feed reply, with the post it is under`() {
        val request = feedReplyReportRequest(118, reply("Ответ"), "Оскорбление")

        assertEquals("feed_reply", request.locationType)
        assertEquals("501", request.locationId)
        assertEquals("Жалоба на ответ в ленте", request.subject)
        val metadata = request.metadata!!
        assertEquals("118", metadata.getValue("post_id").jsonPrimitive.content)
        assertEquals("501", metadata.getValue("reply_id").jsonPrimitive.content)
        assertEquals("u2", metadata.getValue("reply_author").jsonPrimitive.content)
        assertEquals("Ответ", metadata.getValue("reply_text_preview").jsonPrimitive.content)
        assertEquals("feed_post", metadata.getValue("screen").jsonPrimitive.content)
        assertEquals(setOf("post_id", "reply_id", "reply_author", "reply_text_preview", "screen"), metadata.keys)
    }

    @Test
    fun `a preview is five hundred characters, counted as people count them`() {
        val long = "а".repeat(600)
        val preview = feedPostReportRequest(post(long), "x").metadata!!.getValue("post_text_preview").jsonPrimitive.content
        assertEquals(500, preview.length)

        val emoji = "а".repeat(499) + "🔥" + "хвост"
        val cut = feedReplyReportRequest(1, reply(emoji), "x").metadata!!.getValue("reply_text_preview").jsonPrimitive.content
        assertEquals(499 + 2, cut.length)
        assertEquals("🔥", cut.takeLast(2))
        assertFalse(cut.contains("хвост"))
    }
}
