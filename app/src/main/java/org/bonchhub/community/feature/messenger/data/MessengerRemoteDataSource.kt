package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.video.data.VideoMediaDto
import org.bonchhub.community.core.video.data.VideoUploadClient
import org.bonchhub.community.core.video.data.VideoUploadScope
import org.bonchhub.community.core.video.data.VideoUploadState
import org.bonchhub.community.feature.messenger.domain.MessengerCapabilities
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface MessengerRemoteDataSource {
    suspend fun chats(): List<ChatDto>

    suspend fun chat(chatId: Long): ChatDto

    suspend fun createGroup(
        title: String,
        memberUserIds: List<String>,
        clientChatId: String,
        avatarPhotoId: Long?,
    ): ChatDto

    suspend fun renameGroup(chatId: Long, title: String): ChatDto

    suspend fun setGroupAvatar(chatId: Long, photoId: Long?): ChatDto

    suspend fun addGroupMembers(chatId: Long, userIds: List<String>): ChatDto

    suspend fun removeGroupMember(chatId: Long, userId: String): ChatDto

    suspend fun setGroupMemberRole(chatId: Long, userId: String, role: String): ChatDto

    suspend fun leaveGroup(chatId: Long)

    suspend fun setChatMuted(chatId: Long, muted: Boolean)

    suspend fun uploadPhoto(jpeg: ByteArray, onProgress: (Float) -> Unit = {}): PhotoDto

    suspend fun messages(chatId: Long, beforeMessageId: Long?, limit: Int): MessagesPageDto

    suspend fun resolveDirect(peerUserId: String): ChatDto

    suspend fun setReaction(messageId: Long, emoji: String): MessageReactionsDto

    suspend fun clearReaction(messageId: Long): MessageReactionsDto

    suspend fun sendDirect(
        peerUserId: String,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>? = null,
        replyToMessageId: Long? = null,
    ): DirectSendResponseDto

    suspend fun send(
        chatId: Long,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>? = null,
        replyToMessageId: Long? = null,
    ): MessageDto

    suspend fun uploadVideo(
        file: File,
        resuming: VideoUploadState?,
        onStarted: suspend (VideoUploadState) -> Unit,
        onProgress: (Float) -> Unit,
    ): VideoMediaDto

    suspend fun cancelVideoUpload(state: VideoUploadState)

    suspend fun videoPlayback(videoId: Long): VideoPlaybackLinkDto

    suspend fun edit(messageId: Long, body: String): MessageDto

    suspend fun delete(messageId: Long): MessageDto

    suspend fun deleteChat(chatId: Long)

    suspend fun markRead(chatId: Long, upToMessageId: Long)

    suspend fun sync(cursor: Long, limit: Int): SyncPageDto

    suspend fun blockedUserIds(): Set<String>

    suspend fun block(userId: String)

    suspend fun unblock(userId: String)

    suspend fun mutedUserIds(): Set<String>

    suspend fun mute(userId: String)

    suspend fun unmute(userId: String)
}

const val MESSAGE_PAGE_SIZE = 50

const val SYNC_PAGE_SIZE = 100

fun albumRequestFields(album: List<MediaRefDto>?): Pair<List<Long>?, List<MediaRefDto>?> = when {
    album == null -> null to null
    album.any { it.type == MEDIA_TYPE_VIDEO } -> null to album
    else -> album.map { it.id } to null
}

@Singleton
class RetrofitMessengerRemoteDataSource @Inject constructor(
    private val api: MessengerApi,
    private val videoUploads: dagger.Lazy<VideoUploadClient>,
) : MessengerRemoteDataSource {
    override suspend fun chats(): List<ChatDto> = api.chats(MessengerCapabilities.queryValue)

    override suspend fun chat(chatId: Long): ChatDto = api.chat(chatId)

    override suspend fun createGroup(
        title: String,
        memberUserIds: List<String>,
        clientChatId: String,
        avatarPhotoId: Long?,
    ): ChatDto = api.createGroup(CreateGroupRequest(title, memberUserIds, clientChatId, avatarPhotoId))

    override suspend fun renameGroup(chatId: Long, title: String): ChatDto =
        api.renameGroup(chatId, RenameGroupRequest(title))

    override suspend fun setGroupAvatar(chatId: Long, photoId: Long?): ChatDto =
        if (photoId == null) api.removeGroupAvatar(chatId) else api.setGroupAvatar(chatId, GroupAvatarRequest(photoId))

    override suspend fun addGroupMembers(chatId: Long, userIds: List<String>): ChatDto =
        api.addGroupMembers(chatId, UserIdsRequest(userIds))

    override suspend fun removeGroupMember(chatId: Long, userId: String): ChatDto =
        api.removeGroupMember(chatId, userId)

    override suspend fun setGroupMemberRole(chatId: Long, userId: String, role: String): ChatDto =
        api.setGroupMemberRole(chatId, userId, GroupRoleRequest(role))

    override suspend fun leaveGroup(chatId: Long) {
        api.leaveGroup(chatId)
    }

    override suspend fun setChatMuted(chatId: Long, muted: Boolean) {
        api.setChatMuted(chatId, ChatMutedRequest(muted))
    }

    override suspend fun uploadPhoto(jpeg: ByteArray, onProgress: (Float) -> Unit): PhotoDto = api.uploadPhoto(
        MultipartBody.Part.createFormData(
            name = "file",
            filename = "photo.jpg",
            body = ProgressRequestBody(jpeg, "image/jpeg".toMediaType(), onProgress),
        ),
    )

    override suspend fun messages(
        chatId: Long,
        beforeMessageId: Long?,
        limit: Int,
    ): MessagesPageDto = api.messages(chatId, beforeMessageId, limit)

    override suspend fun resolveDirect(peerUserId: String): ChatDto =
        api.resolveDirect(DirectChatRequest(peerUserId))

    override suspend fun setReaction(messageId: Long, emoji: String): MessageReactionsDto =
        api.setReaction(messageId, ReactionRequest(emoji))

    override suspend fun clearReaction(messageId: Long): MessageReactionsDto = api.clearReaction(messageId)

    override suspend fun sendDirect(
        peerUserId: String,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>?,
        replyToMessageId: Long?,
    ): DirectSendResponseDto {
        val (photoIds, media) = albumRequestFields(album)
        return api.sendDirect(
            SendDirectMessageRequest(
                peerUserId = peerUserId,
                clientMessageId = clientMessageId,
                body = body,
                photoIds = photoIds,
                media = media,
                replyToMessageId = replyToMessageId,
            ),
        )
    }

    override suspend fun send(
        chatId: Long,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>?,
        replyToMessageId: Long?,
    ): MessageDto {
        val (photoIds, media) = albumRequestFields(album)
        return api.send(chatId, SendMessageRequest(clientMessageId, body, photoIds, media, replyToMessageId))
    }

    override suspend fun uploadVideo(
        file: File,
        resuming: VideoUploadState?,
        onStarted: suspend (VideoUploadState) -> Unit,
        onProgress: (Float) -> Unit,
    ): VideoMediaDto = videoUploads.get().upload(file, VideoUploadScope.MESSAGING, resuming, onStarted, onProgress)

    override suspend fun cancelVideoUpload(state: VideoUploadState) = videoUploads.get().cancel(state)

    override suspend fun videoPlayback(videoId: Long): VideoPlaybackLinkDto = api.videoPlayback(videoId)

    override suspend fun edit(messageId: Long, body: String): MessageDto =
        api.edit(messageId, EditMessageRequest(body))

    override suspend fun delete(messageId: Long): MessageDto = api.delete(messageId)

    override suspend fun deleteChat(chatId: Long) {
        api.deleteChat(chatId)
    }

    override suspend fun markRead(chatId: Long, upToMessageId: Long) {
        api.markRead(chatId, MarkReadRequest(upToMessageId))
    }

    override suspend fun sync(cursor: Long, limit: Int): SyncPageDto =
        api.sync(cursor, limit, MessengerCapabilities.queryValue)

    override suspend fun blockedUserIds(): Set<String> = api.blocks().mapTo(mutableSetOf()) { it.userId }

    override suspend fun block(userId: String) {
        api.block(UserIdRequest(userId))
    }

    override suspend fun unblock(userId: String) {
        api.unblock(userId)
    }

    override suspend fun mutedUserIds(): Set<String> = api.mutes().mapTo(mutableSetOf()) { it.userId }

    override suspend fun mute(userId: String) {
        api.mute(UserIdRequest(userId))
    }

    override suspend fun unmute(userId: String) {
        api.unmute(userId)
    }
}

private class ProgressRequestBody(
    private val bytes: ByteArray,
    private val type: MediaType,
    private val onProgress: (Float) -> Unit,
) : RequestBody() {
    override fun contentType(): MediaType = type
    override fun contentLength(): Long = bytes.size.toLong()
    override fun writeTo(sink: BufferedSink) {
        var written = 0
        while (written < bytes.size) {
            val count = minOf(PROGRESS_STEP, bytes.size - written)
            sink.write(bytes, written, count)
            written += count
            sink.flush()
            onProgress(written.toFloat() / bytes.size)
        }
    }

    private companion object {
        const val PROGRESS_STEP = 32 * 1024
    }
}
