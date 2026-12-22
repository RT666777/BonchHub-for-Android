package org.bonchhub.community.feature.schedule.domain.model

enum class LessonType {
    LECTURE,
    PRACTICE,
    LAB,
    EXAM,
    CREDIT,
    GRADED_CREDIT,
    CONSULTATION,
    OTHER,
    ;

    val isAssessment: Boolean get() = this == EXAM || this == CREDIT || this == GRADED_CREDIT

    companion object {
        fun fromRawServerType(raw: String): LessonType {
            val normalized = raw.lowercase().replace('ё', 'е')
            return when {
                normalized.contains("лекция") -> LECTURE
                normalized.contains("практич") -> PRACTICE
                normalized.contains("лаборатор") -> LAB
                normalized.contains("консультация") -> CONSULTATION
                normalized.contains("зачет") &&
                    (normalized.contains("оценк") || normalized.contains("диф")) -> GRADED_CREDIT
                normalized.contains("зачет") -> CREDIT
                normalized.contains("экзамен") -> EXAM
                else -> OTHER
            }
        }
    }
}
