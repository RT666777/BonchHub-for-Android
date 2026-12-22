package org.bonchhub.community.feature.messenger.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(
    tableName = "chats",
    primaryKeys = ["ownerUserId", "chatId"],
    indices = [Index(value = ["ownerUserId", "updatedAt"])],
)
data class ChatEntity(
    val ownerUserId: String,
    val chatId: Long,
    val chatType: String,
    val title: String?,
    val peerUserId: String?,
    val peerFirstName: String?,
    val peerLastName: String?,
    val peerAvatarUrl: String?,
    val peerStatus: String?,
    val peerEmojiId: String?,
    val peerIsDeleted: Boolean = false,
    val unreadCount: Int = 0,
    val lastEventId: Long? = null,
    val groupPhotoId: Long? = null,
    val groupPhotoThumbnailUrl: String? = null,
    val groupPhotoPreviewUrl: String? = null,
    val groupPhotoPlaceholder: String? = null,
    @ColumnInfo(defaultValue = "0")
    val memberCount: Int = 0,
    val viewerRole: String? = null,
    @ColumnInfo(defaultValue = "0")
    val isMuted: Boolean = false,
    val unseenReactionJson: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Entity(
    tableName = "chat_messages",
    primaryKeys = ["ownerUserId", "localId"],
    indices = [
        Index(value = ["ownerUserId", "chatId", "sentAt"]),
        Index(value = ["ownerUserId", "messageId"], unique = true),
        Index(value = ["ownerUserId", "clientMessageId"]),
    ],
)
data class ChatMessageEntity(
    val ownerUserId: String,
    val localId: String,
    val chatId: Long,
    val messageId: Long?,
    val senderUserId: String,
    val clientMessageId: String?,
    val body: String?,
    val messageType: String,
    val sentAt: Instant,
    val deliveredAt: Instant?,
    val readAt: Instant?,
    val editedAt: Instant?,
    val deletedAt: Instant?,
    val version: Int,
    val isDeleted: Boolean,
    val failure: String? = null,
    val serviceJson: String? = null,
    val photosJson: String? = null,
    val replyToMessageId: Long? = null,
    val replyJson: String? = null,
    val reactionsJson: String? = null,
    @ColumnInfo(defaultValue = "0")
    val reactionsVersion: Long = 0,
) {
    companion object {
        fun localIdFor(clientMessageId: String): String = "local-$clientMessageId"

        fun localIdFor(messageId: Long): String = "server-$messageId"
    }
}

@Entity(
    tableName = "chat_members",
    primaryKeys = ["ownerUserId", "chatId", "userId"],
    indices = [Index(value = ["ownerUserId", "chatId", "isCurrent"])],
)
data class ChatMemberEntity(
    val ownerUserId: String,
    val chatId: Long,
    val userId: String,
    val firstName: String?,
    val lastName: String?,
    val avatarUrl: String?,
    val status: String?,
    val emojiId: String?,
    val isDeleted: Boolean,
    val role: String,
    val position: Int,
    val isCurrent: Boolean,
)

@Entity(
    tableName = "chat_outbox",
    primaryKeys = ["ownerUserId", "id"],
    indices = [Index(value = ["ownerUserId", "createdAt"])],
)
data class ChatOutboxEntity(
    val ownerUserId: String,
    val id: String,
    val kind: String,
    val chatId: Long,
    val peerUserId: String?,
    val localMessageId: String,
    val clientMessageId: String?,
    val messageId: Long?,
    val body: String?,
    val createdAt: Instant,
    val attempts: Int = 0,
    val lastError: String? = null,
    val photosJson: String? = null,
    val replyToMessageId: Long? = null,
)

enum class OutboxKind(val wireName: String) {
    SEND("send"),
    EDIT("edit"),
    DELETE("delete"),

    REACT("react"),
    ;

    companion object {
        fun of(wireName: String): OutboxKind? = entries.firstOrNull { it.wireName == wireName }
    }
}

@Entity(tableName = "messenger_sync")
data class MessengerSyncEntity(
    @PrimaryKey val ownerUserId: String,
    val cursor: Long,
)
