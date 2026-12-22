package org.bonchhub.community.feature.calendarsync.domain

import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

const val CALENDAR_HORIZON_WEEKS = 30

val CALENDAR_REMINDER_CHOICES: List<Int?> = listOf(null, 5, 10, 15, 30, 60)

private const val DEFAULT_LESSON_MINUTES = 90L

private const val FINGERPRINT_VERSION = "1"

data class CalendarEventDraft(
    val title: String,
    val location: String,
    val description: String,
    val date: LocalDate,
    val start: LocalDateTime?,
    val end: LocalDateTime?,
    val reminderMinutes: Int?,
    val color: Int,
    val link: String,
) {
    val isAllDay: Boolean get() = start == null

    val fingerprint: String by lazy {
        val fields = listOf(
            FINGERPRINT_VERSION, title, location, description, date.toString(),
            start?.toString().orEmpty(), end?.toString().orEmpty(),
            reminderMinutes?.toString().orEmpty(), color.toString(), link,
        )
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(fields.joinToString("\u001F").toByteArray(Charsets.UTF_8))
        digest.take(FINGERPRINT_BYTES).joinToString("") { "%02x".format(it) }
    }
}

private const val FINGERPRINT_BYTES = 16

data class CalendarEventWords(
    val kinds: Map<LessonType, String>,
    val pairNumber: String,
    val teacher: String,
    val teachers: String,
    val group: String,
    val note: String,
    val footer: String,
)

class CalendarEventContext(
    val groupName: String,
    val reminderMinutes: Int?,
    val notes: Map<String, String>,
    val words: CalendarEventWords,
    val colorOf: (LessonType) -> Int,
    val linkOf: (LocalDate) -> String,
)

fun calendarEventTitle(lesson: Lesson, words: CalendarEventWords): String {
    val subject = lesson.cleanSubject
    val kind = words.kinds[lesson.type] ?: return subject
    return "$subject · $kind"
}

fun calendarTitle(groupName: String, prefix: String): String {
    val name = groupName.trim()
    return if (name.isEmpty()) prefix else "$prefix $name"
}

fun Lesson.toCalendarEvent(context: CalendarEventContext): CalendarEventDraft {
    val start = startsAt
    val end = start?.let { from -> endsAt?.takeIf { it.isAfter(from) } ?: from.plusMinutes(DEFAULT_LESSON_MINUTES) }
    return CalendarEventDraft(
        title = calendarEventTitle(this, context.words),
        location = formatRooms(rooms),
        description = calendarEventDescription(this, context),
        date = date,
        start = start,
        end = end,
        reminderMinutes = context.reminderMinutes,
        color = context.colorOf(type),
        link = context.linkOf(date),
    )
}

private val HOURS: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun lessonTimeRange(lesson: Lesson): String {
    val start = lesson.startTime ?: return ""
    val end = lesson.endTime?.takeIf { it.isAfter(start) } ?: return start.format(HOURS)
    return "${start.format(HOURS)}–${end.format(HOURS)}"
}

internal fun calendarEventDescription(lesson: Lesson, context: CalendarEventContext): String {
    val words = context.words
    val header = buildList {
        lesson.pairNumber.trim().takeIf { it.isNotEmpty() && it != "0" }
            ?.let { add(words.pairNumber.format(it)) }
        lessonTimeRange(lesson).takeIf(String::isNotEmpty)?.let(::add)
    }
    val lines = buildList {
        if (header.isNotEmpty()) add(header.joinToString(" · "))
        val teachers = lesson.teachers.map(String::trim).filter(String::isNotEmpty)
        if (teachers.isNotEmpty()) {
            add((if (teachers.size > 1) words.teachers else words.teacher).format(teachers.joinToString(", ")))
        }
        context.groupName.trim().takeIf(String::isNotEmpty)?.let { add(words.group.format(it)) }
        context.notes[lesson.id]?.trim()?.takeIf(String::isNotEmpty)?.let {
            add("")
            add(words.note.format(it))
        }
        add("")
        add(words.footer)
    }
    return lines.joinToString("\n")
}

fun calendarWeeks(firstMonday: LocalDate, termEnd: LocalDate?): List<LocalDate> {
    val horizon = firstMonday.plusWeeks(CALENDAR_HORIZON_WEEKS.toLong())
    var last = firstMonday.plusWeeks(1)
    if (termEnd != null && termEnd.isAfter(last)) last = termEnd.startOfStudyWeek()
    if (last.isAfter(horizon)) last = horizon
    return generateSequence(firstMonday) { it.plusWeeks(1) }.takeWhile { !it.isAfter(last) }.toList()
}

fun calendarWeekLessons(
    room: List<Lesson>?,
    roomFetchedAt: Instant?,
    snapshot: List<Lesson>?,
    snapshotFetchedAt: Instant?,
): List<Lesson>? = when {
    room != null && snapshot != null ->
        if (roomFetchedAt != null && snapshotFetchedAt != null && roomFetchedAt.isBefore(snapshotFetchedAt)) {
            val ids = snapshot.mapTo(HashSet()) { it.id }
            snapshot + room.filter { (it.type.isAssessment || it.type == LessonType.CONSULTATION) && it.id !in ids }
        } else {
            room
        }
    room != null -> room.takeIf { it.isNotEmpty() }
    else -> snapshot
}

data class CalendarPlan(
    val events: List<CalendarEventDraft>,
    val knownWeeks: Set<LocalDate>,
)

fun planCalendar(weeks: List<Pair<LocalDate, List<Lesson>?>>, context: CalendarEventContext): CalendarPlan {
    val known = HashSet<LocalDate>()
    val events = ArrayList<CalendarEventDraft>()
    weeks.forEach { (monday, lessons) ->
        if (lessons == null) return@forEach
        known += monday
        lessons.mapTo(events) { it.toCalendarEvent(context) }
    }
    return CalendarPlan(events, known)
}

data class ExistingCalendarEvent(
    val id: Long,
    val date: LocalDate,
    val fingerprint: String?,
)

data class CalendarChanges(
    val deletions: List<Long>,
    val insertions: List<CalendarEventDraft>,
) {
    val isEmpty: Boolean get() = deletions.isEmpty() && insertions.isEmpty()
}

fun reconcileCalendar(
    existing: List<ExistingCalendarEvent>,
    plan: CalendarPlan,
    firstMonday: LocalDate,
    groupChanged: Boolean,
): CalendarChanges {
    val wanted = HashMap<String, MutableList<CalendarEventDraft>>()
    plan.events.forEach { wanted.getOrPut(it.fingerprint) { ArrayList() } += it }

    val deletions = ArrayList<Long>()
    existing.sortedBy { it.id }.forEach { event ->
        if (event.date.isBefore(firstMonday)) return@forEach
        val match = if (groupChanged) null else event.fingerprint?.let { wanted[it] }
        if (!match.isNullOrEmpty()) {
            match.removeAt(match.lastIndex)
            return@forEach
        }
        if (groupChanged || event.date.startOfStudyWeek() in plan.knownWeeks) deletions += event.id
    }
    val remaining = wanted.mapValues { it.value.size }.toMutableMap()
    val insertions = plan.events.filter { draft ->
        val left = remaining[draft.fingerprint] ?: 0
        if (left > 0) remaining[draft.fingerprint] = left - 1
        left > 0
    }
    return CalendarChanges(deletions, insertions)
}
