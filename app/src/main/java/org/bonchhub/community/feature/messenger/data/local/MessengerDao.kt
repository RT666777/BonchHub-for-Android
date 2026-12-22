package org.bonchhub.community.feature.messenger.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class ChatListRow(
    val chatId: Long,
    val chatType: String,
    val title: String?,
    val peerUserId: String?,
    val peerFirstName: String?,
    val peerLastName: String?,
    val peerAvatarUrl: String?,
    val peerStatus: String?,
    val peerEmojiId: String?,
    val peerIsDeleted: Boolean,
    val unreadCount: Int,
    val updatedAt: Instant,
    val lastMessageId: Long?,
    val lastSenderUserId: String?,
    val lastBody: String?,
    val lastSentAt: Instant?,
    val lastIsDeleted: Boolean?,
    val lastReadAt: Instant?,
    val lastDeliveredAt: Instant?,
    val lastFailure: String?,
    val lastServiceJson: String?,
    val lastPhotosJson: String? = null,
    val groupPhotoId: Long?,
    val groupPhotoThumbnailUrl: String?,
    val groupPhotoPreviewUrl: String?,
    val groupPhotoPlaceholder: String?,
    val memberCount: Int,
    val viewerRole: String?,
    val isMuted: Boolean,
    val unseenReactionJson: String? = null,
)

@Dao
interface MessengerDao {
    @Query(
        """
        SELECT
            c.chatId          AS chatId,
            c.chatType        AS chatType,
            c.title           AS title,
            c.peerUserId      AS peerUserId,
            c.peerFirstName   AS peerFirstName,
            c.peerLastName    AS peerLastName,
            c.peerAvatarUrl   AS peerAvatarUrl,
            c.peerStatus      AS peerStatus,
            c.peerEmojiId     AS peerEmojiId,
            c.peerIsDeleted   AS peerIsDeleted,
            c.unreadCount     AS unreadCount,
            c.updatedAt       AS updatedAt,
            m.messageId       AS lastMessageId,
            m.senderUserId    AS lastSenderUserId,
            m.body            AS lastBody,
            m.sentAt          AS lastSentAt,
            m.isDeleted       AS lastIsDeleted,
            m.readAt          AS lastReadAt,
            m.deliveredAt     AS lastDeliveredAt,
            m.failure         AS lastFailure,
            m.serviceJson     AS lastServiceJson,
            m.photosJson      AS lastPhotosJson,
            c.groupPhotoId           AS groupPhotoId,
            c.groupPhotoThumbnailUrl AS groupPhotoThumbnailUrl,
            c.groupPhotoPreviewUrl   AS groupPhotoPreviewUrl,
            c.groupPhotoPlaceholder  AS groupPhotoPlaceholder,
            c.memberCount            AS memberCount,
            c.viewerRole             AS viewerRole,
            c.isMuted                AS isMuted,
            c.unseenReactionJson     AS unseenReactionJson
        FROM chats c
        LEFT JOIN chat_messages m
            ON m.ownerUserId = c.ownerUserId AND m.localId = (
                SELECT x.localId FROM chat_messages x
                WHERE x.ownerUserId = c.ownerUserId AND x.chatId = c.chatId
                ORDER BY x.sentAt DESC, COALESCE(x.messageId, 9223372036854775807) DESC
                LIMIT 1
            )
        WHERE c.ownerUserId = :ownerUserId
          AND (
              c.chatId > 0
              OR EXISTS (
                  SELECT 1 FROM chat_messages d
                  WHERE d.ownerUserId = c.ownerUserId AND d.chatId = c.chatId
              )
          )
        ORDER BY c.updatedAt DESC, c.chatId DESC
        """,
    )
    fun observeChats(ownerUserId: String): Flow<List<ChatListRow>>

    @Query("SELECT COALESCE(SUM(unreadCount), 0) FROM chats WHERE ownerUserId = :ownerUserId")
    fun observeUnreadTotal(ownerUserId: String): Flow<Int>

    @Query("SELECT * FROM chats WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    fun observeChat(ownerUserId: String, chatId: Long): Flow<ChatEntity?>

    @Query("SELECT * FROM chats WHERE ownerUserId = :ownerUserId AND peerUserId = :peerUserId LIMIT 1")
    fun observeChatWithPeer(ownerUserId: String, peerUserId: String): Flow<ChatEntity?>

    @Query(
        """
        SELECT c.chatId FROM chats c
        WHERE c.ownerUserId = :ownerUserId AND c.peerUserId = :peerUserId
          AND (c.chatId > 0 OR EXISTS (
              SELECT 1 FROM chat_messages m WHERE m.ownerUserId = c.ownerUserId AND m.chatId = c.chatId
          ))
        LIMIT 1
        """,
    )
    fun observeConversationWithPeer(ownerUserId: String, peerUserId: String): Flow<Long?>

    @Query("SELECT * FROM chats WHERE ownerUserId = :ownerUserId AND peerUserId = :peerUserId LIMIT 1")
    suspend fun chatWithPeer(ownerUserId: String, peerUserId: String): ChatEntity?

    @Query("SELECT * FROM chats WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun chat(ownerUserId: String, chatId: Long): ChatEntity?

    @Query("SELECT * FROM chats WHERE ownerUserId = :ownerUserId")
    suspend fun chats(ownerUserId: String): List<ChatEntity>

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE ownerUserId = :ownerUserId AND chatId = :chatId
        ORDER BY sentAt ASC, COALESCE(messageId, 9223372036854775807) ASC
        """,
    )
    fun observeMessages(ownerUserId: String, chatId: Long): Flow<List<ChatMessageEntity>>

    @Query(
        """
        SELECT MIN(messageId) FROM chat_messages
        WHERE ownerUserId = :ownerUserId AND chatId = :chatId AND messageId IS NOT NULL
        """,
    )
    suspend fun oldestMessageId(ownerUserId: String, chatId: Long): Long?

    @Query(
        """
        SELECT MAX(messageId) FROM chat_messages
        WHERE ownerUserId = :ownerUserId AND chatId = :chatId AND messageId IS NOT NULL
        """,
    )
    suspend fun newestMessageId(ownerUserId: String, chatId: Long): Long?

    @Query("SELECT * FROM chat_messages WHERE ownerUserId = :ownerUserId AND messageId = :messageId")
    suspend fun messageByServerId(ownerUserId: String, messageId: Long): ChatMessageEntity?

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE ownerUserId = :ownerUserId AND clientMessageId = :clientMessageId
        LIMIT 1
        """,
    )
    suspend fun messageByClientId(ownerUserId: String, clientMessageId: String): ChatMessageEntity?

    @Query("SELECT * FROM chat_messages WHERE ownerUserId = :ownerUserId AND localId = :localId")
    suspend fun messageByLocalId(ownerUserId: String, localId: String): ChatMessageEntity?

    @Upsert
    suspend fun upsertChat(chat: ChatEntity)

    @Upsert
    suspend fun upsertChats(chats: List<ChatEntity>)

    @Upsert
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Upsert
    suspend fun upsertMessages(messages: List<ChatMessageEntity>)

    @Query("DELETE FROM chat_messages WHERE ownerUserId = :ownerUserId AND localId = :localId")
    suspend fun deleteMessage(ownerUserId: String, localId: String)

    @Query(
        """
        DELETE FROM chats
        WHERE ownerUserId = :ownerUserId
          AND chatId > 0
          AND chatId NOT IN (:keptChatIds)
          AND NOT EXISTS (
              SELECT 1 FROM chat_outbox o
              WHERE o.ownerUserId = chats.ownerUserId AND o.chatId = chats.chatId
          )
        """,
    )
    suspend fun deleteChatsMissingFrom(ownerUserId: String, keptChatIds: List<Long>)

    @Query("DELETE FROM chats WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun deleteChatRow(ownerUserId: String, chatId: Long)

    @Query("DELETE FROM chat_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun deleteMessagesOf(ownerUserId: String, chatId: Long)

    @Query("DELETE FROM chat_outbox WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun deleteOutboxOf(ownerUserId: String, chatId: Long)

    @Query(
        """
        DELETE FROM chat_messages
        WHERE ownerUserId = :ownerUserId
          AND chatId NOT IN (SELECT chatId FROM chats WHERE ownerUserId = :ownerUserId)
        """,
    )
    suspend fun deleteOrphanedMessages(ownerUserId: String)

    @Transaction
    suspend fun purgeChat(ownerUserId: String, chatId: Long) {
        deleteOutboxOf(ownerUserId, chatId)
        deleteMessagesOf(ownerUserId, chatId)
        deleteMembersOf(ownerUserId, chatId)
        deleteChatRow(ownerUserId, chatId)
    }

    @Query(
        """
        SELECT * FROM chat_members
        WHERE ownerUserId = :ownerUserId AND chatId = :chatId
        ORDER BY isCurrent DESC, position ASC
        """,
    )
    fun observeMembers(ownerUserId: String, chatId: Long): Flow<List<ChatMemberEntity>>

    @Query("SELECT * FROM chat_members WHERE ownerUserId = :ownerUserId ORDER BY isCurrent DESC, position ASC")
    fun observeAllMembers(ownerUserId: String): Flow<List<ChatMemberEntity>>

    @Upsert
    suspend fun upsertMembers(members: List<ChatMemberEntity>)

    @Query("UPDATE chat_members SET isCurrent = 0 WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun markMembersFormer(ownerUserId: String, chatId: Long)

    @Transaction
    suspend fun replaceMembers(ownerUserId: String, chatId: Long, members: List<ChatMemberEntity>) {
        markMembersFormer(ownerUserId, chatId)
        upsertMembers(members)
    }

    @Query("DELETE FROM chat_members WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun deleteMembersOf(ownerUserId: String, chatId: Long)

    @Query(
        """
        DELETE FROM chat_members
        WHERE ownerUserId = :ownerUserId
          AND chatId NOT IN (SELECT chatId FROM chats WHERE ownerUserId = :ownerUserId)
        """,
    )
    suspend fun deleteOrphanedMembers(ownerUserId: String)

    @Query("UPDATE chats SET unreadCount = MAX(0, :count) WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun setUnread(ownerUserId: String, chatId: Long, count: Int)

    @Query("UPDATE chats SET isMuted = :muted WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun setMuted(ownerUserId: String, chatId: Long, muted: Boolean)

    @Query("UPDATE chats SET unseenReactionJson = :json WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun setUnseenReaction(ownerUserId: String, chatId: Long, json: String?)

    @Query(
        """
        UPDATE chat_messages SET reactionsJson = :json, reactionsVersion = :version
        WHERE ownerUserId = :ownerUserId AND messageId = :messageId
          AND (reactionsJson IS NULL OR reactionsVersion <= :version)
        """,
    )
    suspend fun setReactions(ownerUserId: String, messageId: Long, json: String, version: Long)

    @Query("SELECT * FROM chat_outbox WHERE ownerUserId = :ownerUserId AND chatId = :chatId AND kind = 'react'")
    fun observeQueuedReactions(ownerUserId: String, chatId: Long): Flow<List<ChatOutboxEntity>>

    @Query("DELETE FROM chat_outbox WHERE ownerUserId = :ownerUserId AND id = :id AND clientMessageId = :token")
    suspend fun deleteReactionIfUnchanged(ownerUserId: String, id: String, token: String)

    @Query(
        """
        SELECT COALESCE(MIN(chatId), 0) - 1 FROM chats
        WHERE ownerUserId = :ownerUserId AND chatId < 0
        """,
    )
    suspend fun nextDraftChatId(ownerUserId: String): Long

    @Transaction
    suspend fun materialiseDraft(ownerUserId: String, draftChatId: Long, chat: ChatEntity) {
        upsertChat(chat)
        moveMessages(ownerUserId, draftChatId, chat.chatId)
        moveOutbox(ownerUserId, draftChatId, chat.chatId)
        deleteChatRow(ownerUserId, draftChatId)
    }

    @Query(
        """
        UPDATE chat_messages SET chatId = :toChatId
        WHERE ownerUserId = :ownerUserId AND chatId = :fromChatId
        """,
    )
    suspend fun moveMessages(ownerUserId: String, fromChatId: Long, toChatId: Long)

    @Query(
        """
        UPDATE chat_outbox SET chatId = :toChatId, peerUserId = NULL
        WHERE ownerUserId = :ownerUserId AND chatId = :fromChatId
        """,
    )
    suspend fun moveOutbox(ownerUserId: String, fromChatId: Long, toChatId: Long)

    @Query(
        """
        UPDATE chats SET updatedAt = MAX(updatedAt, :activityAt)
        WHERE ownerUserId = :ownerUserId AND chatId = :chatId
        """,
    )
    suspend fun touchChat(ownerUserId: String, chatId: Long, activityAt: Instant)

    @Query(
        """
        UPDATE chats SET unreadCount = MAX(0, unreadCount + :delta)
        WHERE ownerUserId = :ownerUserId AND chatId = :chatId
        """,
    )
    suspend fun adjustUnread(ownerUserId: String, chatId: Long, delta: Int)

    @Query("UPDATE chats SET unreadCount = 0 WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    suspend fun clearUnread(ownerUserId: String, chatId: Long)

    @Query(
        """
        UPDATE chat_messages SET readAt = :readAt
        WHERE ownerUserId = :ownerUserId
          AND chatId = :chatId
          AND senderUserId = :senderUserId
          AND messageId IS NOT NULL
          AND messageId <= :upToMessageId
          AND readAt IS NULL
        """,
    )
    suspend fun markReadThrough(
        ownerUserId: String,
        chatId: Long,
        senderUserId: String,
        upToMessageId: Long,
        readAt: Instant,
    )

    @Query(
        """
        UPDATE chat_messages SET readAt = COALESCE(readAt, :readAt)
        WHERE ownerUserId = :ownerUserId AND messageId IN (:messageIds)
        """,
    )
    suspend fun markRead(ownerUserId: String, messageIds: List<Long>, readAt: Instant)

    @Query(
        """
        UPDATE chat_messages SET deliveredAt = COALESCE(deliveredAt, :deliveredAt)
        WHERE ownerUserId = :ownerUserId AND messageId IN (:messageIds)
        """,
    )
    suspend fun markDelivered(ownerUserId: String, messageIds: List<Long>, deliveredAt: Instant)

    @Query("UPDATE chat_messages SET failure = :failure WHERE ownerUserId = :ownerUserId AND localId = :localId")
    suspend fun setMessageFailure(ownerUserId: String, localId: String, failure: String?)

    @Query("SELECT * FROM chat_messages WHERE ownerUserId = :ownerUserId AND photosJson LIKE '%\"file\"%'")
    suspend fun messagesWithLocalPhotos(ownerUserId: String): List<ChatMessageEntity>

    @Query("UPDATE chat_messages SET photosJson = :photosJson WHERE ownerUserId = :ownerUserId AND localId = :localId")
    suspend fun setMessagePhotos(ownerUserId: String, localId: String, photosJson: String?)

    @Query("SELECT * FROM chat_outbox WHERE ownerUserId = :ownerUserId ORDER BY createdAt ASC")
    suspend fun pendingMutations(ownerUserId: String): List<ChatOutboxEntity>

    @Query("SELECT * FROM chat_outbox WHERE ownerUserId = :ownerUserId AND id = :id")
    suspend fun mutation(ownerUserId: String, id: String): ChatOutboxEntity?

    @Query("SELECT COUNT(*) FROM chat_outbox WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
    fun observePendingCount(ownerUserId: String, chatId: Long): Flow<Int>

    @Upsert
    suspend fun upsertMutation(mutation: ChatOutboxEntity)

    @Delete
    suspend fun deleteMutation(mutation: ChatOutboxEntity)

    @Query("DELETE FROM chat_outbox WHERE ownerUserId = :ownerUserId AND id = :id")
    suspend fun deleteMutation(ownerUserId: String, id: String)

    @Query(
        """
        DELETE FROM chat_outbox
        WHERE ownerUserId = :ownerUserId AND kind = 'send' AND clientMessageId = :clientMessageId
        """,
    )
    suspend fun deleteSendFor(ownerUserId: String, clientMessageId: String)

    @Query("SELECT cursor FROM messenger_sync WHERE ownerUserId = :ownerUserId")
    suspend fun cursor(ownerUserId: String): Long?

    @Upsert
    suspend fun setCursor(sync: MessengerSyncEntity)

    @Query(
        """
        INSERT INTO messenger_sync (ownerUserId, cursor) VALUES (:ownerUserId, :cursor)
        ON CONFLICT(ownerUserId) DO UPDATE SET cursor = MAX(cursor, :cursor)
        """,
    )
    suspend fun advanceCursor(ownerUserId: String, cursor: Long)
}
