package org.bonchhub.community.feature.social.data

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.feature.social.domain.REQUEST_PREVIEW_LIMIT
import org.bonchhub.community.feature.social.domain.SocialMe
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SocialStore @Inject constructor(
    private val remote: SocialRemoteDataSource,
    private val repository: SocialRepository,
    private val accounts: AccountRepository,
    private val topics: RealtimeTopics,
    private val json: Json,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private data class Held(
        val viewerId: String? = null,
        val me: SocialMe? = null,
        val preview: List<SocialPerson> = emptyList(),
    )

    private val lock = Any()
    private val held = MutableStateFlow(Held())
    private val started = AtomicBoolean(false)

    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    private val countsWanted = AtomicBoolean(false)

    val me: Flow<SocialMe?> = held.map { it.me }.distinctUntilChanged()

    val requestPreview: Flow<List<SocialPerson>> = held.map { it.preview }.distinctUntilChanged()

    fun start() {
        if (!started.compareAndSet(false, true)) return
        val owner = accounts.account.map { it?.userId }.distinctUntilChanged()

        scope.launch {
            owner.collect { viewerId ->
                synchronized(lock) { held.value = Held(viewerId) }
                topics.setTopics(TOPIC_OWNER, viewerId?.let { setOf(TOPIC_PREFIX + it) }.orEmpty())
            }
        }

        scope.launch {
            val foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
                .map { it.isAtLeast(Lifecycle.State.STARTED) }
                .distinctUntilChanged()
            combine(owner, foreground) { viewerId, isForeground -> viewerId.takeIf { isForeground } }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { refresh() }
        }

        scope.launch {
            topics.frames.collect { frame ->
                if (!frame.topic.startsWith(TOPIC_PREFIX)) return@collect
                val decoded = runCatching { json.decodeFromJsonElement(SocialFrameDto.serializer(), frame.payload) }
                    .getOrNull()
                    ?.takeIf { it.type == FRAME_CHANGED }
                    ?: return@collect
                onFrame(viewerId = frame.topic.removePrefix(TOPIC_PREFIX), frame = decoded)
            }
        }
        scope.launch {
            topics.resubscribed.collect {
                refresh()
                repository.onRemoteChange(peerUserId = null, relation = null)
            }
        }

        scope.launch { repository.changes.collect { change -> if (change.isOwnAction) refresh() } }

        scope.launch {
            for (request in refreshRequests) {
                if (countsWanted.getAndSet(false)) readMe()
                readPreview()
            }
        }
    }

    fun refresh() {
        countsWanted.set(true)
        refreshRequests.trySend(Unit)
    }

    fun markRequestsSeen() {
        val viewerId = synchronized(lock) {
            val state = held.value
            val me = state.me?.takeIf { it.unseenRequests > 0 } ?: return
            held.value = state.copy(me = me.copy(unseenRequests = 0))
            state.viewerId
        }
        scope.launch {
            val answer = quietly { remote.markRequestsSeen().toDomain() } ?: return@launch
            apply(viewerId, answer)
        }
    }

    private fun onFrame(viewerId: String, frame: SocialFrameDto) {
        frame.counts?.let { apply(viewerId, it.toDomain()) }
        refreshRequests.trySend(Unit)
        repository.onRemoteChange(frame.peerUserId, frame.relation?.toDomain())
    }

    private suspend fun readMe() {
        val viewerId = synchronized(lock) { held.value.viewerId } ?: return
        val answer = quietly { remote.me().toDomain() } ?: return
        apply(viewerId, answer)
    }

    private suspend fun readPreview() {
        val (viewerId, expected) = synchronized(lock) { held.value.let { it.viewerId to (it.me?.incomingRequests ?: 0) } }
        if (viewerId == null || expected == 0) return
        val people = quietly {
            remote.requests(SocialRequestDirection.INCOMING, offset = 0, limit = REQUEST_PREVIEW_LIMIT).toDomain().people
        } ?: return
        synchronized(lock) {
            val state = held.value
            if (state.viewerId == viewerId && (state.me?.incomingRequests ?: 0) > 0) {
                held.value = state.copy(preview = people.take(REQUEST_PREVIEW_LIMIT))
            }
        }
    }

    private fun apply(viewerId: String?, me: SocialMe) {
        synchronized(lock) {
            val state = held.value
            if (state.viewerId != viewerId) return
            held.value = state.copy(me = me, preview = if (me.incomingRequests == 0) emptyList() else state.preview)
        }
    }

    private inline fun <T> quietly(request: () -> T): T? =
        try {
            request()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }

    private companion object {
        const val TOPIC_OWNER = "social"
        const val TOPIC_PREFIX = "social:"
        const val FRAME_CHANGED = "social_changed"
    }
}
