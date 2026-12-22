package org.bonchhub.community.feature.messenger.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface MessengerApi {
    @GET("messaging/chats")
    suspend fun chats(@Query("capabilities") capabilities: String): List<ChatDto>

    @GET("messaging/chats/{chatId}")
    suspend fun chat(@Path("chatId") chatId: Long): ChatDto

    @POST("messaging/chats/group")
    suspend fun createGroup(@Body request: CreateGroupRequest): ChatDto

    @PATCH("messaging/chats/{chatId}")
    suspend fun renameGroup(@Path("chatId") chatId: Long, @Body request: RenameGroupRequest): ChatDto

    @PUT("messaging/chats/{chatId}/avatar")
    suspend fun setGroupAvatar(@Path("chatId") chatId: Long, @Body request: GroupAvatarRequest): ChatDto

    @DELETE("messaging/chats/{chatId}/avatar")
    suspend fun removeGroupAvatar(@Path("chatId") chatId: Long): ChatDto

    @POST("messaging/chats/{chatId}/members")
    suspend fun addGroupMembers(@Path("chatId") chatId: Long, @Body request: UserIdsRequest): ChatDto

    @DELETE("messaging/chats/{chatId}/members/{userId}")
    suspend fun removeGroupMember(@Path("chatId") chatId: Long, @Path("userId") userId: String): ChatDto

    @PUT("messaging/chats/{chatId}/members/{userId}/role")
    suspend fun setGroupMemberRole(
        @Path("chatId") chatId: Long,
        @Path("userId") userId: String,
        @Body request: GroupRoleRequest,
    ): ChatDto

    @POST("messaging/chats/{chatId}/leave")
    suspend fun leaveGroup(@Path("chatId") chatId: Long)

    @PUT("messaging/chats/{chatId}/muted")
    suspend fun setChatMuted(@Path("chatId") chatId: Long, @Body request: ChatMutedRequest)

    @Multipart
    @POST("messaging/photos")
    suspend fun uploadPhoto(@Part file: MultipartBody.Part): PhotoDto

    @GET("messaging/videos/{videoId}/playback")
    suspend fun videoPlayback(@Path("videoId") videoId: Long): VideoPlaybackLinkDto

    @GET("messaging/chats/{chatId}/messages")
    suspend fun messages(
        @Path("chatId") chatId: Long,
        @Query("beforeMessageId") beforeMessageId: Long?,
        @Query("limit") limit: Int,
    ): MessagesPageDto

    @POST("messaging/chats/direct/resolve")
    suspend fun resolveDirect(@Body request: DirectChatRequest): ChatDto

    @POST("messaging/chats/direct/messages")
    suspend fun sendDirect(@Body request: SendDirectMessageRequest): DirectSendResponseDto

    @POST("messaging/chats/{chatId}/messages")
    suspend fun send(@Path("chatId") chatId: Long, @Body request: SendMessageRequest): MessageDto

    @PATCH("messaging/messages/{messageId}")
    suspend fun edit(@Path("messageId") messageId: Long, @Body request: EditMessageRequest): MessageDto

    @DELETE("messaging/messages/{messageId}")
    suspend fun delete(@Path("messageId") messageId: Long): MessageDto

    @PUT("messaging/messages/{messageId}/reaction")
    suspend fun setReaction(@Path("messageId") messageId: Long, @Body request: ReactionRequest): MessageReactionsDto

    @DELETE("messaging/messages/{messageId}/reaction")
    suspend fun clearReaction(@Path("messageId") messageId: Long): MessageReactionsDto

    @DELETE("messaging/chats/{chatId}")
    suspend fun deleteChat(@Path("chatId") chatId: Long)

    @POST("messaging/chats/{chatId}/read")
    suspend fun markRead(@Path("chatId") chatId: Long, @Body request: MarkReadRequest)

    @GET("messaging/sync")
    suspend fun sync(
        @Query("cursor") cursor: Long,
        @Query("limit") limit: Int,
        @Query("capabilities") capabilities: String,
    ): SyncPageDto

    @GET("messaging/blocks")
    suspend fun blocks(): List<UserRefDto>

    @POST("messaging/blocks")
    suspend fun block(@Body request: UserIdRequest)

    @DELETE("messaging/blocks/{userId}")
    suspend fun unblock(@Path("userId") userId: String)

    @GET("messaging/mutes")
    suspend fun mutes(): List<UserRefDto>

    @POST("messaging/mutes")
    suspend fun mute(@Body request: UserIdRequest)

    @DELETE("messaging/mutes/{userId}")
    suspend fun unmute(@Path("userId") userId: String)
}

@Serializable
data class DirectChatRequest(val peerUserId: String)

@Serializable
data class SendMessageRequest(
    val clientMessageId: String,
    val body: String,
    val photoIds: List<Long>? = null,
    val media: List<MediaRefDto>? = null,
    val replyToMessageId: Long? = null,
)

@Serializable
data class SendDirectMessageRequest(
    val peerUserId: String,
    val clientMessageId: String,
    val body: String,
    val photoIds: List<Long>? = null,
    val media: List<MediaRefDto>? = null,
    val replyToMessageId: Long? = null,
)

@Serializable
data class MediaRefDto(val type: String, val id: Long)

@Serializable
data class EditMessageRequest(val body: String)

@Serializable
data class ReactionRequest(val emoji: String)

@Serializable
data class MessageReactionDto(
    val emoji: String,
    val count: Int = 0,
    val userIds: List<String> = emptyList(),
)

@Serializable
data class MessageReactionsDto(
    val chatId: Long = 0,
    val messageId: Long,
    val reactionsVersion: Long = 0,
    val reactions: List<MessageReactionDto> = emptyList(),
)

@Serializable
data class UnseenReactionDto(
    val messageId: Long,
    val userId: String? = null,
    val emoji: String,
    val reactedAt: String? = null,
    val messageBody: String? = null,
    val messageCaption: String? = null,
    val messagePhoto: PhotoDto? = null,
    val messagePhotoCount: Int? = null,
    val messageMedia: MessageMediaItemDto? = null,
    val messageMediaCount: Int? = null,
)

@Serializable
data class MarkReadRequest(val upToMessageId: Long)

@Serializable
data class UserIdRequest(val userId: String)

@Serializable
data class CreateGroupRequest(
    val title: String,
    val memberUserIds: List<String>,
    val clientChatId: String,
    val avatarPhotoId: Long? = null,
)

@Serializable
data class RenameGroupRequest(val title: String)

@Serializable
data class GroupAvatarRequest(val photoId: Long)

@Serializable
data class UserIdsRequest(val userIds: List<String>)

@Serializable
data class GroupRoleRequest(val role: String)

@Serializable
data class ChatMutedRequest(val muted: Boolean)

@Serializable
data class PhotoDto(
    val id: Long,
    val url: String? = null,
    val previewUrl: String? = null,
    val thumbnailUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val placeholder: String? = null,
)

@Serializable
data class MessageServiceDto(
    val action: String = "",
    val targetUserIds: List<String> = emptyList(),
    val title: String? = null,
    val photo: PhotoDto? = null,
)

@Serializable
data class UserRefDto(val userId: String)

@Serializable
data class ChatDto(
    val chatId: Long? = null,
    val chatType: String = "direct",
    val title: String? = null,
    val peer: ChatParticipantDto? = null,
    val participants: List<ChatParticipantDto> = emptyList(),
    val lastMessage: MessageDto? = null,
    val unreadCount: Int = 0,
    val lastEventId: Long? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val isDraft: Boolean? = null,
    val avatar: PhotoDto? = null,
    val memberCount: Int? = null,
    val createdByUserId: String? = null,
    val viewerRole: String? = null,
    val muted: Boolean = false,
    val unseenReaction: UnseenReactionDto? = null,
)

@Serializable
data class ChatParticipantDto(
    val userId: String = "",
    val firstName: String? = null,
    val lastName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val status: String? = null,
    @SerialName("emoji_id") val emojiId: String? = null,
    @SerialName("is_public") val isPublic: Boolean = false,
    val isDeleted: Boolean = false,
    val role: String? = null,
    val joinedAt: String? = null,
)

@Serializable
data class MessageDto(
    val messageId: Long,
    val chatId: Long,
    val senderUserId: String,
    val clientMessageId: String? = null,
    val body: String? = null,
    val messageType: String = "text",
    val sentAt: String? = null,
    val deliveredAt: String? = null,
    val readAt: String? = null,
    val editedAt: String? = null,
    val deletedAt: String? = null,
    val version: Int = 1,
    val isDeleted: Boolean = false,
    val service: JsonObject? = null,
    val caption: String? = null,
    val photos: List<PhotoDto>? = null,
    val media: List<MessageMediaItemDto>? = null,
    val replyToMessageId: Long? = null,
    val replyTo: ReplyPreviewDto? = null,
    val reactions: List<MessageReactionDto>? = null,
    val reactionsVersion: Long? = null,
)

@Serializable
data class ReplyPreviewDto(
    val messageId: Long,
    val senderUserId: String? = null,
    val body: String? = null,
    val isDeleted: Boolean = false,
    val caption: String? = null,
    val photo: PhotoDto? = null,
    val photoCount: Int? = null,
    val media: MessageMediaItemDto? = null,
    val mediaCount: Int? = null,
)

@Serializable
data class MessageMediaItemDto(
    val type: String? = null,
    val id: Long,
    val width: Int? = null,
    val height: Int? = null,
    val placeholder: String? = null,
    val url: String? = null,
    val previewUrl: String? = null,
    val thumbnailUrl: String? = null,
    val posterUrl: String? = null,
    val durationMs: Long? = null,
    val hasAudio: Boolean? = null,
)

@Serializable
data class VideoPlaybackLinkDto(val url: String, val expiresAt: Long = 0)

@Serializable
data class MessagesPageDto(
    val chatId: Long,
    val messages: List<MessageDto> = emptyList(),
    val nextBeforeMessageId: Long? = null,
)

@Serializable
data class DirectSendResponseDto(val chat: ChatDto, val message: MessageDto)

@Serializable
data class RealtimeEventDto(
    val eventId: Long,
    val eventType: String,
    val chatId: Long,
    val chatType: String? = null,
    val messageId: Long? = null,
    val actorUserId: String = "",
    val createdAt: String? = null,
    val payload: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class SyncPageDto(
    val events: List<RealtimeEventDto> = emptyList(),
    val nextCursor: Long = 0,
    val hasMore: Boolean = false,
    val resyncRequired: Boolean = false,
)

object MessengerEventType {
    const val MESSAGE_SENT = "message_sent"
    const val MESSAGE_EDITED = "message_edited"
    const val MESSAGE_DELETED = "message_deleted"
    const val MESSAGE_DELIVERED = "message_delivered"
    const val MESSAGE_READ = "message_read"
    const val CHAT_DELETED = "chat_deleted"
    const val CHAT_CREATED = "chat_created"
    const val CHAT_UPDATED = "chat_updated"
    const val CHAT_READ_CHANGED = "chat_read_changed"
    const val CHAT_MUTE_CHANGED = "chat_mute_changed"
    const val MESSAGE_REACTIONS_CHANGED = "message_reactions_changed"
    const val CHAT_UNSEEN_REACTION_CHANGED = "chat_unseen_reaction_changed"
}

const val CHAT_TYPE_GROUP = "group"
const val MESSAGE_TYPE_SERVICE = "service"

const val MESSAGE_TYPE_PHOTO = "photo"

const val MESSAGE_TYPE_MEDIA = "media"
const val MESSAGE_TYPE_TEXT = "text"
