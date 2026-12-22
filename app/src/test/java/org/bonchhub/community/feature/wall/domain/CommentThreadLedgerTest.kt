package org.bonchhub.community.feature.wall.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CommentThreadLedgerTest {
    private val t0 = Instant.parse("2026-09-24T09:00:00Z")

    private fun comment(
        id: Long?,
        at: Long,
        key: String? = null,
        mine: Boolean = false,
        pending: Boolean = false,
        reactions: ReactionSummary = ReactionSummary.None,
    ) = ThreadComment(
        serverId = id,
        postId = 1,
        clientCommentId = key,
        authorUserId = if (mine) "me" else "other",
        authorName = "Анна",
        authorAvatarUrl = null,
        body = "текст $id",
        createdAt = t0.plusSeconds(at),
        isDeleted = false,
        isMine = mine,
        isPending = pending,
        photo = null,
        reactions = reactions,
    )

    @Test
    fun `comments stand by time, and within a second by the server's order`() {
        val ledger = CommentThreadLedger()
        ledger.reset(CommentThreadPage(listOf(comment(3, 10), comment(1, 5), comment(2, 10)), null, false))
        assertEquals(listOf(1L, 2L, 3L), ledger.comments.map { it.serverId })
    }

    @Test
    fun `the confirmation replaces the pending row rather than adding a second`() {
        val ledger = CommentThreadLedger()
        ledger.upsert(comment(null, 0, key = "k", mine = true, pending = true))
        ledger.upsert(comment(9, 0, key = "k", mine = true))
        assertEquals(1, ledger.comments.size)
        assertEquals(9L, ledger.comments.single().serverId)
        assertFalse(ledger.comments.single().isPending)
    }

    @Test
    fun `one's own comment heard on the socket stays one's own`() {
        val ledger = CommentThreadLedger()
        ledger.upsert(comment(null, 0, key = "k", mine = true, pending = true))
        ledger.upsert(comment(9, 0, key = "k", mine = false))
        assertTrue(ledger.comments.single().isMine)
        assertTrue(ledger.containsConfirmed("c:k"))
    }

    @Test
    fun `a refused send is taken back, unless the socket already confirmed it`() {
        val ledger = CommentThreadLedger()
        ledger.upsert(comment(null, 0, key = "a", mine = true, pending = true))
        ledger.removeIfPending("c:a")
        assertTrue(ledger.comments.isEmpty())

        ledger.upsert(comment(null, 0, key = "b", mine = true, pending = true))
        ledger.upsert(comment(4, 0, key = "b"))
        ledger.removeIfPending("c:b")
        assertEquals(1, ledger.comments.size)
    }

    @Test
    fun `a deleted comment stays as a tombstone without its words, photo or reactions`() {
        val ledger = CommentThreadLedger()
        val reacted = ReactionSummary(listOf(ReactionCount("🔥", 2)), null, 3, isMineKnown = true)
        ledger.reset(CommentThreadPage(listOf(comment(1, 0, reactions = reacted)), null, false))
        ledger.markDeleted(1)
        val tombstone = ledger.comments.single()
        assertTrue(tombstone.isDeleted)
        assertEquals("", tombstone.body)
        assertTrue(tombstone.reactions.isEmpty)
    }

    @Test
    fun `a frame about a comment whose reaction is in flight is held until the answer`() {
        val ledger = CommentThreadLedger()
        ledger.reset(CommentThreadPage(listOf(comment(1, 0)), null, false))
        ledger.beginReaction(1, "🔥")
        ledger.applyBroadcastReactions(1, ReactionSummary(listOf(ReactionCount("🔥", 1)), null, 1, isMineKnown = false))
        assertEquals(listOf(ReactionCount("🔥", 1)), ledger.comments.single().reactions.counts)

        assertTrue(ledger.applyReactionResponse(1, ReactionSummary(listOf(ReactionCount("🔥", 1)), "🔥", 1, true)))
        assertNull(ledger.desiredReaction(1))
        assertEquals("🔥", ledger.comments.single().reactions.knownMine)
    }

    @Test
    fun `history above the window moves the cursor down and joins by identity`() {
        val ledger = CommentThreadLedger()
        ledger.reset(CommentThreadPage(listOf(comment(5, 50), comment(6, 60)), nextBeforeId = 5, hasMore = true))
        ledger.prependHistory(CommentThreadPage(listOf(comment(3, 30), comment(4, 40), comment(5, 50)), nextBeforeId = 3, hasMore = false))
        assertEquals(listOf(3L, 4L, 5L, 6L), ledger.comments.map { it.serverId })
        assertEquals(3L, ledger.nextHistoryBeforeId)
        assertFalse(ledger.hasMoreHistory)
        assertTrue(ledger.intersects(listOf(comment(6, 60))))
        assertFalse(ledger.intersects(listOf(comment(7, 70))))
    }
}
