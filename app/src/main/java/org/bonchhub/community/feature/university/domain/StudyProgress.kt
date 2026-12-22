package org.bonchhub.community.feature.university.domain

import androidx.compose.runtime.Immutable

@Immutable
data class StudyProgress(
    val course: Int? = null,
    val semester: Int? = null,
)
