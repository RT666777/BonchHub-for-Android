package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.media.statusEmojiOf
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.messenger.data.local.ChatEntity
import org.bonchhub.community.feature.messenger.data.local.ChatListRow
import org.bonchhub.community.feature.messenger.data.local.ChatMemberEntity
import org.bonchhub.community.feature.messenger.data.local.ChatMessageEntity
import org.bonchhub.community.feature.messenger.domain.ChatGroup
import org.bonchhub.community.feature.messenger.domain.ChatMessage
import org.bonchhub.community.feature.messenger.domain.GroupMember
import org.bonchhub.community.feature.messenger.domain.GroupPhoto
import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.bonchhub.community.feature.messenger.domain.MessageService
import org.bonchhub.community.feature.messenger.domain.ServiceAction
import org.bonchhub.community.feature.messenger.domain.albumSummary
import kotlinx.serialization.json.Json
import org.bonchhub.community.feature.messenger.domain.ChatPeer
import org.bonchhub.community.feature.messenger.domain.ChatPreview
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.messenger.domain.DeliveryState
import java.time.Instant

const val UNNAMED_PEER = "Пользователь"

const val UNNAMED_GROUP = "Группа"

const val DELETED_ACCOUNT_NAME = "Удалённый аккаунт"

fun MessageDto.localId(): String = clientMessageId
    ?.takeIf { it.isNotBlank() }
    ?.let(ChatMessageEntity::localIdFor)
    ?: ChatMessageEntity.localIdFor(messageId)

fun MessageDto.text(): String? =
    if (photos != null || media != null) caption?.takeIf { it.isNotEmpty() } else body

fun MessageDto.album(): List<StoredMessagePhoto>? =
    media?.mapNotNull { it.toStored() } ?: photos?.mapNotNull { it.toStored() }

fun MessageDto.toEntity(ownerUserId: String, localId: String = localId()): ChatMessageEntity =
    ChatMessageEntity(
        ownerUserId = ownerUserId,
        localId = localId,
        chatId = chatId,
        messageId = messageId,
        senderUserId = senderUserId,
        clientMessageId = clientMessageId?.takeIf { it.isNotBlank() },
        body = text(),
        messageType = messageType,
        sentAt = parseServerTimestamp(sentAt)
            ?: parseServerTimestamp(editedAt)
            ?: parseServerTimestamp(deliveredAt)
            ?: parseServerTimestamp(readAt)
            ?: Instant.EPOCH,
        deliveredAt = parseServerTimestamp(deliveredAt),
        readAt = parseServerTimestamp(readAt),
        editedAt = parseServerTimestamp(editedAt),
        deletedAt = parseServerTimestamp(deletedAt),
        version = version,
        isDeleted = isDeleted || deletedAt != null,
        serviceJson = service?.toString(),
        photosJson = encodeStoredPhotos(album()),
        replyToMessageId = replyToMessageId ?: replyTo?.messageId,
        replyJson = encodeStoredReply(replyTo?.toStored()),
        reactionsJson = encodeReactions(reactions),
        reactionsVersion = reactionsVersion ?: 0,
    )

fun ChatDto.resolvePeer(currentUserId: String): ChatParticipantDto? =
    peer ?: participants.firstOrNull { it.userId != currentUserId }

val ChatDto.isGroup: Boolean get() = chatType == CHAT_TYPE_GROUP

fun ChatDto.toEntity(ownerUserId: String, chatId: Long): ChatEntity {
    val peer = if (isGroup) null else resolvePeer(ownerUserId)
    val lastSentAt = lastMessage?.let { parseServerTimestamp(it.sentAt) }
    val createdAt = parseServerTimestamp(createdAt) ?: lastSentAt ?: Instant.EPOCH
    val updatedAt = parseServerTimestamp(updatedAt) ?: lastSentAt ?: createdAt

    return ChatEntity(
        ownerUserId = ownerUserId,
        chatId = chatId,
        chatType = chatType,
        title = title,
        peerUserId = peer?.userId?.takeIf { it.isNotBlank() },
        peerFirstName = peer?.firstName,
        peerLastName = peer?.lastName,
        peerAvatarUrl = peer?.avatarUrl?.takeIf { it.isNotBlank() },
        peerStatus = peer?.status?.takeIf { it.isNotBlank() },
        peerEmojiId = peer?.emojiId?.takeIf { it.isNotBlank() },
        peerIsDeleted = peer?.isDeleted == true,
        unreadCount = unreadCount,
        lastEventId = lastEventId,
        groupPhotoId = avatar?.id,
        groupPhotoThumbnailUrl = avatar?.thumbnailUrl ?: avatar?.previewUrl ?: avatar?.url,
        groupPhotoPreviewUrl = avatar?.previewUrl ?: avatar?.url,
        groupPhotoPlaceholder = avatar?.placeholder?.takeIf { it.isNotBlank() },
        memberCount = memberCount ?: participants.size,
        viewerRole = if (isGroup) viewerRole ?: GroupRole.MEMBER.wireName else null,
        isMuted = muted,
        unseenReactionJson = encodeUnseenReaction(unseenReaction),
        createdAt = createdAt,
        updatedAt = maxOf(updatedAt, lastSentAt ?: Instant.EPOCH),
    )
}

fun ChatDto.memberEntities(ownerUserId: String, chatId: Long): List<ChatMemberEntity> =
    participants.filter { it.userId.isNotBlank() }.mapIndexed { index, participant ->
        ChatMemberEntity(
            ownerUserId = ownerUserId,
            chatId = chatId,
            userId = participant.userId,
            firstName = participant.firstName,
            lastName = participant.lastName,
            avatarUrl = participant.avatarUrl?.takeIf { it.isNotBlank() },
            status = participant.status?.takeIf { it.isNotBlank() },
            emojiId = participant.emojiId?.takeIf { it.isNotBlank() },
            isDeleted = participant.isDeleted,
            role = GroupRole.of(participant.role).wireName,
            position = index,
            isCurrent = true,
        )
    }

fun ChatMemberEntity.toDomain(): GroupMember {
    val displayName = displayNameOf(firstName, lastName, isDeleted)
    return GroupMember(
        userId = userId,
        displayName = displayName,
        firstName = firstName?.trim()?.takeIf { it.isNotEmpty() } ?: displayName,
        avatarUrl = avatarUrl,
        emoji = statusEmojiOf(emojiId),
        role = GroupRole.of(role),
        isDeleted = isDeleted,
        isCurrent = isCurrent,
    )
}

fun ChatEntity.group(): ChatGroup? = groupOf(
    chatType = chatType,
    title = title,
    photo = groupPhotoOf(groupPhotoId, groupPhotoThumbnailUrl, groupPhotoPreviewUrl, groupPhotoPlaceholder),
    memberCount = memberCount,
    viewerRole = viewerRole,
)

private fun groupOf(
    chatType: String,
    title: String?,
    photo: GroupPhoto?,
    memberCount: Int,
    viewerRole: String?,
): ChatGroup? {
    if (chatType != CHAT_TYPE_GROUP) return null
    return ChatGroup(
        title = title?.trim()?.takeIf { it.isNotEmpty() } ?: UNNAMED_GROUP,
        photo = photo,
        memberCount = memberCount,
        viewerRole = GroupRole.of(viewerRole),
    )
}

fun groupPhotoOf(id: Long?, thumbnailUrl: String?, previewUrl: String?, placeholder: String?): GroupPhoto? {
    if (id == null || thumbnailUrl.isNullOrBlank()) return null
    return GroupPhoto(id = id, thumbnailUrl = thumbnailUrl, previewUrl = previewUrl, placeholder = placeholder)
}

fun PhotoDto.toGroupPhoto(): GroupPhoto? = groupPhotoOf(
    id = id,
    thumbnailUrl = thumbnailUrl ?: previewUrl ?: url,
    previewUrl = previewUrl ?: url,
    placeholder = placeholder?.takeIf { it.isNotBlank() },
)

fun groupPeer(chatId: Long, title: String): ChatPeer = ChatPeer(
    userId = "group:$chatId",
    displayName = title,
    avatarUrl = null,
    status = null,
    emoji = null,
    isDeleted = false,
)

private val serviceDecoder = Json { ignoreUnknownKeys = true; isLenient = true }

fun decodeService(serviceJson: String?): MessageService? {
    if (serviceJson.isNullOrBlank()) return null
    val dto = runCatching {
        serviceDecoder.decodeFromString(MessageServiceDto.serializer(), serviceJson)
    }.getOrNull() ?: return MessageService(ServiceAction.UNKNOWN)
    return MessageService(
        action = ServiceAction.of(dto.action),
        targetUserIds = dto.targetUserIds,
        title = dto.title?.trim()?.takeIf { it.isNotEmpty() },
        photo = dto.photo?.toGroupPhoto(),
    )
}

fun ChatParticipantDto.displayName(): String {
    val name = listOfNotNull(firstName, lastName)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
    return when {
        name.isNotEmpty() -> name
        isDeleted -> DELETED_ACCOUNT_NAME
        else -> UNNAMED_PEER
    }
}

fun ChatParticipantDto.toDomain(): ChatPeer = ChatPeer(
    userId = userId,
    displayName = displayName(),
    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    status = status?.takeIf { it.isNotBlank() },
    emoji = statusEmojiOf(emojiId),
    isDeleted = isDeleted,
)

fun ChatEntity.peer(): ChatPeer = ChatPeer(
    userId = peerUserId.orEmpty(),
    displayName = peerDisplayName(),
    avatarUrl = peerAvatarUrl,
    status = peerStatus,
    emoji = statusEmojiOf(peerEmojiId),
    isDeleted = peerIsDeleted,
)

private fun ChatEntity.peerDisplayName(): String = displayNameOf(
    firstName = peerFirstName,
    lastName = peerLastName,
    isDeleted = peerIsDeleted,
)

fun ChatListRow.toDomain(
    currentUserId: String,
    memberNames: Map<String, String> = emptyMap(),
    pathOf: (String) -> String? = { null },
): ChatSummary {
    val album = if (lastIsDeleted == true) null else decodeStoredPhotos(lastPhotosJson)?.toDomain(pathOf)
    val group = groupOf(
        chatType = chatType,
        title = title,
        photo = groupPhotoOf(groupPhotoId, groupPhotoThumbnailUrl, groupPhotoPreviewUrl, groupPhotoPlaceholder),
        memberCount = memberCount,
        viewerRole = viewerRole,
    )
    return ChatSummary(
        chatId = chatId,
        peer = if (group != null) {
            groupPeer(chatId, group.title)
        } else {
            ChatPeer(
                userId = peerUserId.orEmpty(),
                displayName = displayNameOf(peerFirstName, peerLastName, peerIsDeleted),
                avatarUrl = peerAvatarUrl,
                status = peerStatus,
                emoji = statusEmojiOf(peerEmojiId),
                isDeleted = peerIsDeleted,
            )
        },
        preview = lastSentAt?.let { sentAt ->
            val isOwn = lastSenderUserId == currentUserId
            ChatPreview(
                text = if (album.isNullOrEmpty()) lastBody.orEmpty() else albumSummary(lastBody, album),
                isOwn = isOwn,
                isDeleted = lastIsDeleted == true,
                deliveryState = deliveryStateOf(
                    isOutgoing = isOwn,
                    messageId = lastMessageId,
                    deliveredAt = lastDeliveredAt,
                    readAt = lastReadAt,
                    failure = lastFailure,
                ),
                sentAt = sentAt,
                senderUserId = lastSenderUserId.orEmpty(),
                service = decodeService(lastServiceJson),
                photo = album?.firstOrNull(),
            )
        },
        unreadCount = unreadCount,
        updatedAt = updatedAt,
        group = group,
        isMuted = isMuted,
        memberNames = if (group != null) memberNames else emptyMap(),
        unseenReaction = decodeUnseenReaction(unseenReactionJson),
    )
}

fun ChatMessageEntity.toDomain(currentUserId: String, pathOf: (String) -> String? = { null }): ChatMessage {
    val isOutgoing = senderUserId == currentUserId
    return ChatMessage(
        localId = localId,
        messageId = messageId,
        chatId = chatId,
        senderUserId = senderUserId,
        isOutgoing = isOutgoing,
        body = body,
        sentAt = sentAt,
        isEdited = editedAt != null && !isDeleted,
        isDeleted = isDeleted,
        deliveryState = deliveryStateOf(isOutgoing, messageId, deliveredAt, readAt, failure),
        service = decodeService(serviceJson),
        photos = if (isDeleted) emptyList() else decodeStoredPhotos(photosJson)?.toDomain(pathOf).orEmpty(),
        replyToMessageId = replyToMessageId,
        replyTo = replyToMessageId?.let { id -> decodeStoredReply(replyJson)?.toDomain(id, pathOf) },
        reactions = if (isDeleted || serviceJson != null) emptyList() else decodeReactions(reactionsJson),
    )
}

private fun displayNameOf(firstName: String?, lastName: String?, isDeleted: Boolean): String {
    val name = listOfNotNull(firstName, lastName)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
    return when {
        name.isNotEmpty() -> name
        isDeleted -> DELETED_ACCOUNT_NAME
        else -> UNNAMED_PEER
    }
}

private fun deliveryStateOf(
    isOutgoing: Boolean,
    messageId: Long?,
    deliveredAt: Instant?,
    readAt: Instant?,
    failure: String?,
): DeliveryState = when {
    !isOutgoing -> DeliveryState.READ
    failure != null -> DeliveryState.FAILED
    messageId == null -> DeliveryState.PENDING
    readAt != null -> DeliveryState.READ
    deliveredAt != null -> DeliveryState.DELIVERED
    else -> DeliveryState.SENT
}
