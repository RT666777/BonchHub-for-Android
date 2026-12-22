package org.bonchhub.community.feature.messenger.data.local

import org.bonchhub.community.feature.messenger.data.carryLocalFiles
import org.bonchhub.community.feature.messenger.data.decodeStoredPhotos
import org.bonchhub.community.feature.messenger.data.encodeStoredPhotos
import java.time.Instant

fun mergeMessage(existing: ChatMessageEntity, incoming: ChatMessageEntity): ChatMessageEntity {
    val prefersIncoming = existing.messageId == null || incoming.version >= existing.version

    val deliveredAt = later(existing.deliveredAt, incoming.deliveredAt)
    val readAt = later(existing.readAt, incoming.readAt)
    val editedAt = later(existing.editedAt, incoming.editedAt)
    val deletedAt = later(existing.deletedAt, incoming.deletedAt)
    val isDeleted = existing.isDeleted || incoming.isDeleted || deletedAt != null

    val incomingIsAlbum = incoming.photosJson != null
    val body = if (prefersIncoming) {
        if (incomingIsAlbum && incoming.messageId != null) incoming.body else incoming.body ?: existing.body
    } else if (existing.photosJson != null) {
        existing.body
    } else {
        existing.body ?: incoming.body
    }

    val photosJson = when {
        isDeleted -> null
        incoming.photosJson == null -> existing.photosJson
        else -> decodeStoredPhotos(incoming.photosJson)
            ?.let { carryLocalFiles(decodeStoredPhotos(existing.photosJson), it) }
            ?.let(::encodeStoredPhotos)
            ?: existing.photosJson
    }

    val takesReactions = incoming.reactionsJson != null &&
        (existing.reactionsJson == null || incoming.reactionsVersion >= existing.reactionsVersion)

    return existing.copy(
        chatId = if (incoming.chatId != existing.chatId && incoming.messageId != null) {
            incoming.chatId
        } else {
            existing.chatId
        },
        messageId = incoming.messageId ?: existing.messageId,
        senderUserId = if (prefersIncoming) incoming.senderUserId else existing.senderUserId,
        clientMessageId = incoming.clientMessageId ?: existing.clientMessageId,
        body = if (isDeleted) null else body,
        messageType = if (prefersIncoming) incoming.messageType else existing.messageType,
        sentAt = if (incoming.messageId != null) incoming.sentAt else existing.sentAt,
        deliveredAt = deliveredAt,
        readAt = readAt,
        editedAt = editedAt,
        deletedAt = deletedAt,
        version = maxOf(existing.version, incoming.version),
        isDeleted = isDeleted,
        failure = if (incoming.messageId != null) null else existing.failure,
        serviceJson = incoming.serviceJson ?: existing.serviceJson,
        photosJson = photosJson,
        replyToMessageId = incoming.replyToMessageId ?: existing.replyToMessageId,
        replyJson = incoming.replyJson ?: existing.replyJson,
        reactionsJson = if (takesReactions) incoming.reactionsJson else existing.reactionsJson,
        reactionsVersion = if (takesReactions) incoming.reactionsVersion else existing.reactionsVersion,
    )
}

private fun later(first: Instant?, second: Instant?): Instant? = when {
    first == null -> second
    second == null -> first
    else -> maxOf(first, second)
}
