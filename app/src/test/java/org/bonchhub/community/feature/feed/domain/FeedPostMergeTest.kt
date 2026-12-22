package org.bonchhub.community.feature.feed.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPostMergeTest {
    private val canReply = FeedCapabilities.None.copy(canReply = true)

    @Test
    fun `a new post is taken as it came`() {
        val incoming = feedPost(1)
        assertEquals(incoming, upsertingPost(null, incoming, takesReplyPreview = false))
    }

    @Test
    fun `the counters keep the preview the feed page chose`() {
        val existing = feedPost(1, topReply = topReply(5), isSeen = true)
        val counters = feedPost(1, topReply = topReply(6), isSeen = false)
        val merged = upsertingPost(existing, counters, takesReplyPreview = false)
        assertEquals(5L, merged.topReply?.reply?.id)
        assertTrue(merged.isSeen)
    }

    @Test
    fun `a preview with the same id takes the fresh copy`() {
        val existing = feedPost(1, topReply = FeedTopReply(feedReply(5), childCount = 1, reason = null))
        val counters = feedPost(1, topReply = FeedTopReply(feedReply(5), childCount = 4, reason = null))
        assertEquals(4, upsertingPost(existing, counters, takesReplyPreview = false).topReply?.childCount)
    }

    @Test
    fun `a counters read that recomputed no preview keeps the held one`() {
        val existing = feedPost(1, topReply = topReply(5))
        val merged = upsertingPost(existing, feedPost(1, topReply = null), takesReplyPreview = false)
        assertEquals(5L, merged.topReply?.reply?.id)
    }

    @Test
    fun `a feed page replaces the preview and the seen flag`() {
        val existing = feedPost(1, topReply = topReply(5), isSeen = false)
        val page = feedPost(1, topReply = topReply(6), isSeen = true)
        val merged = upsertingPost(existing, page, takesReplyPreview = true)
        assertEquals(6L, merged.topReply?.reply?.id)
        assertTrue(merged.isSeen)
    }

    @Test
    fun `the number of replies belongs to the thread when one is loaded`() {
        val existing = feedPost(1, replyCount = 7)
        val single = feedPost(1, replyCount = 9)
        assertEquals(7, upsertingPost(existing, single, takesReplyPreview = false, keepsReplyCount = true).replyCount)
        assertEquals(9, upsertingPost(existing, single, takesReplyPreview = false).replyCount)
    }

    @Test
    fun `an older read keeps the capabilities of the newer one`() {
        val existing = feedPost(1, capabilities = canReply, readAt = 5)
        val older = feedPost(1, capabilities = FeedCapabilities.None, readAt = 3, body = "новее по тексту")
        val merged = upsertingPost(existing, older, takesReplyPreview = true)
        assertTrue(merged.capabilities.canReply)
        assertEquals(5L, merged.readAt)
        assertEquals("новее по тексту", merged.body)
    }

    @Test
    fun `a newer read brings its capabilities`() {
        val existing = feedPost(1, capabilities = canReply, readAt = 5)
        val newer = feedPost(1, capabilities = FeedCapabilities.None, readAt = 6)
        val merged = upsertingPost(existing, newer, takesReplyPreview = true)
        assertFalse(merged.capabilities.canReply)
        assertEquals(6L, merged.readAt)
    }

    @Test
    fun `a slow replies page begun before a follow's re-read leaves can-reply as the re-read set it`() {
        val post = feedPost(1, capabilities = canReply, readAt = 5, replyCount = 2)
        val slow = repliesPage(emptyList(), readAt = 3, capabilities = FeedCapabilities.None, replyCount = 8)
        val merged = withRepliesCapabilities(post, slow)
        assertTrue(merged.capabilities.canReply)
        assertEquals(5L, merged.readAt)
        assertEquals(8, merged.replyCount)
    }

    @Test
    fun `a replies page asked after the read brings its capabilities`() {
        val post = feedPost(1, capabilities = FeedCapabilities.None, readAt = 5)
        val page = repliesPage(emptyList(), readAt = 7, capabilities = canReply)
        val merged = withRepliesCapabilities(post, page)
        assertTrue(merged.capabilities.canReply)
        assertEquals(7L, merged.readAt)
    }

    @Test
    fun `a frame leaves the capabilities, the preview and the reactions alone`() {
        val mine = FeedCapabilities.None.copy(isMine = true, canDelete = true)
        val current = feedPost(1, capabilities = mine, replyCount = 3, topReply = topReply(5), views = 10, body = "было")
        val frame = feedPost(1, capabilities = FeedCapabilities.None, replyCount = 0, topReply = null, views = 12, body = "стало")
        val merged = applyingFramePost(current, frame.copy(editedAt = Epoch, photos = listOf(photo(1))))
        assertEquals("стало", merged.body)
        assertEquals(Epoch, merged.editedAt)
        assertEquals(1, merged.photos.size)
        assertEquals(mine, merged.capabilities)
        assertEquals(3, merged.replyCount)
        assertEquals(5L, merged.topReply?.reply?.id)
        assertEquals(current.reactions, merged.reactions)
    }

    @Test
    fun `views never decrease`() {
        val current = feedPost(1, views = 10)
        assertEquals(10, applyingFramePost(current, feedPost(1, views = 4)).views)
        assertEquals(15, applyingFramePost(current, feedPost(1, views = 15)).views)
    }

    private fun scope(vararg ids: Long) = FeedScopeState(order = KeysetOrder(ids.toList(), "c", true), didLoad = true)

    @Test
    fun `removal records where each id stood`() {
        val (after, positions) = scope(5, 4, 3, 2, 1).removing(setOf(4L, 2L))
        assertEquals(listOf(5L, 3, 1), after.postIds)
        assertEquals(listOf(4L to 1, 2L to 3), positions)
    }

    @Test
    fun `hide then restore puts the post back at its index after another page was appended`() {
        val (hidden, positions) = scope(5, 4, 3, 2, 1).removing(setOf(3L))
        val paged = hidden.copy(order = hidden.order.copy(ids = hidden.postIds + listOf(0L)))
        val restored = paged.restoring(positions, gone = emptySet())
        assertEquals(listOf(5L, 4, 3, 2, 1, 0), restored.postIds)
    }

    @Test
    fun `several removed ids come back in their places`() {
        val (hidden, positions) = scope(5, 4, 3, 2, 1).removing(setOf(5L, 3L))
        val restored = hidden.restoring(positions, gone = emptySet())
        assertEquals(listOf(5L, 4, 3, 2, 1), restored.postIds)
    }

    @Test
    fun `restore of an id that came back with a refresh does not duplicate`() {
        val (hidden, positions) = scope(5, 4, 3).removing(setOf(4L))
        val refreshed = hidden.copy(order = hidden.order.copy(ids = listOf(6L, 5, 4, 3)))
        val restored = refreshed.restoring(positions, gone = emptySet())
        assertEquals(listOf(6L, 5, 4, 3), restored.postIds)
    }

    @Test
    fun `hide, delete, restore leaves the post absent`() {
        val (hidden, positions) = scope(5, 4, 3).removing(setOf(4L))
        val restored = hidden.restoring(positions, gone = setOf(4L))
        assertEquals(listOf(5L, 3), restored.postIds)
    }

    @Test
    fun `an index past the end of a shorter list goes to the end`() {
        val (hidden, positions) = scope(5, 4, 3).removing(setOf(3L))
        val shorter = hidden.removingIds(setOf(5L))
        assertEquals(listOf(4L, 3), shorter.restoring(positions, emptySet()).postIds)
    }

    @Test
    fun `wall rows come back in their places`() {
        val walls = FeedWallsState(order = KeysetOrder(listOf(9L, 8, 7)), didLoad = true)
        val (hidden, positions) = walls.removing(setOf(8L))
        assertEquals(listOf(9L, 7), hidden.postIds)
        assertEquals(listOf(8L to 1), positions)
        val restored = hidden.restoring(positions)
        assertEquals(listOf(9L, 8, 7), restored.postIds)
        assertNull(restored.order.gap)
    }
}
