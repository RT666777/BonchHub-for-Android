package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WhenFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.forLanguageTag("ru-RU"))

fun lessonWhenText(day: LocalDate, timeStart: String): String = "${WhenFormatter.format(day)}, $timeStart"

fun feedLessonOf(link: TaskLessonLink): FeedLesson = FeedLesson(
    subject = link.subject,
    kind = link.type,
    time = lessonWhenText(link.day, link.timeStart),
    room = link.room.orEmpty(),
)

fun upcomingFeedLessons(links: List<TaskLessonLink>, limit: Int = FEED_LESSON_CANDIDATES): List<FeedLesson> =
    links.take(limit).map(::feedLessonOf)
