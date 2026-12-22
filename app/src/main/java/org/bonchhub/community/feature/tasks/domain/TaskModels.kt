package org.bonchhub.community.feature.tasks.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.time.parseLessonTime
import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Immutable
data class TaskItem(
    val clientId: String,
    val serverId: Long?,
    val title: String,
    val notes: String?,
    val due: TaskDue,
    val reminder: TaskReminder,
    val completedAt: Instant?,
    val createdAt: Instant,
    val version: Int,
    val carryOver: Boolean = false,
    val shared: TaskShared? = null,
) {
    val isCompleted: Boolean get() = completedAt != null

    val isShared: Boolean get() = shared != null

    val carriesOver: Boolean get() = carryOver && due is TaskDue.OnLesson

    fun withCarryRule(): TaskItem = when {
        shared != null && carryOver -> copy(carryOver = false)
        carryOver && due !is TaskDue.OnLesson -> copy(carryOver = false)
        else -> this
    }

    fun personalEditOf(after: TaskItem): TaskItem =
        if (shared == null) after else copy(reminder = after.reminder, completedAt = after.completedAt)

    fun dueMoment(zone: ZoneId = UniversityZone): Instant? = due.moment(zone)

    val lesson: TaskLessonLink? get() = (due as? TaskDue.OnLesson)?.link
}

@Immutable
sealed interface TaskDue {
    data object None : TaskDue

    data class Day(val date: LocalDate) : TaskDue

    data class Moment(val at: Instant) : TaskDue

    data class OnLesson(val link: TaskLessonLink) : TaskDue

    fun moment(zone: ZoneId = UniversityZone): Instant? = when (this) {
        None -> null
        is Day -> date.atStartOfDay(zone).toInstant()
        is Moment -> at
        is OnLesson -> link.startsAt
    }

    val isAllDay: Boolean get() = this is Day
}

@Immutable
data class TaskLessonLink(
    val groupId: Long,
    val groupName: String?,
    val day: LocalDate,
    val pairNumber: String,
    val subject: String,
    val type: String,
    val timeStart: String,
    val timeEnd: String?,
    val room: String?,
    val teacher: String?,
    val startsAt: Instant,
    val state: State,
    val movedFrom: Origin?,
) {
    enum class State(val wireName: String) {
        OK("ok"),

        MOVED("moved"),

        CANCELLED("cancelled"),
        ;

        companion object {
            fun of(wire: String?): State = entries.firstOrNull { it.wireName == wire } ?: OK
        }
    }

    @Immutable
    data class Origin(val day: LocalDate, val pairNumber: String, val timeStart: String?)

    val key: TaskLessonKey
        get() = TaskLessonKey(groupId, day, pairNumber, subject, type)

    val startTime: LocalTime? get() = parseLessonTime(timeStart)

    fun endsAt(zone: ZoneId = UniversityZone): Instant {
        val start = day.atTime(startTime ?: LocalTime.MIDNIGHT).atZone(zone).toInstant()
        val end = parseLessonTime(timeEnd)?.let { day.atTime(it).atZone(zone).toInstant() }
        return end?.takeIf { it > start } ?: start.plus(PairLength)
    }
}

private val PairLength: Duration = Duration.ofMinutes(95)

@Immutable
sealed interface TaskReminder {
    val wireName: String

    data object None : TaskReminder {
        override val wireName = "none"
    }

    data object HourBefore : TaskReminder {
        override val wireName = "hour_before"
    }

    data object Morning : TaskReminder {
        override val wireName = "morning"
    }

    data object EveningBefore : TaskReminder {
        override val wireName = "evening_before"
    }

    data class At(val at: Instant) : TaskReminder {
        override val wireName = "custom"
    }

    fun fireAt(due: TaskDue, zone: ZoneId = UniversityZone): Instant? {
        val moment = due.moment(zone)
        return when (this) {
            None -> null
            is At -> at
            HourBefore -> if (moment == null || due.isAllDay) null else moment.minusSeconds(SECONDS_PER_HOUR)
            Morning -> moment?.atZone(zone)?.toLocalDate()?.atTime(MORNING_HOUR, 0)?.atZone(zone)?.toInstant()
            EveningBefore -> moment?.atZone(zone)?.toLocalDate()?.minusDays(1)
                ?.atTime(EVENING_HOUR, 0)?.atZone(zone)?.toInstant()
        }
    }

    companion object {
        const val MORNING_HOUR = 9
        const val EVENING_HOUR = 18
        private const val SECONDS_PER_HOUR = 3600L

        fun of(wire: String?, at: Instant?): TaskReminder = when (wire) {
            HourBefore.wireName -> HourBefore
            Morning.wireName -> Morning
            EveningBefore.wireName -> EveningBefore
            "custom" -> at?.let(::At) ?: None
            else -> None
        }
    }
}

@Immutable
data class TaskShared(
    val postId: Long,
    val groupId: Long,
    val authorName: String?,
    val authorRole: String?,
    val subgroup: Int?,
    val attachments: List<GroupAttachment>,
    val canEdit: Boolean,
) {
    val photoCount: Int get() = attachments.count(GroupAttachment::isPhoto)
    val fileCount: Int get() = attachments.size - photoCount
}

@Immutable
data class LessonTaskBadge(val open: Int, val hasOverdue: Boolean, val hasShared: Boolean = false)

@Immutable
data class MenuTaskBadge(val dueToday: Int, val overdue: Int) {
    val total: Int get() = dueToday + overdue

    companion object {
        val Empty = MenuTaskBadge(0, 0)
    }
}

object TaskLimits {
    const val TITLE_MAX_LENGTH = 500
    const val NOTES_MAX_LENGTH = 4000
}
