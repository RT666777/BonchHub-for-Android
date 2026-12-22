package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.messenger.domain.MessageReaction
import org.bonchhub.community.feature.messenger.domain.UnseenReaction
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val reactionJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }
private val reactionListSerializer = ListSerializer(MessageReactionDto.serializer())

fun encodeReactions(reactions: List<MessageReactionDto>?): String? =
    reactions?.let { reactionJson.encodeToString(reactionListSerializer, it) }

fun decodeReactions(json: String?): List<MessageReaction> {
    if (json.isNullOrBlank()) return emptyList()
    val list = runCatching { reactionJson.decodeFromString(reactionListSerializer, json) }.getOrNull()
    return list.orEmpty()
        .filter { it.count > 0 && it.emoji.isNotBlank() }
        .map { MessageReaction(ReactionCatalog.canonical(it.emoji), it.count, it.userIds) }
}

fun encodeUnseenReaction(unseen: UnseenReactionDto?): String? =
    unseen?.let { reactionJson.encodeToString(UnseenReactionDto.serializer(), it) }

fun decodeUnseenReaction(json: String?): UnseenReaction? {
    if (json.isNullOrBlank()) return null
    val dto = runCatching { reactionJson.decodeFromString(UnseenReactionDto.serializer(), json) }.getOrNull()
        ?: return null
    return dto.toDomain()
}

fun UnseenReactionDto.toDomain(): UnseenReaction {
    val count = messageMediaCount ?: messagePhotoCount ?: 0
    return UnseenReaction(
        messageId = messageId,
        userId = userId?.takeIf { it.isNotBlank() },
        emoji = ReactionCatalog.canonical(emoji),
        reactedAt = parseServerTimestamp(reactedAt),
        messageBody = (if (count > 0) messageCaption else messageBody)?.takeIf { it.isNotBlank() },
        photoCount = count,
        isVideo = count == 1 && messageMedia?.type == MEDIA_TYPE_VIDEO,
    )
}
