package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.feature.feed.domain.FeedCapabilities
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.feed.domain.FeedPostEvent
import org.bonchhub.community.feature.feed.domain.FeedRefresh
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.FeedTopReply
import org.bonchhub.community.feature.feed.domain.feedAuthor
import org.bonchhub.community.feature.feed.domain.feedPage
import org.bonchhub.community.feature.feed.domain.feedPoll
import org.bonchhub.community.feature.feed.domain.feedPost
import org.bonchhub.community.feature.feed.domain.feedReply
import org.bonchhub.community.feature.feed.domain.reactions
import org.bonchhub.community.feature.feed.domain.repliesPage
import org.bonchhub.community.feature.feed.domain.topReply
import org.bonchhub.community.feature.wall.data.WallReactionDto
import org.bonchhub.community.feature.wall.data.WallReactionUpdateDto
import org.bonchhub.community.feature.wall.domain.ReactionCount
import org.bonchhub.community.feature.wall.domain.ReactionSummary
import org.bonchhub.community.feature.wall.domain.WallDenial
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FeedStoreTest {
    private val scope = FeedScope.FOR_YOU

    private fun TestScope.rig(viewer: String? = VIEWER_A): FeedRig =
        FeedRig(backgroundScope, viewer).also { runCurrent() }

    private fun FeedRig.loaded(vararg ids: Long, into: FeedScope = scope) {
        store.applyFirstPage(into, feedPage(ids.toList()), FeedRefresh.SOFT, store.generation)
    }

    private fun FeedRig.holding(post: FeedPost, into: FeedScope = scope) {
        store.applyFirstPage(
            into,
            feedPage(listOf(post.id)).copy(items = listOf(post)),
            FeedRefresh.SOFT,
            store.generation,
        )
    }

    private fun FeedRig.post(id: Long) = store.state.value.posts.getValue(id)

    private fun FeedRig.ids(of: FeedScope = scope) = store.state.value.scope(of).postIds

    @Test
    fun `a viewer change clears everything and bumps the generation`() = runTest {
        val rig = rig()
        rig.loaded(1, 2)
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10))), rig.store.beginRepliesRequest(1), keepPaged = false)
        rig.store.markGone(2)
        assertEquals(0L, rig.store.generation)

        rig.tokens.signIn(VIEWER_B)
        runCurrent()

        val state = rig.store.state.value
        assertEquals(1L, state.generation)
        assertTrue(state.posts.isEmpty())
        assertTrue(state.scopes.isEmpty())
        assertTrue(state.threads.isEmpty())
        assertTrue(state.gone.isEmpty())
    }

    @Test
    fun `the first answer about the viewer is not a change`() = runTest {
        val rig = FeedRig(backgroundScope, VIEWER_A)
        rig.loaded(1)
        runCurrent()

        assertEquals(0L, rig.store.generation)
        assertEquals(listOf(1L), rig.ids())
    }

    @Test
    fun `signing out is the same reset`() = runTest {
        val rig = rig()
        rig.loaded(1)

        rig.tokens.signIn(null)
        runCurrent()

        assertEquals(1L, rig.store.generation)
        assertTrue(rig.store.state.value.posts.isEmpty())
    }

    @Test
    fun `a page answered for the old generation is dropped`() = runTest {
        val rig = rig()
        val old = rig.store.generation
        rig.tokens.signIn(VIEWER_B)
        runCurrent()

        assertNull(rig.store.applyFirstPage(scope, feedPage(listOf(1)), FeedRefresh.SOFT, old))
        rig.store.applyCounters(listOf(1), listOf(feedPost(1)), old)
        rig.store.upsertPost(feedPost(2), old)
        rig.store.setFailure(scope, IOException(), old)
        rig.store.insertPublished(feedPost(3), old)

        val state = rig.store.state.value
        assertTrue(state.posts.isEmpty())
        assertTrue(state.scopes.isEmpty())
    }

    @Test
    fun `a page of the old generation is stale for load-more and walls too`() = runTest {
        val rig = rig()
        rig.store.applyFirstPage(scope, feedPage(listOf(1), session = "s", nextCursor = "s:20", hasMore = true), FeedRefresh.SOFT, 0)
        val epoch = rig.store.state.value.scope(scope).orderEpoch

        rig.tokens.signIn(VIEWER_B)
        runCurrent()

        assertEquals(MoreApplied.Stale, rig.store.applyMorePage(scope, feedPage(listOf(2)), epoch, "s:20", 0))
        assertTrue(rig.store.state.value.posts.isEmpty())
    }

    @Test
    fun `a first page reports who was on screen and the new order`() = runTest {
        val rig = rig()
        rig.loaded(1, 2)

        val applied = rig.store.applyFirstPage(scope, feedPage(listOf(3, 1)), FeedRefresh.SOFT, 0)

        assertEquals(setOf(1L, 2L), applied?.shownBefore)
        assertEquals(listOf(3L, 1L, 2L), applied?.newOrder)
    }

    @Test
    fun `publish into a loaded scope is deduped against a page that already has it`() = runTest {
        val rig = rig()
        rig.loaded(1, 2)
        rig.store.insertPublished(feedPost(9))
        assertEquals(listOf(9L, 1L, 2L), rig.ids())

        rig.store.applyFirstPage(scope, feedPage(listOf(9, 1, 2)), FeedRefresh.SOFT, 0)
        rig.store.insertPublished(feedPost(9))

        assertEquals(listOf(9L, 1L, 2L), rig.ids())
    }

    @Test
    fun `publish goes only into the scopes that have been read`() = runTest {
        val rig = rig()
        rig.loaded(1)

        rig.store.insertPublished(feedPost(9))

        assertEquals(listOf(9L, 1L), rig.ids())
        assertEquals(emptyList<Long>(), rig.ids(FeedScope.FOLLOWING))
        assertFalse(rig.store.state.value.scope(FeedScope.FOLLOWING).didLoad)
        assertNotNull(rig.store.state.value.posts[9])
    }

    @Test
    fun `counters remove missing ids from every scope but keep them in posts`() = runTest {
        val rig = rig()
        rig.loaded(1, 2, 3)
        rig.loaded(2, 4, into = FeedScope.FOLLOWING)

        rig.store.applyCounters(listOf(1, 2), listOf(feedPost(1, views = 7)), 0)

        assertEquals(listOf(1L, 3L), rig.ids())
        assertEquals(listOf(4L), rig.ids(FeedScope.FOLLOWING))
        assertEquals(7, rig.post(1).views)
        assertNotNull("an open post screen keeps working", rig.store.state.value.posts[2])
        assertFalse(2L in rig.store.state.value.gone)
    }

    @Test
    fun `counters keep the seen flag and the page's preview`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, isSeen = true, topReply = topReply(50)))

        rig.store.applyCounters(listOf(1), listOf(feedPost(1, isSeen = false, topReply = topReply(60))), 0)

        assertTrue(rig.post(1).isSeen)
        assertEquals(50L, rig.post(1).topReply?.reply?.id)
    }

    @Test
    fun `a load-more page for an older epoch is stale and changes nothing`() = runTest {
        val rig = rig()
        rig.store.applyFirstPage(scope, feedPage(listOf(1), session = "s", nextCursor = "s:20", hasMore = true), FeedRefresh.SOFT, 0)
        val before = rig.store.state.value.scope(scope)

        rig.store.applyFirstPage(scope, feedPage(listOf(2), session = "t", nextCursor = "t:20", hasMore = true), FeedRefresh.HARD, 0)
        val answer = rig.store.applyMorePage(scope, feedPage(listOf(8), session = "s"), before.orderEpoch, "s:20", 0)

        assertEquals(MoreApplied.Stale, answer)
        assertEquals(listOf(2L), rig.ids())
        assertEquals("t:20", rig.store.state.value.scope(scope).order.nextCursor)
        assertNull(rig.store.state.value.posts[8])
    }

    @Test
    fun `setLoadingMore lets only one of two callers through`() = runTest {
        val rig = rig()

        assertTrue(rig.store.setLoadingMore(scope, true, 0))
        assertFalse(rig.store.setLoadingMore(scope, true, 0))
        assertTrue(rig.store.setLoadingMore(scope, false, 0))
    }

    @Test
    fun `wall rows go to the wall store once and their extras here`() = runTest {
        val rig = rig()
        rig.store.applyFirstPage(scope, feedPage(listOf(1)), FeedRefresh.SOFT, 0)
        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(100, 101), nextBeforeId = 101, hasMore = true) }
        rig.store.applyFirstWallPage(rig.repository.walls(null), 0)

        val state = rig.store.state.value
        assertEquals(listOf(100L, 101L), state.walls.postIds)
        assertEquals(1L, state.walls.epoch)
        assertTrue(state.walls.didLoad)
        assertEquals("wall-owner", state.wallExtras[100]?.owner?.userId)
        assertNotNull(rig.wallPosts.post(100))
    }

    @Test
    fun `a walls page of another viewer is dropped`() = runTest {
        val rig = rig()
        rig.remote.onWalls = { _, _ -> wallPageDto(listOf(100)) }

        assertEquals(CommitResult.STALE, rig.store.applyFirstWallPage(rig.repository.walls(null), 7))
        assertFalse(rig.store.state.value.walls.didLoad)
    }

    @Test
    fun `a pull commits everything it read in one state`() = runTest {
        val rig = rig()
        rig.loaded(1, 2, 3)
        val commit = rig.store.commitPull(
            scope,
            feedPage(listOf(9, 1)),
            counterIds = listOf(2, 3),
            counters = listOf(feedPost(2, views = 5)),
            generation = 0,
        )

        assertEquals(CommitResult.CHANGED, commit)
        assertEquals(listOf(9L, 1L, 2L), rig.ids())
        assertEquals(5, rig.post(2).views)
    }

    @Test
    fun `a pull that moved nothing says so, and a stale one says that`() = runTest {
        val rig = rig()
        rig.loaded(1, 2)

        assertEquals(
            CommitResult.UNCHANGED,
            rig.store.commitPull(scope, feedPage(listOf(1, 2)), emptyList(), null, generation = 0),
        )
        assertEquals(
            CommitResult.STALE,
            rig.store.commitPull(scope, feedPage(listOf(9)), emptyList(), null, generation = 7),
        )
        assertEquals(listOf(1L, 2L), rig.ids())
    }

    @Test
    fun `a failed counters read in a pull removes nothing`() = runTest {
        val rig = rig()
        rig.loaded(1, 2)

        rig.store.commitPull(scope, feedPage(listOf(1)), listOf(2), counters = null, generation = 0)

        assertEquals(listOf(1L, 2L), rig.ids())
    }

    @Test
    fun `a reaction is drawn at once and settled by the answer`() = runTest {
        val rig = rig()
        rig.loaded(1)
        val gate = CompletableDeferred<WallReactionUpdateDto>()
        rig.remote.onReaction = { _, _ -> gate.await() }

        rig.store.toggleReaction(1, "❤️")
        assertEquals(listOf(ReactionCount("❤", 1)), rig.post(1).reactions.counts)
        assertEquals("❤", rig.post(1).reactions.mine)
        runCurrent()
        assertEquals("the wire carries the canonical form", listOf("reaction 1 ❤"), rig.remote.requests("reaction"))

        gate.complete(reactionAnswer("❤", version = 2, others = 2))
        runCurrent()

        assertEquals(2L, rig.post(1).reactions.version)
        assertEquals(2, rig.post(1).reactions.counts.size)
    }

    @Test
    fun `a reaction frame during a write is held and released`() = runTest {
        val rig = rig()
        rig.loaded(1)
        val gate = CompletableDeferred<WallReactionUpdateDto>()
        rig.remote.onReaction = { _, _ -> gate.await() }
        rig.store.toggleReaction(1, "👍")
        runCurrent()

        val frame = ReactionSummary(
            listOf(ReactionCount("👍", 1), ReactionCount("🔥", 4)),
            mine = null,
            version = 3,
            isMineKnown = false,
        )
        rig.store.apply(FeedPostEvent.Reactions(1, frame), emptySet())
        assertEquals("the frame may already contain the viewer's own: held", listOf(ReactionCount("👍", 1)), rig.post(1).reactions.counts)

        gate.complete(reactionAnswer("👍", version = 2))
        runCurrent()

        assertEquals(frame.counts, rig.post(1).reactions.counts)
        assertEquals("👍", rig.post(1).reactions.mine)
    }

    @Test
    fun `changing one's mind in flight sends the last wish, one request at a time`() = runTest {
        val rig = rig()
        rig.loaded(1)
        val gates = ArrayDeque(listOf(CompletableDeferred<WallReactionUpdateDto>(), CompletableDeferred()))
        rig.remote.onReaction = { _, _ -> gates.removeFirst().await() }
        val first = gates[0]
        val second = gates[1]

        rig.store.toggleReaction(1, "👍")
        runCurrent()
        rig.store.toggleReaction(1, "🔥")
        runCurrent()
        assertEquals(listOf("reaction 1 👍"), rig.remote.requests("reaction"))

        first.complete(reactionAnswer("👍", version = 2))
        runCurrent()
        assertEquals(listOf("reaction 1 👍", "reaction 1 🔥"), rig.remote.requests("reaction"))
        assertEquals("🔥", rig.post(1).reactions.mine)

        second.complete(reactionAnswer("🔥", version = 3))
        runCurrent()
        assertEquals("🔥", rig.post(1).reactions.mine)
        assertEquals(3L, rig.post(1).reactions.version)
    }

    @Test
    fun `a tap right after an answer settled starts a new request`() = runTest {
        val rig = rig()
        rig.loaded(1)

        rig.store.toggleReaction(1, "👍")
        runCurrent()
        rig.store.toggleReaction(1, "👍")
        runCurrent()

        assertEquals(listOf("reaction 1 👍", "reaction 1 null"), rig.remote.requests("reaction"))
        assertNull(rig.post(1).reactions.mine)
    }

    @Test
    fun `a refused reaction goes back and says nothing on screen`() = runTest {
        val rig = rig()
        rig.loaded(1)
        rig.remote.onReaction = { _, _ -> throw IOException() }

        rig.store.toggleReaction(1, "👍")
        runCurrent()

        assertTrue(rig.post(1).reactions.counts.isEmpty())
        assertNull(rig.post(1).reactions.mine)
        rig.store.toggleReaction(1, "🔥")
        runCurrent()
        assertEquals(2, rig.remote.requests("reaction").size)
    }

    @Test
    fun `a reaction loop of the old generation neither draws nor frees the slot of the new one`() = runTest {
        val rig = rig()
        rig.loaded(1)
        val ofA = CompletableDeferred<WallReactionUpdateDto>()
        val ofB = CompletableDeferred<WallReactionUpdateDto>()
        rig.remote.onReaction = { _, _ -> ofA.await() }
        rig.store.toggleReaction(1, "💩")
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.loaded(1)
        assertNull(rig.post(1).reactions.mine)
        rig.remote.onReaction = { _, _ -> ofB.await() }
        rig.store.toggleReaction(1, "👍")
        runCurrent()
        assertEquals("B has a slot of its own", 2, rig.remote.requests("reaction").size)

        ofA.complete(reactionAnswer("💩", version = 9))
        runCurrent()
        assertEquals("👍", rig.post(1).reactions.mine)
        assertTrue(rig.post(1).reactions.counts.none { it.emoji == "💩" })

        rig.store.toggleReaction(1, "🔥")
        runCurrent()
        assertEquals(2, rig.remote.requests("reaction").size)

        rig.remote.onReaction = { _, emoji -> reactionAnswer(emoji, version = 3) }
        ofB.complete(reactionAnswer("👍", version = 2))
        runCurrent()
        assertEquals(listOf("reaction 1 💩", "reaction 1 👍", "reaction 1 🔥"), rig.remote.requests("reaction"))
    }

    @Test
    fun `a failure of the old generation's loop does not touch the new state`() = runTest {
        val rig = rig()
        rig.loaded(1)
        val ofA = CompletableDeferred<WallReactionUpdateDto>()
        rig.remote.onReaction = { _, _ -> ofA.await() }
        rig.store.toggleReaction(1, "💩")
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.loaded(1)
        rig.remote.onReaction = { _, emoji -> reactionAnswer(emoji, version = 2) }
        rig.store.toggleReaction(1, "👍")

        ofA.completeExceptionally(IOException())
        runCurrent()

        assertEquals("👍", rig.post(1).reactions.mine)
    }

    @Test
    fun `a vote is drawn at once and a frame during it is held`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, poll = feedPoll(listOf(1, 1))))
        val gate = CompletableDeferred<FeedVoteAnswerDto>()
        rig.remote.onVote = { _, _ -> gate.await() }

        rig.store.vote(1, 2)
        assertEquals(2L, rig.post(1).poll?.myVote)
        assertEquals(2, rig.post(1).poll?.options?.get(1)?.votes)
        runCurrent()

        rig.store.apply(FeedPostEvent.Poll(1, feedPoll(listOf(5, 5))), emptySet())
        assertEquals("held", 1, rig.post(1).poll?.options?.get(0)?.votes)

        gate.complete(FeedVoteAnswerDto(poll = pollDto(myVote = 2, votes = listOf(1, 2))))
        runCurrent()
        assertEquals(2L, rig.post(1).poll?.myVote)
        assertEquals(2, rig.post(1).poll?.options?.get(1)?.votes)
    }

    @Test
    fun `a refused vote goes back, and a closed poll stays closed`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, poll = feedPoll(listOf(1, 1))))
        rig.remote.onVote = { _, _ ->
            throw org.bonchhub.community.core.network.ApiException(400, "poll_closed", "Опрос закрыт.")
        }

        rig.store.vote(1, 1)
        runCurrent()

        val poll = rig.post(1).poll!!
        assertNull(poll.myVote)
        assertEquals(1, poll.options[0].votes)
        assertTrue(poll.isClosedOnServer)
    }

    @Test
    fun `taking a vote back sends null`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, poll = feedPoll(listOf(1, 1), myVote = 1)))

        rig.store.retractVote(1)
        runCurrent()

        assertEquals(listOf("vote 1 null"), rig.remote.requests("vote"))
        assertNull(rig.post(1).poll?.myVote)
    }

    @Test
    fun `a vote loop of the old generation neither draws nor frees the slot of the new one`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, poll = feedPoll(listOf(1, 1))))
        val ofA = CompletableDeferred<FeedVoteAnswerDto>()
        val ofB = CompletableDeferred<FeedVoteAnswerDto>()
        rig.remote.onVote = { _, _ -> ofA.await() }
        rig.store.vote(1, 1)
        runCurrent()

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.holding(feedPost(1, poll = feedPoll(listOf(1, 1))))
        rig.remote.onVote = { _, _ -> ofB.await() }
        rig.store.vote(1, 2)
        runCurrent()
        assertEquals(2, rig.remote.requests("vote").size)

        ofA.complete(FeedVoteAnswerDto(poll = pollDto(myVote = 1, votes = listOf(9, 9))))
        runCurrent()
        assertEquals(2L, rig.post(1).poll?.myVote)
        assertEquals(1, rig.post(1).poll?.options?.get(0)?.votes)

        rig.store.retractVote(1)
        runCurrent()
        assertEquals("A's loop did not free B's slot", 2, rig.remote.requests("vote").size)
    }

    @Test
    fun `an updated frame keeps capabilities and the own reaction`() = runTest {
        val rig = rig()
        val rights = FeedCapabilities.None.copy(isMine = true, canReply = true, canDelete = true)
        rig.holding(
            feedPost(1, capabilities = rights, views = 10).copy(
                reactions = ReactionSummary(listOf(ReactionCount("👍", 1)), "👍", 1, isMineKnown = true),
            ),
        )

        val frame = feedPost(1, body = "Исправлено", views = 3, capabilities = FeedCapabilities.None).copy(
            reactions = ReactionSummary(listOf(ReactionCount("👍", 2)), null, 5, isMineKnown = false),
        )
        rig.store.apply(FeedPostEvent.Updated(1, frame), emptySet())

        val post = rig.post(1)
        assertEquals("Исправлено", post.body)
        assertEquals(rights, post.capabilities)
        assertEquals(10, post.views)
        assertEquals("👍", post.reactions.mine)
        assertEquals(2, post.reactions.counts.single().count)
    }

    @Test
    fun `an updated frame's poll keeps the own vote and never reopens`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, poll = feedPoll(listOf(1, 1), myVote = 2, closed = true)))

        rig.store.apply(FeedPostEvent.Updated(1, feedPost(1, poll = feedPoll(listOf(3, 3), closed = false))), emptySet())

        val poll = rig.post(1).poll!!
        assertEquals(2L, poll.myVote)
        assertTrue(poll.isClosedOnServer)
        assertEquals(3, poll.options[0].votes)
    }

    @Test
    fun `a deleted frame marks the post gone and takes it out of every scope`() = runTest {
        val rig = rig()
        rig.loaded(1, 2)
        rig.loaded(1, into = FeedScope.FOLLOWING)

        rig.store.apply(FeedPostEvent.Deleted(1), emptySet())

        assertEquals(listOf(2L), rig.ids())
        assertEquals(emptyList<Long>(), rig.ids(FeedScope.FOLLOWING))
        assertTrue(1L in rig.store.state.value.gone)
    }

    @Test
    fun `a frame for a post not held is ignored`() = runTest {
        val rig = rig()

        rig.store.apply(FeedPostEvent.Deleted(1), emptySet())
        rig.store.apply(FeedPostEvent.Reactions(1, reactions(3)), emptySet())

        assertTrue(rig.store.state.value.gone.isEmpty())
        assertTrue(rig.store.state.value.posts.isEmpty())
    }

    @Test
    fun `a reply frame with no thread loaded moves only the count`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, replyCount = 3))

        rig.store.apply(FeedPostEvent.ReplyCreated(1, feedReply(10), replyCount = 4), emptySet())
        assertEquals(4, rig.post(1).replyCount)
        assertNull(rig.store.state.value.threads[1])

        rig.store.apply(FeedPostEvent.ReplyCreated(1, feedReply(11), replyCount = null), emptySet())
        assertEquals("null leaves the count", 4, rig.post(1).replyCount)
    }

    @Test
    fun `a deleted reply frame with no thread clears the preview and moves the count`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, replyCount = 3, topReply = topReply(10)))

        rig.store.apply(FeedPostEvent.ReplyDeleted(1, 10, replyCount = 2), emptySet())

        assertNull(rig.post(1).topReply)
        assertEquals(2, rig.post(1).replyCount)
    }

    @Test
    fun `a created frame of a reply in flight is dropped, count included`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, replyCount = 1))
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10)), replyCount = 1), rig.store.beginRepliesRequest(1), false)
        rig.store.beginSending(1, "mine")

        rig.store.apply(FeedPostEvent.ReplyCreated(1, feedReply(20, clientReplyId = "mine"), replyCount = 2), emptySet())

        assertEquals(1, rig.post(1).replyCount)
        assertEquals(1, rig.store.state.value.threads.getValue(1).roots.size)
    }

    @Test
    fun `a frame of a reply in flight is dropped before the first page too`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, replyCount = 1))
        rig.store.beginSending(1, "mine")

        rig.store.apply(FeedPostEvent.ReplyCreated(1, feedReply(20, clientReplyId = "mine"), replyCount = 2), emptySet())

        assertEquals(1, rig.post(1).replyCount)
    }

    @Test
    fun `the same person's reply from another device is not dropped while one is sending here`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1))
        rig.store.applyRepliesFirstPage(repliesPage(emptyList(), replyCount = 0), rig.store.beginRepliesRequest(1), false)
        rig.store.beginSending(1, "here")

        rig.store.apply(FeedPostEvent.ReplyCreated(1, feedReply(21, clientReplyId = "there"), replyCount = 1), emptySet())

        assertEquals(listOf(21L), rig.store.state.value.threads.getValue(1).roots.map { it.id })
        assertEquals(1, rig.post(1).replyCount)
    }

    @Test
    fun `a late frame after the answer is inserted once and its count is taken`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, replyCount = 0))
        rig.store.applyRepliesFirstPage(repliesPage(emptyList(), replyCount = 0), rig.store.beginRepliesRequest(1), false)
        val sent = feedReply(30, clientReplyId = "mine")
        rig.store.beginSending(1, "mine")
        rig.store.insertSentReply(1, sent)
        rig.store.endSending(1, "mine")
        assertEquals(1, rig.post(1).replyCount)

        rig.store.apply(FeedPostEvent.ReplyCreated(1, sent, replyCount = 5), emptySet())

        assertEquals(1, rig.store.state.value.threads.getValue(1).roots.size)
        assertEquals(5, rig.post(1).replyCount)
    }

    @Test
    fun `a frame from a blocked author is dropped`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, replyCount = 0))
        rig.store.applyRepliesFirstPage(repliesPage(emptyList(), replyCount = 0), rig.store.beginRepliesRequest(1), false)

        val reply = feedReply(31, author = feedAuthor("bad"))
        rig.store.apply(FeedPostEvent.ReplyCreated(1, reply, replyCount = 1), setOf("bad"))

        assertTrue(rig.store.state.value.threads.getValue(1).roots.isEmpty())
        assertEquals(0, rig.post(1).replyCount)
    }

    @Test
    fun `an older read keeps the newer capabilities`() = runTest {
        val rig = rig()
        val granted = FeedCapabilities.None.copy(canReply = true)
        rig.store.upsertPost(feedPost(1, capabilities = granted, readAt = 10), 0)

        rig.store.upsertPost(feedPost(1, capabilities = FeedCapabilities.None, readAt = 5), 0)

        assertTrue(rig.post(1).capabilities.canReply)
    }

    @Test
    fun `a slow replies page keeps the newer capabilities`() = runTest {
        val rig = rig()
        val granted = FeedCapabilities.None.copy(canReply = true)
        rig.store.upsertPost(feedPost(1, capabilities = granted, readAt = 10), 0)
        val denied = FeedCapabilities.None.copy(replyDenial = WallDenial("followers", "Только подписчики"))

        rig.store.applyRepliesFirstPage(
            repliesPage(listOf(feedReply(10)), readAt = 5, capabilities = denied, replyCount = 1),
            rig.store.beginRepliesRequest(1),
            keepPaged = false,
        )

        assertTrue(rig.post(1).capabilities.canReply)
        assertEquals(1, rig.post(1).replyCount)
    }

    @Test
    fun `a newer replies request makes the older answer stale`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1))
        val older = rig.store.beginRepliesRequest(1)
        val newer = rig.store.beginRepliesRequest(1)

        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(20)), FeedReplySort.RECENT), newer, keepPaged = false)
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10)), FeedReplySort.TOP), older, keepPaged = false)

        val thread = rig.store.state.value.threads.getValue(1)
        assertEquals(FeedReplySort.RECENT, thread.sort)
        assertEquals(listOf(20L), thread.roots.map { it.id })
    }

    @Test
    fun `a replies answer of the last viewer matches no token of the next`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1))
        val old = rig.store.beginRepliesRequest(1)

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.holding(feedPost(1))
        rig.store.beginRepliesRequest(1)
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10))), old, keepPaged = false)

        assertNull(rig.store.state.value.threads[1])
    }

    @Test
    fun `a page of another sort is not appended`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, replyCount = 2))
        val token = rig.store.beginRepliesRequest(1)
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10)), FeedReplySort.TOP, nextOffset = 30), token, false)

        rig.store.applyRepliesMorePage(repliesPage(listOf(feedReply(20)), FeedReplySort.RECENT, replyCount = 9), token)

        assertEquals(listOf(10L), rig.store.state.value.threads.getValue(1).roots.map { it.id })
    }

    @Test
    fun `a re-read keeps what was paged in below it`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1))
        val token = rig.store.beginRepliesRequest(1)
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10)), nextOffset = 1), token, false)
        rig.store.applyRepliesMorePage(repliesPage(listOf(feedReply(11)), nextOffset = null), token)

        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10, likes = 2)), nextOffset = 1), rig.store.beginRepliesRequest(1), keepPaged = true)

        assertEquals(listOf(10L, 11L), rig.store.state.value.threads.getValue(1).roots.map { it.id })
    }

    @Test
    fun `removing a reply clears the preview and a rollback returns it`() = runTest {
        val rig = rig()
        val preview = FeedTopReply(feedReply(11, rootId = 10), childCount = 0, reason = null)
        rig.holding(feedPost(1, replyCount = 3, topReply = preview))
        rig.store.applyRepliesFirstPage(
            repliesPage(listOf(feedReply(10, children = listOf(feedReply(11, rootId = 10)))), replyCount = 3),
            rig.store.beginRepliesRequest(1),
            keepPaged = false,
        )

        val removal = rig.store.removeReply(1, 10)

        assertNull(rig.post(1).topReply)
        assertTrue(rig.store.state.value.threads.getValue(1).roots.isEmpty())
        assertEquals(setOf(10L, 11L), removal?.removedIds)

        rig.store.insertSentReply(1, feedReply(20))
        rig.store.restoreReply(removal!!)

        assertEquals(11L, rig.post(1).topReply?.reply?.id)
        assertEquals(setOf(10L, 20L), rig.store.state.value.threads.getValue(1).roots.map { it.id }.toSet())
    }

    @Test
    fun `removing a preview no thread holds takes it alone`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, topReply = topReply(11)))

        val removal = rig.store.removeReply(1, 11)
        assertNull(rig.post(1).topReply)

        rig.store.restoreReply(removal!!)
        assertEquals(11L, rig.post(1).topReply?.reply?.id)
    }

    @Test
    fun `a reply nobody holds removes nothing`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1))

        assertNull(rig.store.removeReply(1, 11))
    }

    @Test
    fun `a reply's reaction is drawn in the preview and the thread alike`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1, topReply = topReply(10)))
        rig.store.applyRepliesFirstPage(repliesPage(listOf(feedReply(10))), rig.store.beginRepliesRequest(1), false)
        val gate = CompletableDeferred<WallReactionUpdateDto>()
        rig.remote.onReplyReaction = { _, _ -> gate.await() }

        rig.store.toggleReplyReaction(10, "👍")

        assertEquals("👍", rig.post(1).topReply?.reply?.reactions?.mine)
        assertEquals("👍", rig.store.state.value.threads.getValue(1).roots.single().reactions.mine)
        runCurrent()

        gate.complete(
            WallReactionUpdateDto(listOf(WallReactionDto("👍", 3)), "👍", reactionsVersion = 7),
        )
        runCurrent()

        assertEquals(3, rig.post(1).topReply?.reply?.reactions?.counts?.single()?.count)
        assertEquals(3, rig.store.state.value.threads.getValue(1).roots.single().reactions.counts.single().count)
    }

    @Test
    fun `a reaction frame on a nested reply reaches it`() = runTest {
        val rig = rig()
        rig.holding(feedPost(1))
        rig.store.applyRepliesFirstPage(
            repliesPage(listOf(feedReply(10, children = listOf(feedReply(11, rootId = 10))))),
            rig.store.beginRepliesRequest(1),
            false,
        )

        rig.store.apply(FeedPostEvent.ReplyReactions(1, 11, reactions(4, version = 9)), emptySet())

        assertEquals(4, rig.store.state.value.threads.getValue(1).roots.single().children.single().reactions.counts.single().count)
    }

    @Test
    fun `restore skips a post gone meanwhile`() = runTest {
        val rig = rig()
        rig.loaded(1, 2, 3)

        val snapshot = rig.store.removePosts({ it.id == 2L })
        assertEquals(listOf(1L, 3L), rig.ids())
        rig.store.forgetPost(2)

        rig.store.restore(snapshot)

        assertEquals(listOf(1L, 3L), rig.ids())
        assertNull(rig.store.state.value.posts[2])
    }

    @Test
    fun `restore returns a post to its place, under what landed meanwhile`() = runTest {
        val rig = rig()
        rig.store.applyFirstPage(scope, feedPage(listOf(1, 2, 3), session = "s", nextCursor = "s:3", hasMore = true), FeedRefresh.SOFT, 0)
        val snapshot = rig.store.removePosts({ it.id == 2L })
        val state = rig.store.state.value.scope(scope)
        rig.store.applyMorePage(scope, feedPage(listOf(4), session = "s", nextCursor = "s:4", hasMore = true), state.orderEpoch, "s:3", 0)

        rig.store.restore(snapshot)

        assertEquals(listOf(1L, 2L, 3L, 4L), rig.ids())
        assertEquals("s:4", rig.store.state.value.scope(scope).order.nextCursor)
    }

    @Test
    fun `removal by author takes that author's wall rows too, not the wall owner's`() = runTest {
        val rig = rig()
        rig.remote.onWalls = { _, _ ->
            FeedWallPageDto(items = listOf(wallItem(100, authorId = "bad"), wallItem(101, authorId = "other", ownerId = "bad")))
        }
        rig.store.applyFirstPage(scope, feedPage(listOf(1)).copy(items = listOf(feedPost(1, author = feedAuthor("bad")))), FeedRefresh.SOFT, 0)
        rig.store.applyFirstWallPage(rig.repository.walls(null), 0)

        val snapshot = rig.store.removePosts({ it.author.userId == "bad" }, wallAuthor = "bad")

        assertEquals(emptyList<Long>(), rig.ids())
        assertEquals(listOf(101L), rig.store.state.value.walls.postIds)

        rig.store.restore(snapshot)
        assertEquals(listOf(1L), rig.ids())
        assertEquals(listOf(100L, 101L), rig.store.state.value.walls.postIds)
    }

    @Test
    fun `restore of the old generation is dropped`() = runTest {
        val rig = rig()
        rig.loaded(1)
        val snapshot = rig.store.removePosts({ it.id == 1L })

        rig.tokens.signIn(VIEWER_B)
        runCurrent()
        rig.store.restore(snapshot, generation = 0)

        assertTrue(rig.store.state.value.posts.isEmpty())
    }

    @Test
    fun `reading a post back clears gone in the same state`() = runTest {
        val rig = rig()
        rig.store.markGone(1)

        rig.store.upsertPost(feedPost(1), 0, clearsGone = true)

        val state = rig.store.state.value
        assertFalse(1L in state.gone)
        assertNotNull(state.posts[1])
    }

    @Test
    fun `a failure is kept beside the rows and takes none of them away`() = runTest {
        val rig = rig()
        rig.loaded(1)
        val error = WallException.Unavailable()

        rig.store.setFailure(scope, error, 0)

        assertEquals(error, rig.store.state.value.scope(scope).failure)
        assertEquals(listOf(1L), rig.ids())
    }
}
