package org.bonchhub.community.feature.tasks.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import org.bonchhub.community.core.time.UniversityZone
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

@Immutable
sealed interface TaskSection {
    val key: String

    data object Overdue : TaskSection { override val key = "overdue" }
    data object Today : TaskSection { override val key = "today" }
    data object Tomorrow : TaskSection { override val key = "tomorrow" }
    data object ThisWeek : TaskSection { override val key = "week" }
    data object Later : TaskSection { override val key = "later" }

    data object NoDate : TaskSection { override val key = "none" }

    data class Subject(val subjectKey: String, val title: String) : TaskSection {
        override val key = "subject-$subjectKey"
    }

    data object Completed : TaskSection { override val key = "completed" }
}

@Immutable
data class TaskListOptions(
    val grouping: Grouping = Grouping.BY_DUE,
    val showsCompleted: Boolean = true,
    val onlyLessonTasks: Boolean = false,
) {
    enum class Grouping { BY_DUE, BY_SUBJECT }
}

@Immutable
data class TaskListSection(val section: TaskSection, val taskIds: List<String>)

object TaskBuckets {
    fun isOverdue(task: TaskItem, now: Instant, zone: ZoneId = UniversityZone): Boolean {
        if (task.isCompleted) return false
        val moment = task.dueMoment(zone) ?: return false
        if (task.due.isAllDay) {
            return moment.atZone(zone).toLocalDate() < now.atZone(zone).toLocalDate()
        }
        return moment < now
    }

    fun section(task: TaskItem, now: Instant, zone: ZoneId = UniversityZone): TaskSection {
        if (task.isCompleted) return TaskSection.Completed
        val moment = task.dueMoment(zone) ?: return TaskSection.NoDate
        if (isOverdue(task, now, zone)) return TaskSection.Overdue
        val today = now.atZone(zone).toLocalDate()
        val day = moment.atZone(zone).toLocalDate()
        return when {
            day == today -> TaskSection.Today
            day == today.plusDays(1) -> TaskSection.Tomorrow
            day < today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) -> TaskSection.ThisWeek
            else -> TaskSection.Later
        }
    }

    fun sections(
        tasks: Collection<TaskItem>,
        options: TaskListOptions,
        now: Instant,
        searchText: String = "",
        zone: ZoneId = UniversityZone,
    ): List<TaskListSection> {
        val visible = tasks
            .filter { task -> !options.onlyLessonTasks || task.lesson != null }
            .filterBySearch(SearchQuery.of(searchText)) { task ->
                listOf(task.title, task.notes, task.lesson?.subject)
            }

        val open = LinkedHashMap<TaskSection, MutableList<TaskItem>>()
        val completed = mutableListOf<TaskItem>()
        for (task in visible) {
            if (task.isCompleted) {
                completed += task
                continue
            }
            val section = when (options.grouping) {
                TaskListOptions.Grouping.BY_DUE -> section(task, now, zone)
                TaskListOptions.Grouping.BY_SUBJECT -> task.lesson
                    ?.let { TaskSection.Subject(subjectKey(it.subject), it.subject) }
                    ?: TaskSection.NoDate
            }
            open.getOrPut(section, ::mutableListOf) += task
        }

        val order: List<TaskSection> = when (options.grouping) {
            TaskListOptions.Grouping.BY_DUE -> DueOrder
            TaskListOptions.Grouping.BY_SUBJECT -> open.keys.filterIsInstance<TaskSection.Subject>()
                .sortedWith(
                    compareBy<TaskSection.Subject> { subject ->
                        open[subject].orEmpty().mapNotNull { it.dueMoment(zone) }.minOrNull() ?: Instant.MAX
                    }.thenBy { it.title },
                ) + TaskSection.NoDate
        }

        val result = order.mapNotNull { section ->
            open[section]?.takeIf { it.isNotEmpty() }?.let { items ->
                TaskListSection(section, items.sortedWith(orderComparator(zone)).map(TaskItem::clientId))
            }
        }.toMutableList()
        if (options.showsCompleted && completed.isNotEmpty()) {
            val sorted = completed.sortedWith(
                compareByDescending<TaskItem> { it.completedAt }.thenBy(TaskItem::clientId),
            )
            result += TaskListSection(TaskSection.Completed, sorted.map(TaskItem::clientId))
        }
        return result
    }

    fun orderComparator(zone: ZoneId = UniversityZone): Comparator<TaskItem> =
        compareBy<TaskItem> { it.dueMoment(zone) ?: Instant.MAX }
            .thenBy(TaskItem::createdAt)
            .thenBy(TaskItem::clientId)

    fun nextBoundary(after: Instant, tasks: Collection<TaskItem>, zone: ZoneId = UniversityZone): Instant {
        val tomorrow = after.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        val nextDue = tasks.asSequence()
            .filter { !it.isCompleted && !it.due.isAllDay }
            .mapNotNull { it.dueMoment(zone) }
            .filter { it > after }
            .minOrNull()
        return if (nextDue != null && nextDue < tomorrow) nextDue else tomorrow
    }

    fun badges(
        tasks: Collection<TaskItem>,
        now: Instant,
        zone: ZoneId = UniversityZone,
    ): Pair<Map<TaskLessonKey, LessonTaskBadge>, MenuTaskBadge> {
        val lessons = HashMap<TaskLessonKey, LessonTaskBadge>()
        var dueToday = 0
        var overdue = 0
        val endOfToday = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        for (task in tasks) {
            if (task.isCompleted) continue
            val late = isOverdue(task, now, zone)
            val moment = task.dueMoment(zone)
            when {
                late -> overdue++
                moment != null && moment < endOfToday -> dueToday++
            }
            task.lesson?.key?.let { key ->
                val badge = lessons[key] ?: LessonTaskBadge(0, false)
                lessons[key] = LessonTaskBadge(badge.open + 1, badge.hasOverdue || late, badge.hasShared || task.isShared)
            }
        }
        return lessons to MenuTaskBadge(dueToday, overdue)
    }

    fun lessonTasks(tasks: Collection<TaskItem>, key: TaskLessonKey): List<TaskItem> =
        tasks.filter { it.lesson?.key == key }
            .sortedWith(compareBy<TaskItem> { it.isCompleted }.thenBy(TaskItem::createdAt).thenBy(TaskItem::clientId))

    private val DueOrder = listOf(
        TaskSection.Overdue,
        TaskSection.Today,
        TaskSection.Tomorrow,
        TaskSection.ThisWeek,
        TaskSection.Later,
        TaskSection.NoDate,
    )

    internal fun rank(section: TaskSection): Int = when (section) {
        TaskSection.Completed -> Int.MAX_VALUE
        is TaskSection.Subject -> DueOrder.size - 1
        else -> DueOrder.indexOf(section)
    }
}
