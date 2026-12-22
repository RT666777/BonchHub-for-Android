package org.bonchhub.community.feature.navigator.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import java.time.Duration
import java.time.LocalDateTime

@Immutable
data class NavigatorLessonContext(
    val current: Entry? = null,
    val next: Entry? = null,
) {
    @Immutable
    data class Entry(
        val lesson: Lesson,
        val place: MapPlace,
        val start: LocalDateTime,
        val end: LocalDateTime,
    )

    companion object {
        val Empty = NavigatorLessonContext()

        val LINGER: Duration = Duration.ofMinutes(20)

        fun of(
            lessons: List<Lesson>,
            now: LocalDateTime,
            place: (Lesson) -> MapPlace?,
        ): NavigatorLessonContext {
            val entries = lessons
                .asSequence()
                .filter { it.date == now.toLocalDate() }
                .mapNotNull { lesson ->
                    val start = lesson.startsAt ?: return@mapNotNull null
                    val end = lesson.endsAt ?: return@mapNotNull null
                    if (!end.isAfter(start)) return@mapNotNull null
                    val mapped = place(lesson) ?: return@mapNotNull null
                    Entry(lesson, mapped, start, end)
                }
                .sortedBy(Entry::start)
                .toList()

            return NavigatorLessonContext(
                current = entries.lastOrNull { !it.start.isAfter(now) && now.isBefore(it.end.plus(LINGER)) },
                next = entries.firstOrNull { it.start.isAfter(now) },
            )
        }
    }
}
