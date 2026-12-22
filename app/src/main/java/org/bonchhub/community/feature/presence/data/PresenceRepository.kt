package org.bonchhub.community.feature.presence.data

import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.feature.messenger.data.realtime.TopicFrame
import org.bonchhub.community.feature.presence.domain.OnlineRosterLedger
import org.bonchhub.community.feature.presence.domain.RosterEvent
import org.bonchhub.community.feature.presence.domain.UserPresence
import org.bonchhub.community.feature.presence.domain.admitsPresence
import org.bonchhub.community.feature.users.data.PublicProfileMemory
import org.bonchhub.community.feature.users.data.toDomain
import org.bonchhub.community.feature.users.domain.PublicUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class PresenceRepository @Inject constructor(
    private val remote: PresenceRemoteDataSource,
    private val topics: RealtimeTopics,
    private val memory: PublicProfileMemory,
    private val json: Json,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val _presence = MutableStateFlow<Map<String, UserPresence>>(emptyMap())
    val presence: StateFlow<Map<String, UserPresence>> = _presence.asStateFlow()

    private val _roster = MutableStateFlow<List<PublicUser>>(emptyList())

    val roster: StateFlow<List<PublicUser>> = _roster.asStateFlow()

    private val lock = Any()
    private val watchers = HashMap<String, Set<String>>()
    private val versions = HashMap<String, Long>()
    private val pending = LinkedHashSet<String>()
    private var fetchScheduled = false

    private val rosterOwners = HashSet<String>()
    private val ledger = OnlineRosterLedger<PublicUser>(ROSTER_LIMIT) { it.userId }

    init {
        scope.launch { topics.frames.collect(::onFrame) }
        scope.launch { topics.resubscribed.collect { onResubscribed() } }
    }

    fun watch(owner: String, userIds: Set<String>) {
        val newcomers = synchronized(lock) {
            val before = watchedLocked()
            if (userIds.isEmpty()) watchers.remove(owner) else watchers[owner] = userIds
            val after = watchedLocked()
            topics.setTopics(PRESENCE_TOPICS_OWNER, after.take(PRESENCE_TOPIC_LIMIT).mapTo(LinkedHashSet()) { presenceTopic(it) })
            (after - before).also { pending.addAll(it) }
        }
        if (newcomers.isNotEmpty()) scheduleSnapshot()
    }

    fun release(owner: String) = watch(owner, emptySet())

    fun openRoster(owner: String) {
        val isFirst = synchronized(lock) { rosterOwners.add(owner) && rosterOwners.size == 1 }
        if (isFirst) {
            topics.setTopics(ROSTER_TOPICS_OWNER, setOf(ROSTER_TOPIC))
            refreshRoster()
        }
    }

    fun closeRoster(owner: String) {
        val isLast = synchronized(lock) { rosterOwners.remove(owner) && rosterOwners.isEmpty() }
        if (isLast) topics.setTopics(ROSTER_TOPICS_OWNER, emptySet())
    }

    fun refreshRoster() {
        scope.launch {
            synchronized(lock) { ledger.beginSnapshot() }
            try {
                val response = remote.online(ROSTER_LIMIT)
                val members = response.items.map { it.toDomain() }
                memory.remember(members)
                synchronized(lock) {
                    ledger.applySnapshot(members, response.seq)
                    _roster.value = ledger.members
                    seedOnlineLocked(members.map { it.userId }, response.seq)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                synchronized(lock) { ledger.cancelSnapshot() }
            }
        }
    }

    private fun scheduleSnapshot() {
        synchronized(lock) {
            if (fetchScheduled) return
            fetchScheduled = true
        }
        scope.launch {
            delay(SNAPSHOT_COALESCING)
            while (true) {
                val batch = synchronized(lock) {
                    val ids = pending.toList()
                    pending.clear()
                    if (ids.isEmpty()) fetchScheduled = false
                    ids
                }
                if (batch.isEmpty()) break
                batch.chunked(QUERY_BATCH_LIMIT).forEach { fetchSnapshot(it) }
            }
        }
    }

    private suspend fun fetchSnapshot(userIds: List<String>) {
        val response = try {
            remote.query(userIds)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            return
        }
        synchronized(lock) {
            val watched = watchedLocked()
            val updated = _presence.value.toMutableMap()
            response.presence.forEach { (userId, entry) ->
                if (userId in watched && admitLocked(userId, response.seq, isSnapshot = true)) {
                    updated[userId] = entry.toDomain()
                }
            }
            if (updated != _presence.value) _presence.value = updated
        }
    }

    private fun onFrame(frame: TopicFrame) {
        try {
            when {
                frame.topic == ROSTER_TOPIC -> onRosterFrame(json.decodeFromJsonElement(RosterFrameDto.serializer(), frame.payload))
                frame.topic.startsWith(PRESENCE_PREFIX) ->
                    onPresenceFrame(json.decodeFromJsonElement(PresenceFrameDto.serializer(), frame.payload))
            }
        } catch (_: SerializationException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun onPresenceFrame(frame: PresenceFrameDto) {
        if (frame.type != PRESENCE_FRAME) return
        synchronized(lock) {
            if (frame.userId !in watchedLocked()) return
            if (!admitLocked(frame.userId, frame.seq, isSnapshot = false)) return
            val presence = frame.toDomain()
            if (_presence.value[frame.userId] != presence) {
                _presence.value = _presence.value + (frame.userId to presence)
            }
        }
    }

    private fun onRosterFrame(frame: RosterFrameDto) {
        if (frame.type != ROSTER_FRAME) return
        val event = when (frame.op) {
            JOIN -> frame.user?.toDomain()?.let { RosterEvent.Join(it, frame.seq) } ?: return
            LEAVE -> RosterEvent.Leave(frame.userId, frame.seq)
            else -> return
        }
        if (event is RosterEvent.Join) memory.remember(listOf(event.member))
        val needsSnapshot = synchronized(lock) {
            if (rosterOwners.isEmpty()) return
            if (ledger.apply(event)) _roster.value = ledger.members
            ledger.hasRoomForUnseen
        }
        if (needsSnapshot) refreshRoster()
    }

    private fun onResubscribed() {
        val hasRoster = synchronized(lock) {
            pending.addAll(watchedLocked())
            rosterOwners.isNotEmpty()
        }
        scheduleSnapshot()
        if (hasRoster) refreshRoster()
    }

    private fun seedOnlineLocked(userIds: List<String>, seq: Long?) {
        val watched = watchedLocked()
        val updated = _presence.value.toMutableMap()
        userIds.forEach { userId ->
            if (userId in watched && admitLocked(userId, seq, isSnapshot = true)) {
                updated[userId] = UserPresence.Online
            }
        }
        if (updated != _presence.value) _presence.value = updated
    }

    private fun admitLocked(userId: String, seq: Long?, isSnapshot: Boolean): Boolean {
        if (!admitsPresence(versions[userId], seq, isSnapshot)) return false
        if (seq != null) versions[userId] = seq
        return true
    }

    private fun watchedLocked(): Set<String> = watchers.values.flatMapTo(LinkedHashSet()) { it }

    private companion object {
        const val PRESENCE_TOPICS_OWNER = "presence"
        const val ROSTER_TOPICS_OWNER = "presence-roster"
        const val PRESENCE_PREFIX = "presence:"
        const val ROSTER_TOPIC = "online-roster"
        const val PRESENCE_FRAME = "presence"
        const val ROSTER_FRAME = "presence_roster"
        const val JOIN = "join"
        const val LEAVE = "leave"

        const val QUERY_BATCH_LIMIT = 200

        const val PRESENCE_TOPIC_LIMIT = 60

        const val ROSTER_LIMIT = 50

        val SNAPSHOT_COALESCING = 60.milliseconds

        fun presenceTopic(userId: String) = "$PRESENCE_PREFIX$userId"
    }
}
