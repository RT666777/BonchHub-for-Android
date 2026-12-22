package org.bonchhub.community.feature.feed.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMenusTest {
    private val now = Instant.parse("2026-10-30T12:00:00Z")
    private val none = FeedCapabilities.None
    private val others = feedAuthor("other")

    private fun menu(post: FeedPost, signedIn: Boolean = true, onPostScreen: Boolean = false) =
        feedPostMenu(post, signedIn, now, onPostScreen)

    @Test
    fun `a guest is offered a copy and no write`() {
        assertEquals(listOf(FeedPostAction.COPY), menu(feedPost(1, author = others), signedIn = false))
    }

    @Test
    fun `a guest with the right to reply sees reply first`() {
        val post = feedPost(1, author = others, capabilities = none.copy(canReply = true))
        assertEquals(listOf(FeedPostAction.REPLY, FeedPostAction.COPY), menu(post, signedIn = false))
    }

    @Test
    fun `a student on someone else's post can hide, mute and report`() {
        val post = feedPost(1, author = others, capabilities = none.copy(canReply = true))
        assertEquals(
            listOf(FeedPostAction.REPLY, FeedPostAction.COPY, FeedPostAction.NOT_INTERESTED, FeedPostAction.MUTE, FeedPostAction.REPORT),
            menu(post),
        )
    }

    @Test
    fun `the post screen's menu has neither not-interested nor mute`() {
        val post = feedPost(1, author = others)
        assertEquals(listOf(FeedPostAction.COPY, FeedPostAction.REPORT), menu(post, onPostScreen = true))
    }

    @Test
    fun `an author inside the window can edit and delete, and cannot report themselves`() {
        val mine = none.copy(isMine = true, canDelete = true, canReply = true)
        val post = feedPost(1, capabilities = mine, editableUntil = now.plusSeconds(60))
        assertEquals(
            listOf(FeedPostAction.REPLY, FeedPostAction.COPY, FeedPostAction.EDIT, FeedPostAction.DELETE),
            menu(post),
        )
    }

    @Test
    fun `a closed edit window offers no edit`() {
        val mine = none.copy(isMine = true, canDelete = true)
        val closed = feedPost(1, capabilities = mine, editableUntil = now.minusSeconds(1))
        assertFalse(FeedPostAction.EDIT in menu(closed))
        assertTrue(FeedPostAction.DELETE in menu(closed))
        assertFalse(FeedPostAction.EDIT in menu(feedPost(1, capabilities = mine, editableUntil = null)))
    }

    @Test
    fun `a moderator on someone else's post sees delete and report`() {
        val post = feedPost(1, author = others, capabilities = none.copy(isModerator = true, canDelete = true))
        val actions = menu(post)
        assertTrue(FeedPostAction.DELETE in actions)
        assertTrue(FeedPostAction.REPORT in actions)
    }

    @Test
    fun `a post with only photos has nothing to copy`() {
        assertFalse(FeedPostAction.COPY in menu(feedPost(1, author = others, body = "")))
    }

    private val postThatReplies = feedPost(1, capabilities = none.copy(canReply = true))

    @Test
    fun `a reply of someone else offers reply, copy and report`() {
        val reply = feedReply(2, author = feedAuthor("a"))
        assertEquals(
            listOf(FeedReplyAction.REPLY, FeedReplyAction.COPY, FeedReplyAction.REPORT),
            feedReplyMenu(reply, postThatReplies, viewerId = "me"),
        )
    }

    @Test
    fun `one's own reply offers delete and no report`() {
        val reply = feedReply(2, author = feedAuthor("me"))
        assertEquals(
            listOf(FeedReplyAction.REPLY, FeedReplyAction.COPY, FeedReplyAction.DELETE),
            feedReplyMenu(reply, postThatReplies, viewerId = "me"),
        )
    }

    @Test
    fun `a guest on a reply sees copy only`() {
        val reply = feedReply(2, author = feedAuthor("a"))
        assertEquals(listOf(FeedReplyAction.COPY), feedReplyMenu(reply, feedPost(1), viewerId = null))
    }

    @Test
    fun `a tombstone offers nothing`() {
        val tombstone = feedReply(2, author = feedAuthor("a"), deleted = true)
        assertTrue(feedReplyMenu(tombstone, postThatReplies, viewerId = "me").isEmpty())
    }

    @Test
    fun `the owner of the post can delete any reply`() {
        val reply = feedReply(2, author = feedAuthor("a"))
        val owned = feedPost(1, capabilities = none.copy(isMine = true))
        assertTrue(FeedReplyAction.DELETE in feedReplyMenu(reply, owned, viewerId = "me"))
    }

    @Test
    fun `a wall post offers copy to everyone and mute and report to a student who is not its author`() {
        val post = wallPost(1, authorId = "a")
        assertEquals(listOf(FeedWallAction.COPY), feedWallMenu(post, viewerId = null))
        assertEquals(listOf(FeedWallAction.COPY, FeedWallAction.MUTE, FeedWallAction.REPORT), feedWallMenu(post, viewerId = "me"))
        assertEquals(listOf(FeedWallAction.COPY), feedWallMenu(post, viewerId = "a"))
        assertTrue(feedWallMenu(post.copy(body = "  "), viewerId = null).isEmpty())
    }

    @Test
    fun `a private author the viewer does not follow has no capsule, a followed one has`() {
        val private = feedAuthor("p", profileVisible = false)
        assertFalse(showsFollow(feedPost(1, author = private), viewerId = "me"))
        assertTrue(showsFollow(feedPost(1, author = private, capabilities = none.copy(followsAuthor = true)), viewerId = "me"))
    }

    @Test
    fun `the capsule is not shown on one's own post, and a guest sees it`() {
        assertFalse(showsFollow(feedPost(1, author = feedAuthor("me")), viewerId = "me"))
        assertFalse(showsFollow(feedPost(1, author = others, capabilities = none.copy(isMine = true)), viewerId = "me"))
        assertTrue(showsFollow(feedPost(1, author = others), viewerId = null))
    }
}
