package org.bonchhub.community.feature.lesson.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.lesson.domain.LessonAttendanceState
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.tasks.ui.TaskRowModel
import org.bonchhub.community.feature.teachers.domain.TeacherProfile

@Immutable
data class LessonTeacher(
    val name: String,
    val profile: TeacherProfile?,
) {
    val displayName: String get() = profile?.fullName?.takeIf { it.isNotBlank() } ?: name
}

@Immutable
data class LessonDetailUiState(
    val lessonId: String? = null,
    val lesson: Lesson? = null,
    val isMissing: Boolean = false,
    val hasAccount: Boolean = false,
    val isToday: Boolean = false,
    val teachers: List<LessonTeacher> = emptyList(),
    val attendance: LessonAttendanceState = LessonAttendanceState.Silent,
    val isMarking: Boolean = false,
    val photos: List<RoomPhoto>? = null,
    val isUploadingPhoto: Boolean = false,
    val photoSubmitted: Boolean = false,
    val note: String = "",
    val noteLoaded: Boolean = false,
    val roomIsOnTheMap: Boolean = false,
) {
    val room: String get() = lesson?.let { formatRooms(it.rooms) }.orEmpty()
}

fun seedLessonState(lesson: Lesson): LessonDetailUiState = LessonDetailUiState(
    lessonId = lesson.id,
    lesson = lesson,
    teachers = lesson.teachers.map { LessonTeacher(name = it, profile = null) },
)

sealed interface LessonDetailEvent {
    data object Marked : LessonDetailEvent

    data class MarkRefused(val message: String?) : LessonDetailEvent

    data object MarkFailed : LessonDetailEvent

    data object PhotoSent : LessonDetailEvent

    data object PhotoRejected : LessonDetailEvent

    data object PhotoFailed : LessonDetailEvent
}

@Immutable
data class LessonTasks(
    val lessonId: String,
    val rows: List<TaskRowModel>,
)
