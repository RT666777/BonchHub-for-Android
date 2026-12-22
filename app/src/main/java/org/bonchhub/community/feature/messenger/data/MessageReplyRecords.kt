package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.feature.messenger.data.local.ChatMessageEntity
import org.bonchhub.community.feature.messenger.domain.MessageReply
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class StoredReply(
    val senderUserId: String? = null,
    val body: String? = null,
    val isDeleted: Boolean = false,
    val photo: StoredMessagePhoto? = null,
    val photoCount: Int = 0,
) {
    fun toDomain(messageId: Long, pathOf: (String) -> String?): MessageReply {
        val photo = if (isDeleted) null else photo?.let { listOf(it).toDomain(pathOf).first() }
        val count = if (isDeleted) 0 else photoCount
        return MessageReply(
            messageId = messageId,
            senderUserId = senderUserId,
            body = if (isDeleted) null else body,
            isDeleted = isDeleted,
            photo = photo,
            photoCount = count,
            videoCount = if (count == 1 && photo?.video != null) 1 else 0,
        )
    }

    companion object {
        fun quoting(original: ChatMessageEntity): StoredReply {
            val album = if (original.isDeleted) null else decodeStoredPhotos(original.photosJson)
            return StoredReply(
                senderUserId = original.senderUserId,
                body = if (original.isDeleted) null else original.body,
                isDeleted = original.isDeleted,
                photo = album?.firstOrNull(),
                photoCount = album?.size ?: 0,
            )
        }
    }
}

fun ReplyPreviewDto.toStored(): StoredReply {
    val count = mediaCount ?: photoCount ?: 0
    return StoredReply(
        senderUserId = senderUserId?.takeIf { it.isNotBlank() },
        body = if (count > 0) caption?.takeIf { it.isNotEmpty() } else body,
        isDeleted = isDeleted,
        photo = media?.toStored() ?: photo?.toStored(),
        photoCount = count,
    )
}

private val replyJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }

fun decodeStoredReply(json: String?): StoredReply? {
    if (json.isNullOrBlank()) return null
    return runCatching { replyJson.decodeFromString(StoredReply.serializer(), json) }.getOrNull()
}

fun encodeStoredReply(reply: StoredReply?): String? =
    reply?.let { replyJson.encodeToString(StoredReply.serializer(), it) }
