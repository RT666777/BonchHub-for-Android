package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.WallDenial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPostRowsTest {
    private val replies = FeedCapabilities.None.copy(canReply = true)

    private fun rows(
        post: FeedPost = feedPost(1, capabilities = replies, replyCount = 3),
        thread: FeedReplyThread? = null,
        sort: FeedReplySort = FeedReplySort.TOP,
        expanded: Set<Long> = emptySet(),
        pinned: Set<Long> = emptySet(),
        failure: Exception? = null,
        blocked: Set<String> = emptySet(),
    ) = feedPostRows(post, thread, sort, expanded, pinned, failure, blocked)

    private fun keys(rows: List<FeedPostRow>) = rows.map { it.key }

    @Test
    fun `before the first page the replies are loading`() {
        val list = rows()
        assertEquals(listOf("hero", "replies-header", "replies-loading"), keys(list))
        assertEquals(FeedPostRow.Header(count = 3, showsSort = false), list[1])
    }

    @Test
    fun `a failed first page draws the retry note, not the spinner`() {
        val error = IllegalStateException("net")
        val list = rows(failure = error)
        assertEquals(FeedPostRow.Note(FeedPostNote.RepliesFailed(error)), list.last())
        assertFalse(list.contains(FeedPostRow.RepliesLoading))
    }

    @Test
    fun `an empty thread of a post that takes replies says so`() {
        val list = rows(thread = thread(emptyList()))
        assertEquals(FeedPostRow.Note(FeedPostNote.Empty), list.last())
    }

    @Test
    fun `an empty thread of a closed post carries the denial`() {
        val denial = WallDenial("followers_only", "Отвечать могут только подписчики.")
        val post = feedPost(1, capabilities = FeedCapabilities.None.copy(replyDenial = denial))
        val list = rows(post = post, thread = thread(emptyList()))
        assertEquals(FeedPostRow.Note(FeedPostNote.EmptyClosed("Отвечать могут только подписчики.", offersSignIn = false)), list.last())
    }

    @Test
    fun `a sign-in denial offers to sign in`() {
        val denial = WallDenial("sign_in", "Войдите, чтобы ответить.")
        val post = feedPost(1, capabilities = FeedCapabilities.None.copy(replyDenial = denial))
        val empty = rows(post = post, thread = thread(emptyList())).last()
        assertEquals(FeedPostRow.Note(FeedPostNote.EmptyClosed("Войдите, чтобы ответить.", offersSignIn = true)), empty)
        val closed = rows(post = post, thread = thread(listOf(feedReply(5)))).first { it is FeedPostRow.Note }
        assertEquals(FeedPostRow.Note(FeedPostNote.Closed("Войдите, чтобы ответить.", offersSignIn = true)), closed)
    }

    @Test
    fun `a closed post with replies has the note first, then the replies`() {
        val post = feedPost(1, capabilities = FeedCapabilities.None)
        val list = rows(post = post, thread = thread(listOf(feedReply(5))))
        assertEquals(listOf("hero", "replies-header", "replies-note", "reply-5"), keys(list))
        assertEquals(FeedPostRow.Note(FeedPostNote.Closed(null, offersSignIn = false)), list[2])
    }

    @Test
    fun `a post that takes replies has no note when there are some`() {
        val list = rows(thread = thread(listOf(feedReply(5))))
        assertEquals(listOf("hero", "replies-header", "reply-5"), keys(list))
    }

    @Test
    fun `the sort switch appears with a second root or a next page`() {
        assertFalse((rows(thread = thread(listOf(feedReply(5)))).first { it is FeedPostRow.Header } as FeedPostRow.Header).showsSort)
        assertTrue((rows(thread = thread(listOf(feedReply(5), feedReply(6)))).first { it is FeedPostRow.Header } as FeedPostRow.Header).showsSort)
        assertTrue((rows(thread = thread(listOf(feedReply(5)), nextOffset = 30)).first { it is FeedPostRow.Header } as FeedPostRow.Header).showsSort)
    }

    private val rootWithThree = feedReply(
        10,
        children = listOf(feedReply(11, rootId = 10), feedReply(12, rootId = 10), feedReply(13, rootId = 10)),
    )

    @Test
    fun `a collapsed thread shows two children and a toggle with the hidden count`() {
        val list = rows(thread = thread(listOf(rootWithThree)))
        assertEquals(listOf("hero", "replies-header", "reply-10", "reply-11", "reply-12", "toggle-10"), keys(list))
        assertEquals(FeedPostRow.Toggle(10, FeedThreadToggle.ShowMore(1)), list.last())
    }

    @Test
    fun `a pinned child shows in a collapsed thread`() {
        val list = rows(thread = thread(listOf(rootWithThree)), pinned = setOf(13L))
        assertEquals(listOf("hero", "replies-header", "reply-10", "reply-11", "reply-12", "reply-13"), keys(list))
    }

    @Test
    fun `an expanded thread offers to collapse`() {
        val list = rows(thread = thread(listOf(rootWithThree)), expanded = setOf(10L))
        assertEquals(FeedPostRow.Toggle(10, FeedThreadToggle.Collapse), list.last())
        assertEquals(3, list.count { it is FeedPostRow.Reply && it.nested })
    }

    @Test
    fun `children are marked nested and the post's author is marked`() {
        val author = feedAuthor("writer")
        val root = feedReply(10, author = feedAuthor("a"), children = listOf(feedReply(11, rootId = 10, author = author)))
        val list = rows(post = feedPost(1, author = author, capabilities = replies), thread = thread(listOf(root)))
        val replies = list.filterIsInstance<FeedPostRow.Reply>()
        assertEquals(listOf(false, true), replies.map { it.nested })
        assertEquals(listOf(false, true), replies.map { it.isAuthorOfPost })
    }

    @Test
    fun `a blocked author's root is hidden with its children`() {
        val bad = feedAuthor("bad")
        val blockedRoot = feedReply(10, author = bad, children = listOf(feedReply(11, rootId = 10)))
        val fine = feedReply(20)
        val list = rows(thread = thread(listOf(blockedRoot, fine)), blocked = setOf("bad"))
        assertEquals(listOf("hero", "replies-header", "reply-20"), keys(list))
    }

    @Test
    fun `a blocked child is hidden and the toggle counts the rest`() {
        val bad = feedAuthor("bad")
        val root = feedReply(
            10,
            children = listOf(
                feedReply(11, rootId = 10, author = bad),
                feedReply(12, rootId = 10),
                feedReply(13, rootId = 10),
                feedReply(14, rootId = 10),
            ),
        )
        val list = rows(thread = thread(listOf(root)), blocked = setOf("bad"))
        assertEquals(listOf("hero", "replies-header", "reply-10", "reply-12", "reply-13", "toggle-10"), keys(list))
        assertEquals(FeedThreadToggle.ShowMore(1), (list.last() as FeedPostRow.Toggle).toggle)
    }

    @Test
    fun `a page on its way ends the list with a spinner`() {
        val list = rows(thread = thread(listOf(feedReply(5))).copy(isLoadingMore = true))
        assertEquals(FeedPostRow.LoadingMore, list.last())
    }

    @Test
    fun `keys are stable and typed`() {
        assertEquals("reply-5", FeedPostRow.Reply(feedReply(5), nested = false, isAuthorOfPost = false).key)
        assertEquals("toggle-5", FeedPostRow.Toggle(5, FeedThreadToggle.Collapse).key)
        assertEquals("reply", FeedPostRow.Reply(feedReply(5), nested = false, isAuthorOfPost = false).contentType)
        assertEquals("reply-nested", FeedPostRow.Reply(feedReply(5), nested = true, isAuthorOfPost = false).contentType)
        val fixed = listOf(
            FeedPostRow.Hero, FeedPostRow.Header(0, false), FeedPostRow.RepliesLoading,
            FeedPostRow.Note(FeedPostNote.Empty), FeedPostRow.LoadingMore,
        )
        assertEquals(fixed.size, fixed.map { it.key }.toSet().size)
    }

    @Test
    fun `roots are drawn in the frozen order with fresh ones above`() {
        val loaded = thread(listOf(feedReply(1, likes = 1), feedReply(2, likes = 5), feedReply(3)), order = listOf(2, 1))
        val list = rows(thread = loaded)
        assertEquals(listOf("reply-3", "reply-2", "reply-1"), keys(list).filter { it.startsWith("reply-") })
    }
}
