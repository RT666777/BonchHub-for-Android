package org.bonchhub.community.feature.teachers.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import java.time.LocalDate

@Immutable
data class TeacherProfile(
    val id: Int,
    val fullName: String,
    val department: String,
    val avatarUrl: String?,
    val about: String?,
    val phone: String?,
    val email: String?,
    val subjects: List<String>,
    val rating: Double,
    val reviewCount: Int,
) {
    val isUnrated: Boolean get() = reviewCount == 0
}

@Immutable
data class TeacherReview(
    val id: Int,
    val authorName: String,
    val rating: Int,
    val date: LocalDate,
    val text: String,
    val isEdited: Boolean = false,
)

@Immutable
data class GroupTeacherLink(
    val teacherId: Int,
    val subjects: List<String>,
    val lessonCount: Int,
)

enum class TeacherSort {
    NAME_ASC,
    NAME_DESC,
    RATING_DESC,
    RATING_ASC,
    REVIEWS_DESC,
    ;

    fun sort(teachers: List<TeacherProfile>): List<TeacherProfile> {
        val byName = compareBy<TeacherProfile> { it.fullName }
        return when (this) {
            NAME_ASC -> teachers.sortedWith(byName)
            NAME_DESC -> teachers.sortedWith(byName.reversed())
            RATING_DESC -> teachers.sortedWith(
                compareBy<TeacherProfile> { it.isUnrated }
                    .thenByDescending { it.rating }
                    .thenByDescending { it.reviewCount }
                    .then(byName),
            )

            RATING_ASC -> teachers.sortedWith(
                compareBy<TeacherProfile> { it.isUnrated }
                    .thenBy { it.rating }
                    .thenBy { it.reviewCount }
                    .then(byName),
            )

            REVIEWS_DESC -> teachers.sortedWith(
                compareBy<TeacherProfile> { it.isUnrated }
                    .thenByDescending { it.reviewCount }
                    .thenByDescending { it.rating }
                    .then(byName),
            )
        }
    }
}

fun singleTeacherOrNull(candidates: List<TeacherProfile>?): TeacherProfile? =
    candidates?.singleOrNull()

fun List<TeacherProfile>.matching(query: String): List<TeacherProfile> =
    filterBySearch(SearchQuery.of(query)) { listOf(it.fullName) }
