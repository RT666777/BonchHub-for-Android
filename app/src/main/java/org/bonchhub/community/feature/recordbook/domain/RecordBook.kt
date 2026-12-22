package org.bonchhub.community.feature.recordbook.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.academic.ControlForm
import java.time.LocalDate

@Immutable
data class RecordBook(
    val semesters: List<RecordBookSemester>,
    val averageGrade: Double?,
    val gradedCount: Int,
)

@Immutable
data class RecordBookSemester(
    val course: Int,
    val semester: Int,
    val entries: List<RecordBookEntry>,
    val averageGrade: Double?,
) {
    val id: String get() = "${course}_$semester"
}

@Immutable
data class RecordBookEntry(
    val name: String,
    val hours: Int?,
    val control: ControlForm,
    val grade: String,
    val gradeValue: Int?,
    val teachers: List<RecordBookTeacher>,
    val date: LocalDate?,
) {
    val id: String get() = "${name}_${date ?: ""}_$grade"

    val isPending: Boolean get() = grade.isBlank()
}

@Immutable
data class RecordBookTeacher(
    val name: String,
    val teacherId: Int?,
)

fun List<RecordBookEntry>.averageGrade(): Double? {
    val values = mapNotNull { it.gradeValue }
    return if (values.isEmpty()) null else values.sum().toDouble() / values.size
}
