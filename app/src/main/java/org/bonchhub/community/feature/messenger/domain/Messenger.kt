package org.bonchhub.community.feature.messenger.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.media.StatusEmoji
import java.time.Instant

enum class DeliveryState { PENDING, SENT, DELIVERED, READ, FAILED }

@Immutable
data class ChatPeer(
    val userId: String,
    val displayName: String,
    val avatarUrl: String?,
    val status: String?,
    val emoji: StatusEmoji?,
    val isDeleted: Boolean,
)

@Immutable
data class ChatSummary(
    val chatId: Long,
    val peer: ChatPeer,
    val preview: ChatPreview?,
    val unreadCount: Int,
    val updatedAt: Instant,
    val group: ChatGroup? = null,
    val isMuted: Boolean = false,
    val unseenReaction: UnseenReaction? = null,
    val memberNames: Map<String, String> = emptyMap(),
) {
    val isDraft: Boolean get() = chatId < 0

    val isGroup: Boolean get() = group != null
}

@Immutable
data class ChatPreview(
    val text: String,
    val isOwn: Boolean,
    val isDeleted: Boolean,
    val deliveryState: DeliveryState,
    val sentAt: Instant,
    val senderUserId: String = "",
    val service: MessageService? = null,
    val photo: MessagePhoto? = null,
)

@Immutable
data class ChatMessage(
    val localId: String,
    val messageId: Long?,
    val chatId: Long,
    val senderUserId: String,
    val isOutgoing: Boolean,
    val body: String?,
    val sentAt: Instant,
    val isEdited: Boolean,
    val isDeleted: Boolean,
    val deliveryState: DeliveryState,
    val service: MessageService? = null,
    val photos: List<MessagePhoto> = emptyList(),
    val replyToMessageId: Long? = null,
    val replyTo: MessageReply? = null,
    val reactions: List<MessageReaction> = emptyList(),
) {
    val isAlbum: Boolean get() = photos.isNotEmpty()
}

enum class ComposerLock { NONE, BLOCKED_BY_ME, PEER_DELETED }
