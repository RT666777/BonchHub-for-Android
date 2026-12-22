package org.bonchhub.community.feature.studyplan.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import kotlin.math.floor

@Immutable
sealed interface StudyPlanCourseFilter {
    fun includes(semester: StudyPlanSemester): Boolean

    data object All : StudyPlanCourseFilter {
        override fun includes(semester: StudyPlanSemester): Boolean = true
    }

    data class Course(val course: Int) : StudyPlanCourseFilter {
        override fun includes(semester: StudyPlanSemester): Boolean = semester.course == course
    }
}

enum class StudyPlanControlFilter {
    ANY,
    EXAM,
    CREDIT,
    COURSEWORK,
    ;

    fun matches(subject: StudyPlanSubject): Boolean = when (this) {
        ANY -> true
        EXAM -> ControlForm.EXAM in subject.controls
        CREDIT -> ControlForm.CREDIT in subject.controls || ControlForm.GRADED_CREDIT in subject.controls
        COURSEWORK ->
            ControlForm.COURSE_PROJECT in subject.controls || ControlForm.COURSE_WORK in subject.controls
    }
}

enum class StudyPlanSemesterStage { PAST, CURRENT, UPCOMING }

@Immutable
data class StudyPlanPosition(val course: Int, val semester: Int) {
    fun stage(of: StudyPlanSemester): StudyPlanSemesterStage {
        val other = of.course to of.semester
        val current = course to semester
        return when {
            other == current -> StudyPlanSemesterStage.CURRENT
            compareValuesBy(other, current, { it.first }, { it.second }) < 0 -> StudyPlanSemesterStage.PAST
            else -> StudyPlanSemesterStage.UPCOMING
        }
    }
}

@Immutable
data class StudyPlanSummary(
    val disciplineCount: Int,
    val examCount: Int,
    val creditCount: Int,
    val courseworkCount: Int,
    val hoursTotal: Int,
) {
    companion object {
        fun of(semesters: List<StudyPlanSemester>): StudyPlanSummary {
            val subjects = semesters.flatMap { it.subjects }
            return StudyPlanSummary(
                disciplineCount = subjects.map { it.name.searchable() }.toSet().size,
                examCount = subjects.count(StudyPlanControlFilter.EXAM::matches),
                creditCount = subjects.count(StudyPlanControlFilter.CREDIT::matches),
                courseworkCount = subjects.sumOf { subject ->
                    subject.controls.count { it == ControlForm.COURSE_PROJECT || it == ControlForm.COURSE_WORK }
                },
                hoursTotal = subjects.sumOf { it.hoursTotal ?: 0 },
            )
        }
    }
}

@Immutable
data class StudyPlanProgress(
    val total: Int,
    val passed: Int,
    val includesCurrent: Boolean,
    val fraction: Double,
) {
    val isFinished: Boolean get() = total > 0 && passed == total
    val isAhead: Boolean get() = passed == 0 && !includesCurrent

    val percent: Int get() = floor(fraction * PERCENT).toInt()

    companion object {
        fun of(
            semesters: List<StudyPlanSemester>,
            position: StudyPlanPosition,
            currentFraction: Double?,
        ): StudyPlanProgress {
            val stages = semesters.map(position::stage)
            val passed = stages.count { it == StudyPlanSemesterStage.PAST }
            val includesCurrent = StudyPlanSemesterStage.CURRENT in stages
            val partial = if (includesCurrent) (currentFraction ?: 0.0).coerceIn(0.0, 1.0) else 0.0
            return StudyPlanProgress(
                total = semesters.size,
                passed = passed,
                includesCurrent = includesCurrent,
                fraction = if (semesters.isEmpty()) 0.0 else (passed + partial) / semesters.size,
            )
        }
    }
}

fun initialCourseFilter(courses: List<Int>, position: StudyPlanPosition?): StudyPlanCourseFilter {
    val course = position?.course
    return if (courses.size > 1 && course != null && course in courses) {
        StudyPlanCourseFilter.Course(course)
    } else {
        StudyPlanCourseFilter.All
    }
}

fun StudyPlanCourseFilter.reconciledWith(courses: List<Int>): StudyPlanCourseFilter =
    if (this is StudyPlanCourseFilter.Course && course !in courses) StudyPlanCourseFilter.All else this

fun StudyPlanSubject.matches(query: String): Boolean = SearchQuery.of(query).matches(name, code)

fun searchedSubjects(semesters: List<StudyPlanSemester>, query: String): Set<StudyPlanSubject> =
    semesters.flatMap { it.subjects }
        .filterBySearch(SearchQuery.of(query)) { listOf(it.name, it.code) }
        .toSet()

fun StudyPlanSemester.filtered(isIncluded: (StudyPlanSubject) -> Boolean): StudyPlanSemester =
    copy(subjects = subjects.filter(isIncluded))

private fun String.searchable(): String = lowercase().replace('ё', 'е')

private const val PERCENT = 100
