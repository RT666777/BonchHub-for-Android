package org.bonchhub.community.feature.username.domain

import androidx.compose.runtime.Immutable

@Immutable
data class UsernameAvailability(
    val username: String,
    val status: UsernameAvailabilityStatus,
    val message: String?,
)

enum class UsernameAvailabilityStatus {
    AVAILABLE,
    TAKEN,

    OWN,

    INVALID,
    ;

    companion object {
        fun of(raw: String?): UsernameAvailabilityStatus = when (raw?.lowercase()) {
            "available" -> AVAILABLE
            "taken" -> TAKEN
            "own" -> OWN
            else -> INVALID
        }
    }
}

sealed interface UsernameRefusal {
    data object Taken : UsernameRefusal

    data class InvalidFormat(val message: String?) : UsernameRefusal

    data object ProfilePrivate : UsernameRefusal

    data object NotFound : UsernameRefusal

    data class Refused(val message: String) : UsernameRefusal

    data object Unavailable : UsernameRefusal
}
