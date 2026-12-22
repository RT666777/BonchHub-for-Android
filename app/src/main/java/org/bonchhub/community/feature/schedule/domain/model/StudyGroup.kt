package org.bonchhub.community.feature.schedule.domain.model

data class StudyGroup(
    val id: String,
    val name: String,
)

data class Faculty(
    val name: String,
    val groups: List<StudyGroup>,
)
