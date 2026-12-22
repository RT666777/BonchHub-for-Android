package org.bonchhub.community.feature.messenger.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
data class MessengerRelationsDto(
    val blocked: List<String> = emptyList(),
    val muted: List<String> = emptyList(),
)

@Immutable
data class MessengerRelations(
    val blocked: Set<String> = emptySet(),
    val muted: Set<String> = emptySet(),
) {
    fun isBlocked(userId: String): Boolean = userId in blocked

    fun isMuted(userId: String): Boolean = userId in muted
}

fun MessengerRelationsDto.toDomain(): MessengerRelations = MessengerRelations(
    blocked = blocked.toSet(),
    muted = muted.toSet(),
)
