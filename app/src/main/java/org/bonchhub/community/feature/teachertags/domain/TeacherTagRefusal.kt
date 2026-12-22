package org.bonchhub.community.feature.teachertags.domain

sealed interface TeacherTagRefusal {
    data class LimitReached(val limit: TeacherTagLimitReached) : TeacherTagRefusal

    data class InvalidTitle(val problem: TeacherTagTitle.Problem) : TeacherTagRefusal

    data class TitleBlocked(val title: String) : TeacherTagRefusal

    data object TagNotFound : TeacherTagRefusal

    data object DuplicateTitle : TeacherTagRefusal

    data class Refused(val message: String) : TeacherTagRefusal

    data object SignInRequired : TeacherTagRefusal

    data object Unavailable : TeacherTagRefusal
}

class TeacherTagRefusedException(val refusal: TeacherTagRefusal) : Exception(refusal.toString())
