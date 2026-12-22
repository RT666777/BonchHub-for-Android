package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.Faculty
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

interface ScheduleRepository {
    fun observeLessons(groupId: String, from: LocalDate, to: LocalDate): Flow<List<Lesson>>

    fun observeLesson(lessonId: String): Flow<Lesson?>

    fun observeNote(lessonId: String): Flow<String?>

    suspend fun saveNote(lessonId: String, text: String)

    fun observeNotes(): Flow<Map<String, String>>

    fun observeNotedLessons(groupId: String, from: LocalDate, to: LocalDate): Flow<Set<String>>

    fun observeWeekFreshness(groupId: String): Flow<Map<LocalDate, Instant>>

    suspend fun refreshWeek(groupId: String, weekStart: LocalDate)

    fun observeFaculties(): Flow<List<Faculty>>

    suspend fun refreshFaculties()
}
