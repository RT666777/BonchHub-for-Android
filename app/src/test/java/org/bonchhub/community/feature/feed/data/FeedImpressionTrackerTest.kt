package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.RateLimitNotice
import org.bonchhub.community.core.ratelimit.RateLimitPresentation
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.domain.FeedImpressionSnapshot
import org.bonchhub.community.feature.feed.domain.FeedViewBatch
import org.bonchhub.community.feature.feed.domain.FeedViewRecord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FeedImpressionTrackerTest {
    private val owner = "feed-forYou"
    private val base: Instant = StartOfTest

    private fun TestScope.clock() = object : AppClock {
        override fun instant(): Instant = base.plusMillis(testScheduler.currentTime)
    }

    private class Setup(val rig: FeedRig, val tracker: FeedImpressionTracker) {
        val sent = ArrayList<FeedViewBatchRequest>()
    }

    private fun TestScope.setup(
        viewer: String? = VIEWER_A,
        preferences: InMemoryPreferences = InMemoryPreferences(),
        settle: Boolean = true,
    ): Setup {
        val rig = FeedRig(backgroundScope, viewer, clock(), preferences)
        val setup = Setup(rig, rig.tracker(backgroundScope))
        rig.remote.onViews = { setup.sent += it }
        if (settle) runCurrent()
        return setup
    }

    private fun TestScope.saw(tracker: FeedImpressionTracker, postId: Long, seconds: Long, list: String = owner) {
        tracker.setVisible(list, mapOf(postId to 0))
        runCurrent()
        advanceTimeBy(seconds * 1_000)
        runCurrent()
        tracker.setVisible(list, emptyMap())
        runCurrent()
    }

    @Test
    fun `the window is 20 s from the first add, not a debounce`() = runTest {
        val setup = setup()

        saw(setup.tracker, 1, seconds = 2)
        advanceTimeBy(10_000)
        runCurrent()
        saw(setup.tracker, 2, seconds = 2)
        assertTrue(setup.sent.isEmpty())

        advanceTimeBy(6_000)
        runCurrent()
        assertTrue("still inside the window", setup.sent.isEmpty())

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1, setup.sent.size)
        assertEquals(listOf(1L, 2L), setup.sent.single().items.map { it.postId })
    }

    @Test
    fun `a glance under a second is no view and starts no timer`() = runTest {
        val setup = setup()

        setup.tracker.setVisible(owner, mapOf(1L to 0))
        runCurrent()
        advanceTimeBy(999)
        setup.tracker.setVisible(owner, emptyMap())
        runCurrent()
        advanceTimeBy(30_000)
        runCurrent()

        assertTrue(setup.sent.isEmpty())
    }

    @Test
    fun `dwell and position reach the request`() = runTest {
        val setup = setup()

        setup.tracker.setVisible(owner, mapOf(1L to 7))
        runCurrent()
        advanceTimeBy(1_500)
        setup.tracker.setVisible(owner, emptyMap())
        runCurrent()
        setup.tracker.endSession(owner)
        runCurrent()

        val item = setup.sent.single().items.single()
        assertEquals(1_500L, item.dwellMs)
        assertEquals(7, item.position)
    }

    @Test
    fun `ending a session counts what is on screen and flushes at once`() = runTest {
        val setup = setup()
        setup.tracker.setVisible(owner, mapOf(1L to 0))
        runCurrent()
        advanceTimeBy(3_000)

        setup.tracker.endSession(owner)
        runCurrent()

        assertEquals(1, setup.sent.size)
        assertEquals(3_000L, setup.sent.single().items.single().dwellMs)
    }

    @Test
    fun `an open needs no dwell and is sticky`() = runTest {
        val setup = setup()

        setup.tracker.opened(1)
        runCurrent()
        advanceTimeBy(20_000)
        runCurrent()

        assertTrue(setup.sent.single().items.single().opened)
    }

    @Test
    fun `two owners' sets are a union`() = runTest {
        val setup = setup()

        setup.tracker.setVisible("a", mapOf(1L to 0))
        setup.tracker.setVisible("b", mapOf(1L to 3))
        runCurrent()
        advanceTimeBy(2_000)
        setup.tracker.setVisible("a", emptyMap())
        runCurrent()
        advanceTimeBy(2_000)
        setup.tracker.setVisible("b", emptyMap())
        runCurrent()
        setup.tracker.endSession("a")
        runCurrent()

        val item = setup.sent.single().items.single()
        assertEquals("one sighting, from the first appearance to the last", 4_000L, item.dwellMs)
        assertEquals(0, item.position)
    }

    @Test
    fun `the batch in flight is resent with the same id after an IOException`() = runTest {
        val setup = setup()
        val attempts = ArrayList<String>()
        setup.rig.remote.onViews = { request ->
            attempts += request.batchId
            if (attempts.size == 1) throw IOException()
        }

        saw(setup.tracker, 1, seconds = 2)
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(1, attempts.size)

        saw(setup.tracker, 2, seconds = 2)
        advanceTimeBy(20_000)
        runCurrent()

        assertEquals(attempts[0], attempts[1])
        assertEquals(32, attempts[0].length)
    }

    @Test
    fun `a 4xx drops the batch`() = runTest {
        val setup = setup()
        var attempts = 0
        setup.rig.remote.onViews = {
            attempts += 1
            throw ApiException(422)
        }

        saw(setup.tracker, 1, seconds = 2)
        advanceTimeBy(20_000)
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(1, attempts)
        val saved = setup.rig.persistence.read()
        assertNull(saved?.inFlight)
        assertTrue(saved?.pending.orEmpty().isEmpty())
    }

    @Test
    fun `a 429 drops the batch and the next flush waits for retryAt`() = runTest {
        val setup = setup()
        var attempts = 0
        setup.rig.remote.onViews = {
            attempts += 1
            if (attempts == 1) {
                throw ApiException(
                    statusCode = 429,
                    rateLimit = RateLimitNotice(
                        "feed:views",
                        null,
                        null,
                        base.plusMillis(testScheduler.currentTime + 90_000),
                        RateLimitPresentation.NONE,
                    ),
                )
            }
        }

        saw(setup.tracker, 1, seconds = 2)
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(1, attempts)

        saw(setup.tracker, 2, seconds = 2)
        advanceTimeBy(40_000)
        runCurrent()
        assertEquals("20 s have passed, 90 s were asked", 1, attempts)

        setup.tracker.endSession(owner)
        runCurrent()
        assertEquals(1, attempts)

        advanceTimeBy(50_000)
        runCurrent()
        assertEquals(2, attempts)
    }

    @Test
    fun `flushes are single flight, and batch 2 is not lost`() = runTest {
        val setup = setup()
        val gate = CompletableDeferred<Unit>()
        val sent = ArrayList<List<Long>>()
        setup.rig.remote.onViews = { request ->
            sent += request.items.map { it.postId }
            gate.await()
        }

        saw(setup.tracker, 1, seconds = 2)
        setup.tracker.endSession(owner)
        runCurrent()
        saw(setup.tracker, 2, seconds = 2)
        setup.tracker.endSession(owner)
        runCurrent()
        assertEquals("the second flush waits for the first", listOf(listOf(1L)), sent)

        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(listOf(1L), listOf(2L)), sent)
    }

    @Test
    fun `signed out records nothing`() = runTest {
        val setup = setup(viewer = null)

        saw(setup.tracker, 1, seconds = 5)
        setup.tracker.opened(2)
        setup.tracker.endSession(owner)
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertTrue(setup.sent.isEmpty())
        assertNull(setup.rig.persistence.read())
    }

    @Test
    fun `a viewer change clears persistence`() = runTest {
        val setup = setup()
        saw(setup.tracker, 1, seconds = 2)
        assertEquals(VIEWER_A, setup.rig.persistence.read()?.viewerId)

        setup.rig.tokens.signIn(VIEWER_B)
        runCurrent()

        assertNull(setup.rig.persistence.read())
        advanceTimeBy(60_000)
        runCurrent()
        assertTrue("A's views never go out", setup.sent.isEmpty())
    }

    @Test
    fun `what the new viewer sees is stamped with the new viewer`() = runTest {
        val setup = setup()
        setup.tracker.setVisible(owner, mapOf(1L to 0))
        runCurrent()

        setup.rig.tokens.signIn(VIEWER_B)
        runCurrent()
        saw(setup.tracker, 2, seconds = 2)

        assertEquals(VIEWER_B, setup.rig.persistence.read()?.viewerId)
        assertEquals(listOf(2L), setup.rig.persistence.read()?.pending?.map { it.postId })
    }

    @Test
    fun `a restored snapshot of another viewer is discarded`() = runTest {
        val preferences = InMemoryPreferences()
        val earlier = FeedRig(backgroundScope, VIEWER_A, FakeClock(), preferences)
        earlier.persistence.write(snapshot(VIEWER_A))

        val setup = setup(viewer = VIEWER_B, preferences = preferences)
        advanceTimeBy(60_000)
        runCurrent()

        assertTrue(setup.sent.isEmpty())
        assertNull(setup.rig.persistence.read())
    }

    @Test
    fun `a restored snapshot discarded signed out is wiped too`() = runTest {
        val preferences = InMemoryPreferences()
        val earlier = FeedRig(backgroundScope, VIEWER_A, FakeClock(), preferences)
        earlier.persistence.write(snapshot(VIEWER_A))

        val setup = setup(viewer = null, preferences = preferences)

        assertNull(setup.rig.persistence.read())
        assertTrue(setup.sent.isEmpty())
    }

    @Test
    fun `a restored snapshot with the viewer answering after the read is kept and flushed`() = runTest {
        val preferences = InMemoryPreferences()
        val earlier = FeedRig(backgroundScope, VIEWER_A, FakeClock(), preferences)
        earlier.persistence.write(snapshot(VIEWER_A))

        val setup = setup(viewer = VIEWER_A, preferences = preferences, settle = false)
        assertEquals("nothing is wiped while the viewer is unknown", VIEWER_A, setup.rig.persistence.read()?.viewerId)

        runCurrent()
        assertEquals(VIEWER_A, setup.rig.persistence.read()?.viewerId)

        advanceTimeBy(20_001)
        runCurrent()
        assertEquals("the batch of the last session keeps its id", "old-batch", setup.sent.first().batchId)
        assertEquals(listOf(5L), setup.sent.first().items.map { it.postId })

        advanceTimeBy(20_001)
        runCurrent()
        assertEquals("then what was waiting", listOf(6L), setup.sent[1].items.map { it.postId })
    }

    @Test
    fun `setVisible and opened made before the viewer answered are applied after it, at the time they were made`() = runTest {
        val setup = setup(settle = false)

        setup.tracker.setVisible(owner, mapOf(1L to 0))
        setup.tracker.opened(2)
        assertTrue(setup.sent.isEmpty())

        runCurrent()
        advanceTimeBy(2_000)
        setup.tracker.endSession(owner)
        runCurrent()

        val items = setup.sent.single().items.associateBy { it.postId }
        assertEquals(2_000L, items.getValue(1).dwellMs)
        assertTrue(items.getValue(2).opened)
    }

    @Test
    fun `calls made before a guest answered are dropped`() = runTest {
        val setup = setup(viewer = null, settle = false)

        setup.tracker.setVisible(owner, mapOf(1L to 0))
        setup.tracker.opened(2)
        runCurrent()
        advanceTimeBy(30_000)
        setup.tracker.endSession(owner)
        runCurrent()

        assertTrue(setup.sent.isEmpty())
    }

    @Test
    fun `a sign-out during a flush settles nothing and persists nothing for the next viewer`() = runTest {
        val setup = setup()
        val gate = CompletableDeferred<Unit>()
        setup.rig.remote.onViews = { withContext(NonCancellable) { gate.await() } }
        saw(setup.tracker, 1, seconds = 2)
        setup.tracker.endSession(owner)
        runCurrent()
        assertEquals(listOf("views"), setup.rig.remote.requests("views").map { it.substringBefore(' ') })

        setup.rig.tokens.signIn(null)
        runCurrent()
        assertNull(setup.rig.persistence.read())

        gate.complete(Unit)
        runCurrent()

        assertNull(setup.rig.persistence.read())
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(1, setup.rig.remote.requests("views").size)
    }

    @Test
    fun `a snapshot written in that race carries the captured viewer and is discarded at the next read`() = runTest {
        val preferences = InMemoryPreferences()
        val setup = setup(preferences = preferences)
        saw(setup.tracker, 1, seconds = 2)

        val heldWrite = CompletableDeferred<Unit>()
        var writes = 0
        preferences.beforeWrite = {
            writes += 1
            if (writes == 1) withContext(NonCancellable) { heldWrite.await() }
        }
        setup.tracker.endSession(owner)
        runCurrent()
        setup.rig.tokens.signIn(VIEWER_B)
        runCurrent()
        assertNull(setup.rig.persistence.read())

        heldWrite.complete(Unit)
        runCurrent()
        val raced = setup.rig.persistence.read()
        assertEquals("what lost the race says whose it was", VIEWER_A, raced?.viewerId)

        preferences.beforeWrite = {}
        val next = setup(viewer = VIEWER_B, preferences = preferences)
        advanceTimeBy(60_000)
        runCurrent()

        assertTrue(next.sent.isEmpty())
        assertNull(next.rig.persistence.read())
    }

    @Test
    fun `an undecodable queue reads as nothing`() = runTest {
        val preferences = InMemoryPreferences()
        preferences.updateData { current ->
            current.toMutablePreferences().apply {
                set(androidx.datastore.preferences.core.stringPreferencesKey("feed_pending_views"), "{not json")
            }
        }

        val setup = setup(preferences = preferences)

        assertNull(setup.rig.persistence.read())
        assertFalse(setup.sent.isNotEmpty())
    }

    private fun snapshot(viewer: String) = FeedImpressionSnapshot(
        viewerId = viewer,
        inFlight = FeedViewBatch("old-batch", listOf(FeedViewRecord(5, 1_000, 0, opened = false))),
        pending = listOf(FeedViewRecord(6, 2_000, 1, opened = false)),
    )
}
