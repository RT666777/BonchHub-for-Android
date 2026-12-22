package org.bonchhub.community.feature.teachers.domain

enum class TeachersScope { ALL, MY_GROUP }

fun scopedTeachers(
    directory: List<TeacherProfile>?,
    scope: TeachersScope,
    links: List<GroupTeacherLink>?,
    checkFoundNothing: Boolean,
): List<TeacherProfile>? = when (scope) {
    TeachersScope.ALL -> directory
    TeachersScope.MY_GROUP -> when {
        links != null -> {
            val ids = links.mapTo(HashSet()) { it.teacherId }
            directory?.filter { it.id in ids }
        }

        checkFoundNothing -> emptyList()
        else -> null
    }
}
