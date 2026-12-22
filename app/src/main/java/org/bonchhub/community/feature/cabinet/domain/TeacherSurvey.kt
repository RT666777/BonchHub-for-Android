package org.bonchhub.community.feature.cabinet.domain

import androidx.compose.runtime.Immutable

@Immutable
data class TeacherSurvey(val entries: List<TeacherSurveyEntry>) {
    val waiting: Int get() = entries.count { !it.isDone }

    val done: Int get() = entries.size - waiting
}

@Immutable
data class TeacherSurveyEntry(
    val term: String,
    val subject: String,
    val teacher: String,
    val isDone: Boolean,
)
