package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.RateLimitNotice
import org.bonchhub.community.core.ratelimit.RateLimitPresentation
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedException
import org.bonchhub.community.feature.feed.domain.FeedPollDuration
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.feedAuthor
import org.bonchhub.community.feature.feed.domain.feedPage
import org.bonchhub.community.feature.feed.domain.feedPost
import org.bonchhub.community.feature.feed.domain.feedReply
import org.bonchhub.community.feature.feed.domain.repliesPage
import org.bonchhub.community.feature.feed.domain.topReply
import org.bonchhub.community.feature.wall.domain.PostMediaKind
import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FeedWriterTest {
    private val scope = FeedScope.FOR_YOU
    private val clock = FakeClock()

    private fun TestScope.rig(): FeedRig = FeedRig(backgroundScope, VIEWER_A, clock).also { runCurrent() }

    private fun FeedRig.loaded(vararg posts: FeedPost) {
        store.applyFirstPage(
            scope,
            feedPage(posts.map { it.id }).copy(items = posts.toList()),
            FeedRefresh.SOFT,
            store.generation,
        )
    }

    private fun FeedRig.ids() = store.state.value.scope(scope).postIds

    private fun draft(body: String = "Текст", media: List<PostMediaRef> = emptyList()) = FeedPostDraft(
        body = body,
        media = media,
        pollOptions = null,
        pollDuration = FeedPollDuration.DAY,
        lesson = null,
        audience = FeedAudience.EVERYONE,
        replyPolicy = FeedReplyPolicy.EVERYONE,
        clientPostId = "key",
    )

    private suspend fun FeedRig.nextNotice(): FeedNotice? = withTimeoutOrNull(1) { notices.notices.first() }

    @Test
    fun `a hide leaves at once, with an offer to undo`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))

        rig.writer.hide(rig.store.state.value.posts.getValue(1))

        assertEquals("before any request", listOf(2L), rig.ids())
        assertTrue(rig.remote.log.isEmpty())
        val notice = rig.nextNotice()
        assertTrue(notice is FeedNotice.Hidden)
        runCurrent()
        assertEquals(listOf("hidden 1 true"), rig.remote.requests("hidden"))
    }

    @Test
    fun `hide then undo in flight sends PUT then DELETE, in that order, one at a time`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        val put = CompletableDeferred<Unit>()
        rig.remote.onHidden = { _, hidden -> if (hidden) put.await() }

        rig.writer.hide(feedPost(1))
        runCurrent()
        rig.writer.unhide(1)
        runCurrent()

        assertEquals("the undo waits for the request in flight", listOf("hidden 1 true"), rig.remote.requests("hidden"))
        assertEquals("but the row is back at once", listOf(1L, 2L), rig.ids())

        put.complete(Unit)
        runCurrent()

        assertEquals(listOf("hidden 1 true", "hidden 1 false"), rig.remote.requests("hidden"))
    }

    @Test
    fun `undo before the first request sends nothing`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))

        rig.writer.hide(feedPost(1))
        rig.writer.unhide(1)
        runCurrent()

        assertTrue(rig.remote.requests("hidden").isEmpty())
        assertEquals(listOf(1L), rig.ids())
    }

    @Test
    fun `the notice's undo brings the row back`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        rig.writer.hide(feedPost(1))
        runCurrent()

        (rig.nextNotice() as FeedNotice.Hidden).undo()
        runCurrent()

        assertEquals(listOf(1L, 2L), rig.ids())
        assertEquals(listOf("hidden 1 true", "hidden 1 false"), rig.remote.requests("hidden"))
    }

    @Test
    fun `hide, undo, hide while the request flies leaves it hidden with one request`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        val put = CompletableDeferred<Unit>()
        rig.remote.onHidden = { _, _ -> put.await() }

        rig.writer.hide(feedPost(1))
        runCurrent()
        rig.writer.unhide(1)
        rig.writer.hide(feedPost(1))
        assertEquals(listOf(2L), rig.ids())
        put.complete(Unit)
        runCurrent()

        assertEquals(listOf("hidden 1 true"), rig.remote.requests("hidden"))
    }

    @Test
    fun `a failed hide restores the post at its index and posts Failed`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2), feedPost(3))
        rig.remote.onHidden = { _, _ -> throw IOException() }
        rig.writer.hide(feedPost(2))
        rig.nextNotice()

        runCurrent()

        assertEquals(listOf(1L, 2L, 3L), rig.ids())
        assertTrue(rig.nextNotice() is FeedNotice.Failed)
    }

    @Test
    fun `only the last wish rolls back`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        val put = CompletableDeferred<Unit>()
        rig.remote.onHidden = { _, _ -> put.await() }
        rig.writer.hide(feedPost(1))
        rig.nextNotice()
        runCurrent()

        rig.writer.unhide(1)
        put.completeExceptionally(IOException())
        runCurrent()

        assertEquals("a hide already undone is not a failure: the row stays", listOf(1L, 2L), rig.ids())
        assertNull(rig.nextNotice())
        assertEquals(listOf("hidden 1 true"), rig.remote.requests("hidden"))
    }

    @Test
    fun `an undo that failed after the student hid it again is no failure either`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        rig.writer.hide(feedPost(1))
        rig.nextNotice()
        runCurrent()
        val delete = CompletableDeferred<Unit>()
        rig.remote.onHidden = { _, _ -> delete.await() }
        rig.writer.unhide(1)
        runCurrent()
        rig.writer.hide(feedPost(1))
        rig.nextNotice()

        delete.completeExceptionally(IOException())
        runCurrent()

        assertEquals(listOf(2L), rig.ids())
        assertNull(rig.nextNotice())
        assertEquals(listOf("hidden 1 true", "hidden 1 false"), rig.remote.requests("hidden"))
    }

    @Test
    fun `a failed undo takes the post off again and says so`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        rig.writer.hide(feedPost(1))
        rig.nextNotice()
        runCurrent()
        rig.remote.onHidden = { _, _ -> throw IOException() }

        rig.writer.unhide(1)
        assertEquals(listOf(1L, 2L), rig.ids())
        runCurrent()

        assertEquals(listOf(2L), rig.ids())
        assertTrue(rig.nextNotice() is FeedNotice.Failed)
    }

    @Test
    fun `a hide answered 404 marks it gone and restores nothing`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        rig.remote.onHidden = { _, _ -> throw ApiException(404, "post_not_found", "Нет такой.") }
        rig.writer.hide(feedPost(1))
        rig.nextNotice()

        runCurrent()

        assertEquals(listOf(2L), rig.ids())
        assertTrue(1L in rig.store.state.value.gone)
        assertNull("nothing to tell", rig.nextNotice())
    }

    @Test
    fun `a failure the rate-limit sheet has explained posts nothing`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        rig.remote.onHidden = { _, _ ->
            throw ApiException(
                statusCode = 429,
                rateLimit = RateLimitNotice("feed:write", null, null, null, RateLimitPresentation.ALERT),
            )
        }
        rig.writer.hide(feedPost(1))
        rig.nextNotice()

        runCurrent()

        assertEquals("still rolled back", listOf(1L), rig.ids())
        assertNull(rig.nextNotice())
    }

    @Test
    fun `a settled undo clears the throttle so the next first page brings the post back at once`() = runTest {
        val rig = rig()
        rig.remote.onPage = { _, _, _ -> pageDto(listOf(1)) }
        rig.sync.refresh(scope, FeedRefresh.SOFT)
        assertEquals(1, rig.remote.requests("page").size)
        rig.writer.hide(rig.store.state.value.posts.getValue(1))
        runCurrent()

        rig.writer.unhide(1)
        runCurrent()
        rig.sync.refresh(scope, FeedRefresh.SOFT)

        assertEquals(2, rig.remote.requests("page").size)
    }

    @Test
    fun `an undo after the settled hide restores from what was kept`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2), feedPost(3))
        rig.writer.hide(feedPost(2))
        runCurrent()
        assertEquals(listOf(1L, 3L), rig.ids())

        rig.writer.unhide(2)

        assertEquals(listOf(1L, 2L, 3L), rig.ids())
    }

    @Test
    fun `a post deleted meanwhile stays deleted through «Вернуть»`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        rig.writer.hide(feedPost(1))
        runCurrent()
        rig.store.forgetPost(1)

        rig.writer.unhide(1)
        runCurrent()

        assertEquals(listOf(2L), rig.ids())
        assertNull(rig.store.state.value.posts[1])
    }

    @Test
    fun `a mute takes their posts and wall rows, and its undo returns them`() = runTest {
        val rig = rig()
        val bad = feedAuthor("bad")
        rig.loaded(feedPost(1, author = bad), feedPost(2), feedPost(3, author = bad))
        rig.remote.onWalls = { _, _ ->
            FeedWallPageDto(items = listOf(wallItem(100, authorId = "bad"), wallItem(101, authorId = "other")))
        }
        rig.store.applyFirstWallPage(rig.repository.walls(null), 0)

        rig.writer.mute("bad", "Плохой")

        assertEquals(listOf(2L), rig.ids())
        assertEquals(listOf(101L), rig.store.state.value.walls.postIds)
        val notice = rig.nextNotice() as FeedNotice.Muted
        assertEquals("Плохой", notice.name)
        runCurrent()
        assertEquals(listOf("muted bad true"), rig.remote.requests("muted"))

        notice.undo()
        runCurrent()

        assertEquals(listOf(1L, 2L, 3L), rig.ids())
        assertEquals(listOf(100L, 101L), rig.store.state.value.walls.postIds)
        assertEquals(listOf("muted bad true", "muted bad false"), rig.remote.requests("muted"))
    }

    @Test
    fun `unmute with nothing kept is the DELETE alone`() = runTest {
        val rig = rig()

        rig.writer.unmute("bad")
        runCurrent()

        assertEquals(listOf("muted bad false"), rig.remote.requests("muted"))
    }

    @Test
    fun `the muted page awaits its DELETE and shows the failure itself`() = runTest {
        val rig = rig()
        rig.remote.onMuted = { _, _ -> throw IOException() }

        try {
            rig.writer.unmuteAwaiting("bad")
            fail("expected the failure")
        } catch (_: WallException.Unavailable) {
        }

        assertNull("not told twice", rig.nextNotice())
    }

    @Test
    fun `the muted page's success returns after the request`() = runTest {
        val rig = rig()
        val gate = CompletableDeferred<Unit>()
        rig.remote.onMuted = { _, _ -> gate.await() }
        var returned = false

        val restoring = launch {
            rig.writer.unmuteAwaiting("bad")
            returned = true
        }
        runCurrent()
        assertFalse(returned)

        gate.complete(Unit)
        restoring.join()

        assertTrue(returned)
        assertEquals(listOf("muted bad false"), rig.remote.requests("muted"))
    }

    @Test
    fun `a loop of the old generation touches nothing`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        val ofA = CompletableDeferred<Unit>()
        rig.remote.onHidden = { _, _ -> ofA.await() }
        rig.writer.hide(feedPost(1))
        rig.nextNotice()
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.loaded(feedPost(5))
        ofA.completeExceptionally(IOException())
        runCurrent()

        assertEquals(listOf(5L), rig.ids())
        assertNull("A's failure is nobody's now", rig.nextNotice())
    }

    @Test
    fun `an undo offered to the old viewer does nothing for the new one`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        rig.writer.hide(feedPost(1))
        val notice = rig.nextNotice() as FeedNotice.Hidden
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        notice.undo()
        runCurrent()

        assertTrue(rig.ids().isEmpty())
        assertEquals("no DELETE under B's token", listOf("hidden 1 true"), rig.remote.requests("hidden"))
    }

    @Test
    fun `a snapshot kept for the old viewer is ignored`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        rig.writer.hide(feedPost(1))
        rig.nextNotice()
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.loaded(feedPost(2))
        rig.writer.unhide(1)
        runCurrent()

        assertEquals(listOf(2L), rig.ids())
        assertNull(rig.store.state.value.posts[1])
    }

    @Test
    fun `the new viewer's hide of the same post is a loop of its own`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        val ofA = CompletableDeferred<Unit>()
        rig.remote.onHidden = { _, _ -> ofA.await() }
        rig.writer.hide(feedPost(1))
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.loaded(feedPost(1))
        rig.remote.onHidden = { _, _ -> }
        rig.writer.hide(feedPost(1))
        runCurrent()

        assertEquals(2, rig.remote.requests("hidden").size)
        assertTrue(rig.ids().isEmpty())
    }

    @Test
    fun `a delete removes the row before the request and forgets the post after`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        val gate = CompletableDeferred<Unit>()
        rig.remote.onDeletePost = { gate.await() }

        val deleting = launch { rig.writer.deletePost(1) }
        runCurrent()
        assertEquals(listOf(2L), rig.ids())
        assertNotNull(rig.store.state.value.posts[1])

        gate.complete(Unit)
        deleting.join()

        assertNull(rig.store.state.value.posts[1])
        assertTrue(1L in rig.store.state.value.gone)
    }

    @Test
    fun `a delete answered 404 is a success`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        rig.remote.onDeletePost = { throw ApiException(404, "post_not_found", "Нет такой.") }

        rig.writer.deletePost(1)

        assertTrue(rig.ids().isEmpty())
        assertTrue(1L in rig.store.state.value.gone)
    }

    @Test
    fun `a refused delete restores the post and rethrows`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1), feedPost(2))
        rig.remote.onDeletePost = { throw IOException() }

        try {
            rig.writer.deletePost(1)
            fail("expected the failure")
        } catch (_: WallException.Unavailable) {
        }

        assertEquals(listOf(1L, 2L), rig.ids())
        assertFalse(1L in rig.store.state.value.gone)
    }

    @Test
    fun `deleting a reply takes the server's count, and a refusal brings it back`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1, replyCount = 2, topReply = topReply(10)))
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10), feedReply(11))), rig.store.beginRepliesRequest(1), false)
        rig.remote.onDeleteReply = { FeedReplyDeletionDto(replyCount = 1) }

        rig.writer.deleteReply(1, 11)
        assertEquals(1, rig.store.state.value.posts.getValue(1).replyCount)
        assertEquals(listOf(10L), rig.store.state.value.threads.getValue(1).roots.map { it.id })

        rig.remote.onDeleteReply = { throw IOException() }
        try {
            rig.writer.deleteReply(1, 10)
            fail("expected the failure")
        } catch (_: WallException.Unavailable) {
        }
        assertEquals(10L, rig.store.state.value.posts.getValue(1).topReply?.reply?.id)
        assertEquals(listOf(10L), rig.store.state.value.threads.getValue(1).roots.map { it.id })
    }

    @Test
    fun `a sent reply appears after the answer and after the keyboard has left`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1, replyCount = 0))
        rig.store.applyRepliesFirstPage(repliesPage(emptyList(), replyCount = 0), rig.store.beginRepliesRequest(1), false)
        var key: String? = null
        rig.remote.onCreateReply = { _, request ->
            key = request.clientReplyId
            replyDto(30, clientReplyId = request.clientReplyId)
        }

        val sending = launch { rig.writer.sendReply(1, "Привет", replyToId = null) }
        runCurrent()
        assertEquals("sending", setOf(key), rig.store.state.value.threads.getValue(1).sending)
        assertTrue("not before the delay", rig.store.state.value.threads.getValue(1).roots.isEmpty())

        advanceTimeBy(451)
        sending.join()

        val thread = rig.store.state.value.threads.getValue(1)
        assertEquals(listOf(30L), thread.roots.map { it.id })
        assertTrue(thread.sending.isEmpty())
        assertEquals(1, rig.store.state.value.posts.getValue(1).replyCount)
    }

    @Test
    fun `each send is a new client id`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        val keys = ArrayList<String>()
        rig.remote.onCreateReply = { _, request ->
            keys += request.clientReplyId
            replyDto(30 + keys.size.toLong())
        }

        rig.writer.sendReply(1, "a", null)
        rig.writer.sendReply(1, "a", null)

        assertEquals(2, keys.distinct().size)
    }

    @Test
    fun `a failed send ends the sending mark and rethrows`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        rig.store.applyRepliesFirstPage(repliesPage(emptyList()), rig.store.beginRepliesRequest(1), false)
        rig.remote.onCreateReply = { _, _ -> throw IOException() }

        try {
            rig.writer.sendReply(1, "a", null)
            fail("expected the failure")
        } catch (_: WallException.Unavailable) {
        }

        assertTrue(rig.store.state.value.threads.getValue(1).sending.isEmpty())
    }

    @Test
    fun `a published post lands on top of what has been read`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))

        val post = rig.writer.publish(draft(), isRetry = false)

        assertEquals(listOf(post.id, 1L), rig.ids())
        assertTrue(rig.remote.requests("update").isEmpty())
    }

    @Test
    fun `a first attempt never earns a follow-up edit, whatever it answers`() = runTest {
        val rig = rig()
        rig.remote.onCreatePost = { postDto(500, body = "Другое") }

        rig.writer.publish(draft("Новый"), isRetry = false)

        assertTrue(rig.remote.requests("update").isEmpty())
    }

    @Test
    fun `a retry that returns the first attempt's text is followed by an edit`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        rig.remote.onCreatePost = {
            postDto(
                500,
                body = "Первый",
                capabilities = FeedCapabilitiesDto(isMine = true),
                editableUntil = clock.now.plusSeconds(60).toString(),
            )
        }

        val post = rig.writer.publish(draft("Второй"), isRetry = true)

        assertEquals(listOf("update 500 Второй"), rig.remote.requests("update"))
        assertEquals("Второй", post.body)
        assertEquals("Второй", rig.store.state.value.posts.getValue(500).body)
        assertEquals(listOf(500L, 1L), rig.ids())
    }

    @Test
    fun `a retry with the same text needs no edit`() = runTest {
        val rig = rig()
        rig.remote.onCreatePost = { postDto(500, body = "Текст") }

        rig.writer.publish(draft("Текст"), isRetry = true)

        assertTrue(rig.remote.requests("update").isEmpty())
    }

    @Test
    fun `a publish retry whose post is past its window throws AlreadyPublished with nothing PUT`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1))
        rig.remote.onCreatePost = {
            postDto(
                500,
                body = "Первый",
                capabilities = FeedCapabilitiesDto(isMine = true),
                editableUntil = Instant.parse("2020-01-01T00:00:00Z").toString(),
            )
        }

        try {
            rig.writer.publish(draft("Второй"), isRetry = true)
            fail("expected AlreadyPublished")
        } catch (_: FeedException.AlreadyPublished) {
        }

        assertTrue(rig.remote.requests("update").isEmpty())
        assertEquals("the post exists: it is shown", listOf(500L, 1L), rig.ids())
    }

    @Test
    fun `a window that closed on the server is AlreadyPublished too`() = runTest {
        val rig = rig()
        rig.remote.onCreatePost = {
            postDto(
                500,
                body = "Первый",
                capabilities = FeedCapabilitiesDto(isMine = true),
                editableUntil = clock.now.plusSeconds(60).toString(),
            )
        }
        rig.remote.onUpdatePost = { _, _ -> throw ApiException(409, "edit_window_closed", "Время вышло.") }

        try {
            rig.writer.publish(draft("Второй"), isRetry = true)
            fail("expected AlreadyPublished")
        } catch (_: FeedException.AlreadyPublished) {
        }

        assertNotNull(rig.store.state.value.posts[500])
    }

    @Test
    fun `a publish answered after a sign-out lands in nobody's feed`() = runTest {
        val rig = rig()
        val gate = CompletableDeferred<FeedPostDto>()
        rig.remote.onCreatePost = { gate.await() }
        val publishing = launch { rig.writer.publish(draft(), isRetry = false) }
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        gate.complete(postDto(500))
        publishing.join()

        assertTrue(rig.store.state.value.posts.isEmpty())
    }

    @Test
    fun `an edit replaces the post's copy and keeps the seen flag`() = runTest {
        val rig = rig()
        rig.loaded(feedPost(1, isSeen = true))

        val post = rig.writer.edit(1, "Новый", listOf(PostMediaRef(PostMediaKind.PHOTO, 7)))

        assertEquals("Новый", post.body)
        assertEquals("Новый", rig.store.state.value.posts.getValue(1).body)
        assertTrue(rig.store.state.value.posts.getValue(1).isSeen)
        assertEquals(listOf(1L), rig.ids())
    }

    @Test
    fun `a report shows its result`() = runTest {
        val rig = rig()

        rig.writer.reportPost(feedPost(1), "Спам")
        runCurrent()

        assertEquals("feed_post", rig.reportsRemote.sent.single().locationType)
        assertEquals(false, (rig.nextNotice() as FeedNotice.Reported).isReply)
    }

    @Test
    fun `a reply's report is a reply's thanks, and a failed report says so`() = runTest {
        val rig = rig()

        rig.writer.reportReply(1, feedReply(10), "Спам")
        runCurrent()
        assertEquals("feed_reply", rig.reportsRemote.sent.single().locationType)
        assertEquals(true, (rig.nextNotice() as FeedNotice.Reported).isReply)

        rig.reportsRemote.failure = IOException()
        rig.writer.reportPost(feedPost(1), "Спам")
        runCurrent()
        assertTrue(rig.nextNotice() is FeedNotice.Failed)
    }

    @Test
    fun `a wall post is reported as a wall post`() = runTest {
        val rig = rig()

        rig.writer.reportWall(org.bonchhub.community.feature.feed.domain.wallPost(1), "Спам")
        runCurrent()

        assertEquals("wall_post", rig.reportsRemote.sent.single().locationType)
    }
}
