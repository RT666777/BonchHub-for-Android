package org.bonchhub.community.feature.teacherchats.domain

sealed interface TeacherMessagingRoute {
    data class Thread(val threadId: String) : TeacherMessagingRoute

    data class Compose(val recipient: TeacherRecipient) : TeacherMessagingRoute

    data object Unavailable : TeacherMessagingRoute

    data object Unknown : TeacherMessagingRoute
}

fun teacherMessagingRoute(
    teacherId: Int,
    fullName: String,
    threads: List<TeacherThread>,
    recipients: List<TeacherRecipient>?,
): TeacherMessagingRoute {
    threads.firstOrNull { it.counterparty.teacherId == teacherId }?.let { return TeacherMessagingRoute.Thread(it.id) }

    val person = PersonName.parse(fullName)
    if (person != null) {
        threads.filter { thread -> PersonName.parse(thread.counterparty.displayName)?.let(person::isSamePerson) == true }
            .singleOrNull()
            ?.let { return TeacherMessagingRoute.Thread(it.id) }
    }

    if (recipients.isNullOrEmpty()) return TeacherMessagingRoute.Unknown
    if (person == null) return TeacherMessagingRoute.Unavailable
    return recipients.filter { recipient -> PersonName.parse(recipient.name)?.let(person::isSamePerson) == true }
        .singleOrNull()
        ?.let(TeacherMessagingRoute::Compose)
        ?: TeacherMessagingRoute.Unavailable
}
