package org.bonchhub.community.feature.spotlight.domain

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.testing.SteppingClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Duration

@OptIn(ExperimentalCoroutinesApi::class)
class SpotlightCenterTest {
    private val remote = FakeRemote()
    private val store = FakeStore()
    private val artworks = FakeArtworks()
    private val clock = SteppingClock()
    private val users = MutableStateFlow<String?>("u1")

    private fun TestScope.center(presentable: Boolean = true): SpotlightCenter = SpotlightCenter(
        userIds = users,
        remote = remote,
        store = store,
        artworkLoader = artworks,
        clock = clock,
        appScope = backgroundScope,
        dispatcher = StandardTestDispatcher(testScheduler),
    ).also { it.setPresentable(presentable) }

    private val SpotlightCenter.shownId: Int? get() = presentation.value?.spotlight?.id

    @Test
    fun `the entrance shows its card once it has arrived, and the server hears how it went`() = runTest {
        remote.cards = listOf(card(1))
        val center = center()

        center.start()
        runCurrent()

        assertEquals(1, center.shownId)
        center.finished(1, SpotlightOutcome.ACTION)
        runCurrent()

        assertNull(center.presentation.value)
        assertEquals(listOf(1 to SpotlightEvent.SHOWN, 1 to SpotlightEvent.ACTION), remote.reported)
        assertEquals(emptyList<QueuedSpotlightEvent>(), store.events)
    }

    @Test
    fun `one card a visit, and the next visit brings the next`() = runTest {
        remote.cards = listOf(card(1), card(2))
        val center = center()
        center.start()
        runCurrent()
        center.finished(1, SpotlightOutcome.DISMISSED)
        remote.cards = listOf(card(2), card(3, trigger = "tab:menu"))
        center.tabOpened("schedule")
        center.tabOpened("menu")
        advanceTimeBy(1_000)

        assertNull(center.presentation.value)

        center.onBackground()
        center.onForeground()
        runCurrent()

        assertEquals(2, center.shownId)
    }

    @Test
    fun `the first card by priority is waited for, not overtaken by one that is ready`() = runTest {
        remote.cards = listOf(card(1, image = "a"), card(2))
        val center = center()
        center.start()
        runCurrent()

        assertNull("the author's order: card 2 does not jump ahead", center.presentation.value)

        val artwork = object : SpotlightArtwork {}
        artworks.finish("a", artwork)
        runCurrent()

        assertEquals(1, center.shownId)
        assertSame(artwork, center.presentation.value?.artwork)
    }

    @Test
    fun `a photo that took longer than the entrance waits is shown at the next entrance instead`() = runTest {
        remote.cards = listOf(card(1, image = "a"))
        val center = center()
        center.start()
        runCurrent()

        clock.now += SpotlightCenter.LAUNCH_PATIENCE
        artworks.finish("a", object : SpotlightArtwork {})
        runCurrent()
        assertNull(center.presentation.value)

        center.onBackground()
        center.onForeground()
        runCurrent()
        assertEquals(1, center.shownId)
    }

    @Test
    fun `a card whose photo cannot be had is not shown without it`() = runTest {
        remote.cards = listOf(card(1, image = "a"))
        val center = center()
        center.start()
        runCurrent()
        artworks.finish("a", null)
        runCurrent()

        assertNull(center.presentation.value)
        assertEquals(emptyList<Pair<Int, SpotlightEvent>>(), remote.reported)
    }

    @Test
    fun `a tab shows its card once it has settled, and the tab the app opened on is not a moment`() = runTest {
        remote.cards = listOf(card(1, trigger = "tab:schedule"), card(2, trigger = "tab:menu"))
        val center = center()
        center.start()
        center.tabOpened("schedule")
        advanceTimeBy(1_000)
        assertNull(center.presentation.value)

        center.tabOpened("menu")
        advanceTimeBy(SpotlightCenter.TAB_SETTLE_MILLIS - 1)
        runCurrent()
        assertNull(center.presentation.value)
        advanceTimeBy(2)
        runCurrent()

        assertEquals(2, center.shownId)
    }

    @Test
    fun `a tab left before it settled shows nothing, and a tab is not caught up later`() = runTest {
        remote.cards = listOf(card(2, trigger = "tab:menu"))
        val center = center()
        center.start()
        center.tabOpened("schedule")
        runCurrent()

        center.tabOpened("menu")
        advanceTimeBy(100)
        center.tabOpened("profile")
        advanceTimeBy(5_000)

        assertNull(center.presentation.value)
    }

    @Test
    fun `nothing rises while something is in the way, and the entrance is caught up when it clears`() = runTest {
        remote.cards = listOf(card(1))
        val center = center(presentable = false)
        center.start()
        runCurrent()
        assertNull(center.presentation.value)

        center.setPresentable(true)
        runCurrent()

        assertEquals(1, center.shownId)
    }

    @Test
    fun `a showing the server has not heard of is kept, sent first, and the card does not come again`() = runTest {
        remote.cards = listOf(card(1))
        remote.reportFailure = IOException("offline")
        val center = center()
        center.start()
        runCurrent()
        center.finished(1, SpotlightOutcome.DISMISSED)
        runCurrent()

        assertEquals(
            listOf(QueuedSpotlightEvent(1, SpotlightEvent.SHOWN), QueuedSpotlightEvent(1, SpotlightEvent.DISMISSED)),
            store.events,
        )

        clock.now += Duration.ofMinutes(2)
        center.onBackground()
        center.onForeground()
        runCurrent()
        assertNull(center.presentation.value)

        remote.reportFailure = null
        remote.cards = emptyList()
        clock.now += Duration.ofMinutes(2)
        center.onBackground()
        center.onForeground()
        runCurrent()

        assertEquals(listOf(1 to SpotlightEvent.SHOWN, 1 to SpotlightEvent.DISMISSED), remote.reported)
        assertTrue("events went before the cards were asked for", remote.reportedBeforeLastPending == 2)
        assertEquals(emptyList<QueuedSpotlightEvent>(), store.events)
    }

    @Test
    fun `events a previous run left unsent are sent by this one`() = runTest {
        store.events = listOf(QueuedSpotlightEvent(9, SpotlightEvent.SHOWN))
        val center = center()
        center.start()
        runCurrent()

        assertEquals(listOf(9 to SpotlightEvent.SHOWN), remote.reported)
        assertEquals(emptyList<QueuedSpotlightEvent>(), store.events)
    }

    @Test
    fun `a refusal that will not change is dropped rather than holding the queue`() = runTest {
        remote.cards = listOf(card(1))
        remote.reportFailure = ApiException(statusCode = 422)
        val center = center()
        center.start()
        runCurrent()

        assertEquals(1, center.shownId)
        assertEquals(emptyList<QueuedSpotlightEvent>(), store.events)
    }

    @Test
    fun `cards are not asked for again within a minute`() = runTest {
        val center = center()
        center.start()
        runCurrent()
        repeat(3) {
            center.onBackground()
            center.onForeground()
            runCurrent()
        }
        assertEquals(1, remote.pendingCalls)

        clock.now += SpotlightCenter.REFRESH_INTERVAL
        center.onBackground()
        center.onForeground()
        runCurrent()
        assertEquals(2, remote.pendingCalls)
    }

    @Test
    fun `another account does not inherit the previous person's cards, and signed out asks nothing`() = runTest {
        remote.cards = listOf(card(2, trigger = "tab:menu"))
        val center = center()
        center.start()
        center.tabOpened("schedule")
        runCurrent()

        remote.cards = emptyList()
        users.value = "u2"
        runCurrent()
        center.tabOpened("menu")
        advanceTimeBy(1_000)
        assertNull(center.presentation.value)
        assertEquals(2, remote.pendingCalls)

        users.value = null
        runCurrent()
        clock.now += Duration.ofMinutes(5)
        center.onBackground()
        center.onForeground()
        runCurrent()
        assertEquals(2, remote.pendingCalls)
    }

    @Test
    fun `the sample is off the record`() = runTest {
        val center = center()
        center.start()
        center.showSample(card(-1), artwork = null)
        runCurrent()
        assertEquals(-1, center.shownId)

        center.finished(-1, SpotlightOutcome.ACTION)
        runCurrent()

        assertNull(center.presentation.value)
        assertEquals(emptyList<Pair<Int, SpotlightEvent>>(), remote.reported)
    }

    @Test
    fun `a form sent and closed after its thanks sends no event of its own`() = runTest {
        remote.cards = listOf(card(1))
        val center = center()
        center.start()
        runCurrent()

        center.submit(1, mapOf("email" to SpotlightAnswer.Text("anna@example.com")))
        center.finished(1, SpotlightOutcome.SUBMITTED)
        runCurrent()

        assertEquals(listOf(1 to mapOf<String, SpotlightAnswer>("email" to SpotlightAnswer.Text("anna@example.com"))), remote.submitted)
        assertEquals(listOf(1 to SpotlightEvent.SHOWN), remote.reported)
    }

    @Test
    fun `a refused answer reaches the form that sent it`() = runTest {
        remote.cards = listOf(card(1))
        remote.submitFailure = ApiException(400, code = "invalid_email", serverMessage = "Опечатка")
        val center = center()
        center.start()
        runCurrent()

        val thrown = runCatching { center.submit(1, emptyMap()) }.exceptionOrNull()

        assertSame(remote.submitFailure, thrown)
    }

    @Test
    fun `the sample's form is sent nowhere`() = runTest {
        val center = center()
        center.start()
        center.showSample(card(-1), artwork = null)
        runCurrent()

        center.submit(-1, mapOf("agree" to SpotlightAnswer.Flag(true)))

        assertEquals(emptyList<Pair<Int, Map<String, SpotlightAnswer>>>(), remote.submitted)
    }

    private fun card(id: Int, trigger: String = "launch", image: String? = null) = Spotlight(
        id = id,
        trigger = trigger,
        eyebrow = null,
        title = "Карточка $id",
        body = "",
        imageUrl = image,
        action = null,
    )

    private class FakeRemote : SpotlightRemoteDataSource {
        var cards: List<Spotlight> = emptyList()
        var reportFailure: IOException? = null
        var pendingCalls = 0
        val reported = mutableListOf<Pair<Int, SpotlightEvent>>()
        var reportedBeforeLastPending = 0

        override suspend fun pending(): List<Spotlight> {
            pendingCalls++
            reportedBeforeLastPending = reported.size
            return cards
        }

        override suspend fun report(spotlightId: Int, event: SpotlightEvent) {
            reportFailure?.let { throw it }
            reported += spotlightId to event
        }

        var submitFailure: Exception? = null
        val submitted = mutableListOf<Pair<Int, Map<String, SpotlightAnswer>>>()

        override suspend fun submit(spotlightId: Int, answers: Map<String, SpotlightAnswer>) {
            submitFailure?.let { throw it }
            submitted += spotlightId to answers
        }
    }

    private class FakeStore : SpotlightEventStore {
        var events: List<QueuedSpotlightEvent> = emptyList()

        override suspend fun read(): List<QueuedSpotlightEvent> = events

        override suspend fun write(events: List<QueuedSpotlightEvent>) {
            this.events = events
        }
    }

    private class FakeArtworks : SpotlightArtworkLoader {
        private val waiting = mutableMapOf<String, CompletableDeferred<SpotlightArtwork?>>()

        override suspend fun load(url: String): SpotlightArtwork? =
            waiting.getOrPut(url) { CompletableDeferred() }.await()

        fun finish(url: String, artwork: SpotlightArtwork?) {
            waiting.getOrPut(url) { CompletableDeferred() }.complete(artwork)
        }
    }
}
