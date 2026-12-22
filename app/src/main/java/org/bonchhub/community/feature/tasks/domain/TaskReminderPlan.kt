package org.bonchhub.community.feature.tasks.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.UniversityZone
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@Immutable
data class TaskReminderMoment(val clientId: String, val at: Instant, val isSnooze: Boolean)

object TaskReminderPlan {
    fun moments(
        tasks: Collection<TaskItem>,
        snoozes: Map<String, Instant>,
        zone: ZoneId = UniversityZone,
    ): List<TaskReminderMoment> = buildList {
        for (task in tasks) {
            if (task.isCompleted) continue
            task.reminder.fireAt(task.due, zone)?.let { add(TaskReminderMoment(task.clientId, it, isSnooze = false)) }
            snoozes[task.clientId]?.let { add(TaskReminderMoment(task.clientId, it, isSnooze = true)) }
        }
    }.sortedWith(compareBy(TaskReminderMoment::at).thenBy(TaskReminderMoment::clientId))

    fun due(
        tasks: Collection<TaskItem>,
        snoozes: Map<String, Instant>,
        since: Instant,
        now: Instant,
        zone: ZoneId = UniversityZone,
    ): List<TaskReminderMoment> =
        moments(tasks, snoozes, zone)
            .filter { it.at > since && it.at <= now }
            .groupBy(TaskReminderMoment::clientId)
            .map { (_, moments) -> moments.last() }
            .sortedBy(TaskReminderMoment::at)

    fun carryChecks(tasks: Collection<TaskItem>, zone: ZoneId = UniversityZone): List<Instant> =
        tasks.filter { !it.isCompleted && it.carriesOver }
            .mapNotNull { it.lesson?.endsAt(zone)?.plus(CARRY_GRACE) }
            .sorted()

    fun carryCheckDue(tasks: Collection<TaskItem>, since: Instant, now: Instant, zone: ZoneId = UniversityZone): Boolean =
        carryChecks(tasks, zone).any { it > since && it <= now }

    fun next(
        tasks: Collection<TaskItem>,
        snoozes: Map<String, Instant>,
        now: Instant,
        zone: ZoneId = UniversityZone,
    ): Instant? = listOfNotNull(
        moments(tasks, snoozes, zone).firstOrNull { it.at > now }?.at,
        carryChecks(tasks, zone).firstOrNull { it > now },
    ).minOrNull()

    fun alarmAt(target: Instant, now: Instant): Instant {
        val left = Duration.between(now, target)
        return if (left <= FINAL_LEG) target else now.plus(left.dividedBy(2))
    }

    val FINAL_LEG: Duration = Duration.ofMinutes(15)

    val CARRY_GRACE: Duration = Duration.ofMinutes(3)
}
