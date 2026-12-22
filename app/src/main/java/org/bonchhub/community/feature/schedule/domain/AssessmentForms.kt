package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import kotlinx.coroutines.flow.Flow

interface AssessmentForms {
    fun gradedCredits(groupId: String): Flow<Set<String>>
}

fun assessmentSubjectKey(name: String): String =
    name.substringBefore('(')
        .lowercase()
        .replace('ё', 'е')
        .map { if (it.isLetterOrDigit()) it else ' ' }
        .joinToString("")
        .split(' ')
        .filter(String::isNotEmpty)
        .joinToString(" ")

fun List<Lesson>.withGradedCredits(graded: Set<String>): List<Lesson> {
    if (graded.isEmpty() || none { it.type == LessonType.CREDIT }) return this
    return map { it.withGradedCredit(graded) }
}

fun Lesson.withGradedCredit(graded: Set<String>): Lesson =
    if (type == LessonType.CREDIT && assessmentSubjectKey(subject) in graded) {
        copy(type = LessonType.GRADED_CREDIT)
    } else {
        this
    }
