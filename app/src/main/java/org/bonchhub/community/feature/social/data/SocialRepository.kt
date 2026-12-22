package org.bonchhub.community.feature.social.data

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.time.ReadSequence
import org.bonchhub.community.feature.social.domain.FollowEntry
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialPeoplePage
import org.bonchhub.community.feature.social.domain.SocialRelation
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import org.bonchhub.community.feature.social.domain.admitsSummary
import org.bonchhub.community.feature.social.domain.applyingRelation
import org.bonchhub.community.feature.social.domain.withFollowing
import org.bonchhub.community.feature.wall.data.wallFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class SocialChange(val peerUserId: String?, val isOwnAction: Boolean)

@Singleton
class SocialRepository @Inject constructor(
    private val remote: SocialRemoteDataSource,
    private val accounts: AccountRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private data class SocialEntries(
        val viewerId: String?,
        val byTarget: Map<String, FollowEntry>,
        val known: Boolean,
    )

    private val lock = Any()
    private val entries = MutableStateFlow(SocialEntries(viewerId = null, byTarget = emptyMap(), known = false))

    private val writeLocks = ConcurrentHashMap<String, Mutex>()

    init {
        scope.launch {
            accounts.account.map { it?.userId }.distinctUntilChanged().collect { viewerId ->
                synchronized(lock) {
                    entries.value = SocialEntries(viewerId, emptyMap(), known = true)
                }
            }
        }
    }

    private val _changes = MutableSharedFlow<SocialChange>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val changes: SharedFlow<SocialChange> = _changes.asSharedFlow()

    fun entry(userId: String): Flow<FollowEntry?> =
        entries.map { it.byTarget[userId] }.distinctUntilChanged()

    suspend fun refreshSummary(userId: String) {
        val viewer = viewerNow()
        val stamp = ReadSequence.next()
        val summary = try {
            remote.summary(userId).toDomain()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            return
        }
        synchronized(lock) {
            val state = entries.value
            if (state.viewerId != viewer || !admitsSummary(state.byTarget[userId], stamp)) return
            entries.value = state.withEntry(userId, FollowEntry(summary.relation.following, summary, inFlight = false, settledAt = stamp))
        }
    }

    suspend fun setFollowing(userId: String, follow: Boolean): SocialRelation =
        perform(userId, if (follow) SocialAction.FOLLOW else SocialAction.UNFOLLOW)

    suspend fun perform(userId: String, action: SocialAction): SocialRelation {
        val viewer = viewerNow()
        val follow = when (action) {
            SocialAction.FOLLOW -> true
            SocialAction.UNFOLLOW -> false
            SocialAction.DISMISS_REQUEST, SocialAction.REMOVE_FOLLOWER -> null
        }
        return writeLocks.getOrPut("$viewer|$userId") { Mutex() }.withLock {
            val before = synchronized(lock) {
                val state = entries.value
                val previous = state.byTarget[userId]
                if (state.viewerId == viewer) {
                    val guessed = when {
                        follow != null -> (previous ?: FollowEntry(following = !follow, summary = null, inFlight = false, settledAt = 0))
                            .copy(
                                following = follow,
                                inFlight = true,
                                summary = previous?.summary?.let { it.applyingRelation(it.relation.withFollowing(follow)) },
                            )
                        else -> previous?.copy(inFlight = true)
                    }
                    if (guessed != null) entries.value = state.withEntry(userId, guessed)
                }
                previous
            }
            try {
                val relation = remote.perform(userId, action).relation.toDomain()
                synchronized(lock) {
                    val state = entries.value
                    val current = state.byTarget[userId]
                    if (state.viewerId == viewer && (follow != null || current != null)) {
                        entries.value = state.withEntry(
                            userId,
                            (current ?: FollowEntry(following = relation.following, summary = null, inFlight = true, settledAt = 0))
                                .copy(
                                    following = relation.following,
                                    inFlight = false,
                                    summary = before?.summary?.applyingRelation(relation),
                                    settledAt = ReadSequence.next(),
                                ),
                        )
                    }
                }
                _changes.tryEmit(SocialChange(userId, isOwnAction = true))
                relation
            } catch (error: Exception) {
                synchronized(lock) {
                    val state = entries.value
                    if (state.viewerId == viewer) {
                        entries.value = if (before != null) {
                            state.withEntry(userId, before.copy(inFlight = false))
                        } else {
                            state.copy(byTarget = state.byTarget - userId)
                        }
                    }
                }
                if (error is CancellationException) throw error
                throw wallFailure(error)
            }
        }
    }

    fun onRemoteChange(peerUserId: String?, relation: SocialRelation?) {
        if (peerUserId != null) {
            val known = synchronized(lock) { entries.value.byTarget[peerUserId]?.summary }
            if (known != null && known.relation != relation) scope.launch { refreshSummary(peerUserId) }
        }
        _changes.tryEmit(SocialChange(peerUserId, isOwnAction = false))
    }

    suspend fun people(userId: String, kind: SocialListKind, offset: Int, limit: Int): SocialPeoplePage =
        sorted { remote.people(userId, kind, offset, limit).toDomain() }

    suspend fun requests(direction: SocialRequestDirection, offset: Int, limit: Int): SocialPeoplePage =
        sorted { remote.requests(direction, offset, limit).toDomain() }

    private inline fun <T> sorted(request: () -> T): T =
        try {
            request()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            throw wallFailure(error)
        }

    private suspend fun viewerNow(): String? = entries.first { it.known }.viewerId

    private fun SocialEntries.withEntry(userId: String, entry: FollowEntry) =
        copy(byTarget = byTarget + (userId to entry))
}
