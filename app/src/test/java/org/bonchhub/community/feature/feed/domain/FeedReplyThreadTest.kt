package org.bonchhub.community.feature.feed.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedReplyThreadTest {
    private fun ids(replies: List<FeedReply>) = replies.map { it.id }

    @Test
    fun `under TOP a tie keeps the older above`() {
        val roots = listOf(feedReply(1, likes = 2), feedReply(2, likes = 2), feedReply(3, likes = 5))
        assertEquals(listOf(3L, 1, 2), ids(sortedRoots(roots, FeedReplySort.TOP)))
    }

    @Test
    fun `RECENT is newest first`() {
        val roots = listOf(feedReply(1), feedReply(2), feedReply(3))
        assertEquals(listOf(3L, 2, 1), ids(sortedRoots(roots, FeedReplySort.RECENT)))
    }

    @Test
    fun `fresh roots stand above the frozen order, newest first`() {
        val roots = listOf(feedReply(1, likes = 1), feedReply(2, likes = 9), feedReply(3), feedReply(4))
        val frozen = thread(roots, order = listOf(1, 2))
        assertEquals(listOf(4L, 3, 1, 2), ids(orderedRoots(frozen, FeedReplySort.TOP)))
    }

    @Test
    fun `a reaction does not move a root`() {
        val loaded = listOf(feedReply(1, likes = 3), feedReply(2, likes = 2))
        val frozen = thread(loaded)
        val reacted = frozen.copy(roots = listOf(feedReply(1, likes = 3), feedReply(2, likes = 40)))
        assertEquals(listOf(1L, 2), ids(orderedRoots(reacted, FeedReplySort.TOP)))
    }

    @Test
    fun `another sort than the loaded one is sorted on the spot`() {
        val roots = listOf(feedReply(1, likes = 9), feedReply(2), feedReply(3))
        assertEquals(listOf(3L, 2, 1), ids(orderedRoots(thread(roots), FeedReplySort.RECENT)))
    }

    @Test
    fun `a root the order lists but the thread lacks is skipped`() {
        val partial = thread(listOf(feedReply(1)), order = listOf(5, 1))
        assertEquals(listOf(1L), ids(orderedRoots(partial, FeedReplySort.TOP)))
    }

    private val threeChildren = feedReply(
        10,
        children = listOf(feedReply(11, rootId = 10), feedReply(12, rootId = 10), feedReply(13, rootId = 10)),
    )

    @Test
    fun `a collapsed root shows two children and a pinned one`() {
        assertEquals(listOf(11L, 12), ids(visibleChildren(threeChildren, expanded = false, pinned = emptySet())))
        assertEquals(listOf(11L, 12, 13), ids(visibleChildren(threeChildren, expanded = false, pinned = setOf(13L))))
        assertEquals(listOf(11L, 12, 13), ids(visibleChildren(threeChildren, expanded = true, pinned = emptySet())))
    }

    @Test
    fun `the toggle counts what is hidden and offers to collapse once expanded`() {
        assertEquals(FeedThreadToggle.ShowMore(1), threadToggle(threeChildren, false, emptySet()))
        assertNull(threadToggle(threeChildren, false, setOf(13L)))
        assertEquals(FeedThreadToggle.Collapse, threadToggle(threeChildren, true, emptySet()))
        val two = feedReply(20, children = listOf(feedReply(21, rootId = 20), feedReply(22, rootId = 20)))
        assertNull(threadToggle(two, true, emptySet()))
        assertNull(threadToggle(two, false, emptySet()))
    }

    @Test
    fun `a sent reply is one row and the server's count in either arrival order`() {
        val reply = feedReply(9, clientReplyId = "c9")
        val start = thread(listOf(feedReply(1)))

        val (afterAnswer, countA) = start.inserting(reply, replyCount = null, currentCount = 1)
        val (afterFrame, countB) = afterAnswer.inserting(reply, replyCount = 2, currentCount = countA)
        assertEquals(listOf(1L, 9), ids(afterFrame.roots))
        assertEquals(2, countB)

        val (frameFirst, countC) = start.inserting(reply, replyCount = 2, currentCount = 1)
        val (answerLast, countD) = frameFirst.inserting(reply, replyCount = null, currentCount = countC)
        assertEquals(listOf(1L, 9), ids(answerLast.roots))
        assertEquals(2, countD)
    }

    @Test
    fun `a new reply without a count adds one, a known one does not`() {
        val start = thread(listOf(feedReply(1)))
        assertEquals(5, start.inserting(feedReply(2), null, currentCount = 4).second)
        assertEquals(4, start.inserting(feedReply(1), null, currentCount = 4).second)
    }

    @Test
    fun `a child is appended to its root`() {
        val start = thread(listOf(feedReply(1)))
        val (after, count) = start.inserting(feedReply(5, rootId = 1), replyCount = null, currentCount = 1)
        assertEquals(listOf(5L), ids(after.roots.single().children))
        assertEquals(2, count)
    }

    @Test
    fun `a child of a root on a page not loaded only updates the count`() {
        val start = thread(listOf(feedReply(1)))
        val (after, count) = start.inserting(feedReply(5, rootId = 99), replyCount = 7, currentCount = 3)
        assertEquals(start, after)
        assertEquals(7, count)
        assertEquals(3, start.inserting(feedReply(5, rootId = 99), replyCount = null, currentCount = 3).second)
    }

    private val withChildren = thread(
        listOf(
            feedReply(1),
            feedReply(2, children = listOf(feedReply(21, rootId = 2), feedReply(22, rootId = 2), feedReply(23, rootId = 2))),
            feedReply(3),
        ),
    )

    @Test
    fun `removing a root removes its children with it`() {
        val (after, removal) = withChildren.removing(2)!!
        assertEquals(listOf(1L, 3), ids(after.roots))
        assertEquals(setOf(2L, 21, 22, 23), removal.removedIds)
        assertEquals(1, removal.rootIndex)
    }

    @Test
    fun `removing a child takes it alone`() {
        val (after, removal) = withChildren.removing(22)!!
        assertEquals(listOf(21L, 23), ids(after.roots[1].children))
        assertEquals(setOf(22L), removal.removedIds)
        assertEquals(2L, removal.parentId)
        assertEquals(1, removal.childIndex)
    }

    @Test
    fun `removing what the thread does not hold is nothing`() {
        assertNull(withChildren.removing(99))
    }

    @Test
    fun `restoring a child puts it back at its index and nothing else`() {
        val (after, removal) = withChildren.removing(22)!!
        val (grown, _) = after.inserting(feedReply(24, rootId = 2), null, 5)
        val restored = grown.restoringReply(removal)
        assertEquals(listOf(21L, 22, 23, 24), ids(restored.roots[1].children))
    }

    @Test
    fun `restoring a root puts it back with its children at its place`() {
        val (after, removal) = withChildren.removing(2)!!
        val restored = after.restoringReply(removal)
        assertEquals(listOf(1L, 2, 3), ids(restored.roots))
        assertEquals(3, restored.roots[1].children.size)
    }

    @Test
    fun `a restore of what is already there is nothing`() {
        val (after, removal) = withChildren.removing(2)!!
        val restored = after.restoringReply(removal)
        assertEquals(restored, restored.restoringReply(removal))
    }

    @Test
    fun `the removal can carry the preview the store cleared and give it back`() {
        val (_, removal) = withChildren.removing(2)!!
        val preview = topReply(21)
        val carrying = removal.copy(preview = preview)
        assertTrue(preview.reply.id in carrying.removedIds)
        assertEquals(preview, carrying.preview)
    }

    @Test
    fun `the first page replaces the roots and the order but keeps what is being sent`() {
        val old = thread(listOf(feedReply(1)), nextOffset = 30).copy(sending = setOf("c1"), token = 4)
        val page = repliesPage(listOf(feedReply(5), feedReply(4)), sort = FeedReplySort.RECENT, nextOffset = 30)
        val loaded = old.withFirstPage(page)
        assertEquals(listOf(5L, 4), ids(loaded.roots))
        assertEquals(listOf(5L, 4), loaded.order)
        assertEquals(FeedReplySort.RECENT, loaded.sort)
        assertEquals(30, loaded.nextOffset)
        assertEquals(setOf("c1"), loaded.sending)
        assertEquals(4L, loaded.token)
    }

    @Test
    fun `a refreshed first page keeps the roots paged in below it`() {
        val paged = thread(listOf(feedReply(1), feedReply(2), feedReply(3)), nextOffset = 60)
        val page = repliesPage(listOf(feedReply(1, likes = 7), feedReply(4)), nextOffset = 30)
        val refreshed = paged.withRefreshedFirstPage(page)
        assertEquals(listOf(1L, 2, 3, 4), ids(refreshed.roots))
        assertEquals(7, refreshed.roots[0].reactionsTotal)
        assertEquals(listOf(1L, 4, 2, 3), refreshed.order)
        assertEquals(60, refreshed.nextOffset)
    }

    @Test
    fun `a refreshed first page of an empty thread takes the page's offset`() {
        val empty = thread(emptyList(), nextOffset = null)
        val refreshed = empty.withRefreshedFirstPage(repliesPage(listOf(feedReply(1)), nextOffset = 30))
        assertEquals(30, refreshed.nextOffset)
    }

    @Test
    fun `a refreshed first page of another sort starts the thread again`() {
        val paged = thread(listOf(feedReply(1), feedReply(2)), sort = FeedReplySort.TOP)
        val page = repliesPage(listOf(feedReply(9)), sort = FeedReplySort.RECENT)
        val refreshed = paged.withRefreshedFirstPage(page)
        assertEquals(listOf(9L), ids(refreshed.roots))
        assertEquals(FeedReplySort.RECENT, refreshed.sort)
    }

    @Test
    fun `an older page appends the roots not known and moves the offset`() {
        val loaded = thread(listOf(feedReply(1), feedReply(2)), nextOffset = 30).copy(isLoadingMore = true)
        val more = loaded.withMorePage(repliesPage(listOf(feedReply(2), feedReply(3)), nextOffset = null))
        assertEquals(listOf(1L, 2, 3), ids(more.roots))
        assertEquals(listOf(1L, 2, 3), more.order)
        assertNull(more.nextOffset)
        assertFalse(more.isLoadingMore)
    }

    @Test
    fun `a page of the old sort is ignored`() {
        val loaded = thread(listOf(feedReply(1)), sort = FeedReplySort.RECENT, nextOffset = 30)
        val stale = loaded.withMorePage(repliesPage(listOf(feedReply(5)), sort = FeedReplySort.TOP))
        assertEquals(loaded, stale)
    }

    @Test
    fun `an own frame is dropped by its client id while sending and admitted after`() {
        val reply = feedReply(9, clientReplyId = "c9")
        assertFalse(admitsCreatedFrame(reply, sending = setOf("c9"), blocked = emptySet()))
        assertTrue(admitsCreatedFrame(reply, sending = emptySet(), blocked = emptySet()))
        assertTrue(admitsCreatedFrame(reply, sending = setOf("other"), blocked = emptySet()))
        assertTrue(admitsCreatedFrame(feedReply(10), sending = setOf("c9"), blocked = emptySet()))
    }

    @Test
    fun `a blocked author's frame is dropped`() {
        val reply = feedReply(9, author = feedAuthor("bad"))
        assertFalse(admitsCreatedFrame(reply, emptySet(), blocked = setOf("bad")))
    }

    @Test
    fun `a reply can be deleted by its author, the post's owner or a moderator, never a tombstone`() {
        val reply = feedReply(1, author = feedAuthor("a"))
        val none = FeedCapabilities.None
        assertTrue(canDeleteReply(reply, "a", none))
        assertFalse(canDeleteReply(reply, "b", none))
        assertFalse(canDeleteReply(reply, null, none))
        assertTrue(canDeleteReply(reply, "b", none.copy(isMine = true)))
        assertTrue(canDeleteReply(reply, "b", none.copy(isModerator = true)))
        assertFalse(canDeleteReply(feedReply(1, author = feedAuthor("a"), deleted = true), "a", none))
    }

    @Test
    fun `a target the thread no longer holds reads as null`() {
        val target = feedReply(5)
        assertNull(liveReplyTarget(target, thread(listOf(feedReply(1)))))
    }

    @Test
    fun `a target that became a tombstone reads as null`() {
        val target = feedReply(5)
        val held = thread(listOf(feedReply(5, deleted = true)))
        assertNull(liveReplyTarget(target, held))
    }

    @Test
    fun `a target is the reply as the thread holds it now, in a root or a child`() {
        val target = feedReply(21, rootId = 2)
        val live = liveReplyTarget(target, withChildren)
        assertNotNull(live)
        assertEquals(21L, live!!.id)
        assertEquals(2L, liveReplyTarget(feedReply(2), withChildren)?.id)
    }

    @Test
    fun `with no thread loaded the target stands and with no target there is none`() {
        val target = feedReply(5)
        assertEquals(target, liveReplyTarget(target, null))
        assertNull(liveReplyTarget(null, withChildren))
    }
}
