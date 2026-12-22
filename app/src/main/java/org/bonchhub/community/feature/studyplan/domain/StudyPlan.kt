package org.bonchhub.community.feature.studyplan.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.feature.schedule.domain.assessmentSubjectKey
import java.time.Instant

@Immutable
data class StudyPlan(
    val semesters: List<StudyPlanSemester>,
    val isGroupWide: Boolean,
    val updatedAt: Instant?,
    val groupId: String? = null,
)

@Immutable
data class StudyPlanSemester(
    val course: Int,
    val semester: Int,
    val subjects: List<StudyPlanSubject>,
) {
    val id: String get() = "${course}_$semester"
}

@Immutable
data class StudyPlanSubject(
    val code: String,
    val name: String,
    val hoursTotal: Int?,
    val hoursAudit: Int?,
    val controls: List<ControlForm>,
) {
    val id: String get() = "${code}_$name"
}

fun StudyPlan.gradedCreditSubjects(): Set<String> {
    val forms = mutableMapOf<String, MutableSet<ControlForm>>()
    semesters.forEach { semester ->
        semester.subjects.forEach { subject ->
            val credits = subject.controls.filter { it == ControlForm.CREDIT || it == ControlForm.GRADED_CREDIT }
            if (credits.isEmpty()) return@forEach
            forms.getOrPut(assessmentSubjectKey(subject.name)) { mutableSetOf() } += credits
        }
    }
    return forms.filterValues { it == setOf(ControlForm.GRADED_CREDIT) }.keys
}
