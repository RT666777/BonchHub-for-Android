package org.bonchhub.community.feature.profile.domain

import androidx.compose.runtime.Immutable

object ProfileLimits {
    const val MAX_NAME_LENGTH = 30
    const val MAX_STATUS_LENGTH = 30
    const val MAX_ABOUT_LENGTH = 70
    const val MAX_AVATAR_BYTES = 10 * 1024 * 1024
}

@Immutable
data class ProfileDraft(
    val firstName: String = "",
    val lastName: String = "",
    val status: String = "",
    val about: String = "",
) {
    fun trimmed(): ProfileDraft = ProfileDraft(
        firstName = firstName.trim(),
        lastName = lastName.trim(),
        status = status.trim(),
        about = about.trim(),
    )

    fun changesFrom(saved: ProfileDraft): ProfileChanges {
        val next = trimmed()
        val previous = saved.trimmed()
        return ProfileChanges(
            firstName = next.firstName.takeIf { it != previous.firstName },
            lastName = next.lastName.takeIf { it != previous.lastName },
            status = next.status.takeIf { it != previous.status },
            about = next.about.takeIf { it != previous.about },
        )
    }
}

@Immutable
data class ProfileChanges(
    val firstName: String? = null,
    val lastName: String? = null,
    val status: String? = null,
    val about: String? = null,
) {
    val isEmpty: Boolean
        get() = firstName == null && lastName == null && status == null && about == null
}

enum class ProfileProblem { NAME_MISSING, SURNAME_MISSING, NAME_TOO_LONG, TEXT_TOO_LONG }

fun profileProblem(draft: ProfileDraft): ProfileProblem? {
    val trimmed = draft.trimmed()
    return when {
        trimmed.firstName.isEmpty() -> ProfileProblem.NAME_MISSING
        trimmed.lastName.isEmpty() -> ProfileProblem.SURNAME_MISSING
        trimmed.firstName.length > ProfileLimits.MAX_NAME_LENGTH -> ProfileProblem.NAME_TOO_LONG
        trimmed.lastName.length > ProfileLimits.MAX_NAME_LENGTH -> ProfileProblem.NAME_TOO_LONG
        trimmed.status.length > ProfileLimits.MAX_STATUS_LENGTH -> ProfileProblem.TEXT_TOO_LONG
        trimmed.about.length > ProfileLimits.MAX_ABOUT_LENGTH -> ProfileProblem.TEXT_TOO_LONG
        else -> null
    }
}
