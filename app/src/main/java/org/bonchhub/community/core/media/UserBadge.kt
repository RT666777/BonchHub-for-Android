package org.bonchhub.community.core.media

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Immutable
data class UserBadge(
    val id: String,
    val emoji: StatusEmoji,
    val title: String,
    val description: String,
)

@Serializable
data class UserBadgeDto(
    val id: String = "",
    @SerialName("emoji_id") val emojiId: String = "",
    val title: String = "",
    val description: String = "",
)

fun List<UserBadgeDto>.toUserBadges(): List<UserBadge> = mapNotNull { dto ->
    val emoji = statusEmojiOf(dto.emojiId) ?: return@mapNotNull null
    val title = dto.title.trim().ifEmpty { return@mapNotNull null }
    UserBadge(
        id = dto.id,
        emoji = emoji,
        title = title,
        description = dto.description.trim(),
    )
}
