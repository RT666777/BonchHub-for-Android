package org.bonchhub.community.core.academic

enum class ControlForm {
    EXAM,
    CREDIT,
    GRADED_CREDIT,
    COURSE_PROJECT,
    COURSE_WORK,
    UNKNOWN,
    ;

    companion object {
        fun fromZachetkaControl(control: String, hasNumericGrade: Boolean): ControlForm =
            when (control.trim().lowercase()) {
                "exam" -> EXAM
                "zachet" -> if (hasNumericGrade) GRADED_CREDIT else CREDIT
                else -> UNKNOWN
            }
    }
}
