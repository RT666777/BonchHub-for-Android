package org.bonchhub.community.feature.schedule.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Entity(
    tableName = "lessons",
    indices = [Index(value = ["groupId", "date"])],
)
data class LessonEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val date: LocalDate,
    val pairNumber: String,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val subject: String,
    val type: String,
    val teachers: String,
    val rooms: String,
)

@Entity(tableName = "week_sync", primaryKeys = ["groupId", "weekStart"])
data class WeekSyncEntity(
    val groupId: String,
    val weekStart: LocalDate,
    val fetchedAt: Instant,
)

@Entity(
    tableName = "study_groups",
    indices = [Index(value = ["facultyName"])],
)
data class StudyGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val facultyName: String,
    val sortIndex: Int,
)

@Entity(tableName = "lesson_notes")
data class LessonNoteEntity(
    @PrimaryKey val lessonId: String,
    val text: String,
    val updatedAt: Instant,
)
