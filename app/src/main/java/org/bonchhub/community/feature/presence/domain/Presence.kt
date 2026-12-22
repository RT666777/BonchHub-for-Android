package org.bonchhub.community.feature.presence.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.UniversityZone
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Immutable
data class UserPresence(val online: Boolean, val lastSeen: Instant?) {
    val isUnknown: Boolean get() = !online && lastSeen == null

    companion object {
        val Online = UserPresence(online = true, lastSeen = null)
    }
}

fun admitsPresence(known: Long?, seq: Long?, isSnapshot: Boolean): Boolean = when {
    seq == null || known == null -> true
    isSnapshot -> seq >= known
    else -> seq > known
}

fun <T> mergeOnlineRoster(current: List<T>, fetched: List<T>, id: (T) -> String): List<T> {
    val fetchedById = LinkedHashMap<String, T>()
    fetched.forEach { member -> fetchedById.putIfAbsent(id(member), member) }

    val seen = HashSet<String>()
    val kept = current.mapNotNull { member ->
        val memberId = id(member)
        val fresh = fetchedById[memberId] ?: return@mapNotNull null
        if (seen.add(memberId)) fresh else null
    }
    val newcomers = fetched.filter { seen.add(id(it)) }
    return newcomers + kept
}

sealed interface RosterEvent<out T> {
    val seq: Long

    data class Join<T>(val member: T, override val seq: Long) : RosterEvent<T>

    data class Leave(val userId: String, override val seq: Long) : RosterEvent<Nothing>
}

class OnlineRosterLedger<T>(
    limit: Int,
    private val id: (T) -> String,
) {
    val limit: Int = limit.coerceAtLeast(1)

    var members: List<T> = emptyList()
        private set

    var isTruncated: Boolean = false
        private set

    private var baseline: Long? = null
    private val versions = HashMap<String, Long>()
    private var pending: MutableList<RosterEvent<T>>? = null

    val hasRoomForUnseen: Boolean get() = isTruncated && members.size < limit

    fun beginSnapshot() {
        if (pending == null) pending = mutableListOf()
    }

    fun cancelSnapshot() {
        pending = null
    }

    fun applySnapshot(fetched: List<T>, seq: Long?): Boolean {
        val before = members
        val replay = pending.orEmpty().sortedBy { it.seq }
        pending = null

        members = mergeOnlineRoster(members, fetched, id)
        isTruncated = fetched.size >= limit
        trimToLimit()
        baseline = seq
        versions.clear()

        replay.forEach(::applyNow)
        return members != before
    }

    fun apply(event: RosterEvent<T>): Boolean {
        pending?.add(event)
        val before = members
        applyNow(event)
        return members != before
    }

    private fun applyNow(event: RosterEvent<T>) {
        val subject = when (event) {
            is RosterEvent.Join -> id(event.member)
            is RosterEvent.Leave -> event.userId
        }
        baseline?.let { if (event.seq <= it) return }
        versions[subject]?.let { if (event.seq <= it) return }
        versions[subject] = event.seq

        when (event) {
            is RosterEvent.Join -> {
                val index = members.indexOfFirst { id(it) == subject }
                members = if (index >= 0) {
                    members.toMutableList().also { it[index] = event.member }
                } else {
                    listOf(event.member) + members
                }
                trimToLimit()
            }

            is RosterEvent.Leave -> members = members.filterNot { id(it) == subject }
        }
    }

    private fun trimToLimit() {
        if (members.size > limit) {
            members = members.take(limit)
            isTruncated = true
        }
    }
}

data class RosterName(
    val id: String,
    val firstName: String,
    val lastName: String,
    val fallback: String,
)

fun onlineShortNames(members: List<RosterName>): Map<String, String> {
    val baseNames = members.associate { member ->
        member.id to member.firstName.trim().ifEmpty { member.fallback }
    }
    val occurrences = baseNames.values.groupingBy { it.lowercase() }.eachCount()

    return members.associate { member ->
        val name = baseNames.getValue(member.id)
        val initial = member.lastName.trim().firstOrNull()
        member.id to if ((occurrences[name.lowercase()] ?: 0) > 1 && initial != null) "$name $initial." else name
    }
}

sealed interface PresenceLabel {
    data object Online : PresenceLabel
    data object JustNow : PresenceLabel
    data class MinutesAgo(val minutes: Int) : PresenceLabel
    data class Today(val time: LocalTime) : PresenceLabel
    data class Yesterday(val time: LocalTime) : PresenceLabel
    data class OnDay(val date: LocalDate) : PresenceLabel
}

fun presenceLabel(presence: UserPresence?, now: Instant, zone: ZoneId = UniversityZone): PresenceLabel? {
    if (presence == null) return null
    if (presence.online) return PresenceLabel.Online
    val lastSeen = presence.lastSeen ?: return null

    val seconds = Duration.between(lastSeen, now).seconds.coerceAtLeast(0)
    if (seconds < 60) return PresenceLabel.JustNow
    if (seconds < 60 * 60) return PresenceLabel.MinutesAgo((seconds / 60).toInt())

    val seen = lastSeen.atZone(zone)
    val today = now.atZone(zone).toLocalDate()
    val time = seen.toLocalTime().withSecond(0).withNano(0)
    return when (seen.toLocalDate()) {
        today -> PresenceLabel.Today(time)
        today.minusDays(1) -> PresenceLabel.Yesterday(time)
        else -> PresenceLabel.OnDay(seen.toLocalDate())
    }
}
