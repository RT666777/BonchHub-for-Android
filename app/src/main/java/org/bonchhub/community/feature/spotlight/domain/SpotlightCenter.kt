package org.bonchhub.community.feature.spotlight.domain

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotlightCenter internal constructor(
    private val userIds: Flow<String?>,
    private val remote: SpotlightRemoteDataSource,
    private val store: SpotlightEventStore,
    private val artworkLoader: SpotlightArtworkLoader,
    private val clock: AppClock,
    appScope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        accounts: AccountRepository,
        remote: SpotlightRemoteDataSource,
        store: SpotlightEventStore,
        artworkLoader: SpotlightArtworkLoader,
        clock: AppClock,
        @ApplicationScope appScope: CoroutineScope,
        @DefaultDispatcher dispatcher: CoroutineDispatcher,
    ) : this(accounts.account.map { it?.userId }, remote, store, artworkLoader, clock, appScope, dispatcher)

    private val scope = CoroutineScope(appScope.coroutineContext + dispatcher.limitedParallelism(1))

    private val _presentation = MutableStateFlow<SpotlightPresentation?>(null)

    val presentation: StateFlow<SpotlightPresentation?> = _presentation.asStateFlow()

    private val presentable = MutableStateFlow(false)

    private var pending: List<Spotlight> = emptyList()
    private val artworks = mutableMapOf<Int, SpotlightArtwork>()
    private val artworkJobs = mutableMapOf<Int, Job>()
    private var refreshJob: Job? = null
    private var lastRefresh: Instant? = null

    private var userId: String? = null
    private var accountKnown = false

    private var started = false
    private var didShowThisVisit = false
    private var wasInBackground = false

    private var armed: Pair<SpotlightTrigger, Instant>? = null
    private var tabJob: Job? = null
    private var lastTab: String? = null

    private val queue = scope.async(start = CoroutineStart.LAZY) { store.read().toMutableList() }
    private var flushing = false

    fun start() = act {
        if (started) return@act
        started = true
        scope.launch { userIds.distinctUntilChanged().collect { onAccount(it) } }
        fire(SpotlightTrigger.Launch)
    }

    fun onBackground() = act { wasInBackground = true }

    fun onForeground() = act {
        if (!started || !wasInBackground) return@act
        wasInBackground = false
        didShowThisVisit = false
        refresh()
        fire(SpotlightTrigger.Launch)
    }

    fun tabOpened(slug: String) = act {
        if (slug == lastTab) return@act
        val initial = lastTab == null
        lastTab = slug
        tabJob?.cancel()
        if (initial || !started) return@act
        tabJob = scope.launch {
            delay(TAB_SETTLE_MILLIS)
            fire(SpotlightTrigger.Tab(slug))
        }
    }

    fun setPresentable(value: Boolean) {
        if (presentable.value == value) return
        presentable.value = value
        if (value) act { deliverArmed() }
    }

    fun finished(spotlightId: Int, outcome: SpotlightOutcome) = act {
        val current = _presentation.value ?: return@act
        if (current.spotlight.id != spotlightId) return@act
        _presentation.value = null
        val event = outcome.event ?: return@act
        if (!current.isSample) enqueue(event, spotlightId)
    }

    suspend fun submit(spotlightId: Int, answers: Map<String, SpotlightAnswer>) {
        val sample = _presentation.value?.takeIf { it.spotlight.id == spotlightId }?.isSample ?: false
        if (sample) {
            delay(SAMPLE_SUBMIT_MILLIS)
            return
        }
        withContext(NonCancellable) { remote.submit(spotlightId, answers) }
    }

    fun showSample(spotlight: Spotlight, artwork: SpotlightArtwork?) = act {
        if (_presentation.value == null) {
            _presentation.value = SpotlightPresentation(spotlight, artwork, isSample = true)
        }
    }

    private suspend fun onAccount(id: String?) {
        val first = !accountKnown
        accountKnown = true
        if (!first && id == userId) return
        if (!first) forget()
        userId = id
        if (id != null) refresh(force = true)
    }

    private suspend fun fire(trigger: SpotlightTrigger) {
        if (showCard(trigger)) return
        if (trigger == SpotlightTrigger.Launch) {
            armed = trigger to clock.instant().plus(LAUNCH_PATIENCE)
        }
    }

    private suspend fun deliverArmed() {
        val (trigger, deadline) = armed ?: return
        if (!clock.instant().isBefore(deadline)) {
            armed = null
            return
        }
        if (showCard(trigger)) armed = null
    }

    private suspend fun showCard(trigger: SpotlightTrigger): Boolean {
        if (_presentation.value != null || didShowThisVisit) return false
        val spotlight = pending.firstOrNull { it.trigger == trigger.key } ?: return false
        val artwork = artworks[spotlight.id]
        if (spotlight.imageUrl != null && artwork == null) return false
        if (!presentable.value) return false

        didShowThisVisit = true
        pending = pending.filterNot { it.id == spotlight.id }
        artworks.remove(spotlight.id)
        _presentation.value = SpotlightPresentation(spotlight, artwork)
        enqueue(SpotlightEvent.SHOWN, spotlight.id)
        return true
    }

    private fun refresh(force: Boolean = false) {
        val user = userId ?: return
        val last = lastRefresh
        if (!force && last != null && Duration.between(last, clock.instant()) < REFRESH_INTERVAL) return
        if (refreshJob?.isActive == true) return

        refreshJob = scope.launch {
            flushEvents()
            val cards = try {
                remote.pending()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                return@launch
            }
            if (user != userId) return@launch

            lastRefresh = clock.instant()
            val unsentShown = queue.await().filter { it.event == SpotlightEvent.SHOWN }.mapTo(HashSet()) { it.id }
            pending = cards.filterNot { it.id in unsentShown }
            prepareArtwork()
            deliverArmed()
        }
    }

    private fun prepareArtwork() {
        val live = pending.mapTo(HashSet()) { it.id }
        artworks.keys.retainAll(live)
        artworkJobs.entries.removeAll { (id, job) -> (id !in live).also { stale -> if (stale) job.cancel() } }

        for (spotlight in pending.take(PREPARED_ARTWORK_LIMIT)) {
            val url = spotlight.imageUrl ?: continue
            val id = spotlight.id
            if (id in artworks || id in artworkJobs) continue
            artworkJobs[id] = scope.launch {
                val artwork = artworkLoader.load(url)
                artworkJobs.remove(id)
                if (artwork == null || pending.none { it.id == id }) return@launch
                artworks[id] = artwork
                deliverArmed()
            }
        }
    }

    private suspend fun forget() {
        refreshJob?.cancel()
        refreshJob = null
        artworkJobs.values.forEach(Job::cancel)
        artworkJobs.clear()
        artworks.clear()
        pending = emptyList()
        armed = null
        lastRefresh = null
        val events = queue.await()
        if (events.isNotEmpty()) {
            events.clear()
            store.write(emptyList())
        }
    }

    private suspend fun enqueue(event: SpotlightEvent, spotlightId: Int) {
        val events = queue.await()
        events += QueuedSpotlightEvent(spotlightId, event)
        store.write(events.toList())
        scope.launch { flushEvents() }
    }

    private suspend fun flushEvents() {
        if (flushing) return
        flushing = true
        try {
            val events = queue.await()
            while (true) {
                val next = events.firstOrNull() ?: break
                try {
                    remote.report(next.id, next.event)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    val final = error is ApiException && !error.isTransient && !error.isUnauthorized
                    if (!final) return
                }
                events.remove(next)
                store.write(events.toList())
            }
        } finally {
            flushing = false
        }
    }

    private fun act(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    internal companion object {
        val REFRESH_INTERVAL: Duration = Duration.ofSeconds(60)

        val LAUNCH_PATIENCE: Duration = Duration.ofSeconds(4)

        const val TAB_SETTLE_MILLIS = 450L

        const val PREPARED_ARTWORK_LIMIT = 3

        const val SAMPLE_SUBMIT_MILLIS = 700L
    }
}
