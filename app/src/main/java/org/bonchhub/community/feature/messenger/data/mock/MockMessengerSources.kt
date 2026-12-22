package org.bonchhub.community.feature.messenger.data.mock

import org.bonchhub.community.feature.messenger.data.ChatDto
import org.bonchhub.community.feature.messenger.data.DirectSendResponseDto
import org.bonchhub.community.feature.messenger.data.MessageDto
import org.bonchhub.community.feature.messenger.data.MessageReactionsDto
import org.bonchhub.community.feature.messenger.data.MessagesPageDto
import org.bonchhub.community.feature.messenger.data.MessengerRemoteDataSource
import org.bonchhub.community.feature.messenger.data.MediaRefDto
import org.bonchhub.community.feature.messenger.data.PhotoDto
import org.bonchhub.community.feature.messenger.data.VideoPlaybackLinkDto
import org.bonchhub.community.core.video.data.VideoMediaDto
import org.bonchhub.community.core.video.data.VideoUploadState
import java.io.File
import kotlinx.coroutines.delay
import org.bonchhub.community.feature.messenger.data.SyncPageDto
import org.bonchhub.community.feature.messenger.data.realtime.MessengerRealtime
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeSignal
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeState
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.feature.messenger.data.realtime.TopicFrame
import org.bonchhub.community.core.coroutines.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockMessengerRemoteDataSource @Inject constructor(
    private val backend: MockMessengerBackend,
) : MessengerRemoteDataSource {
    override suspend fun chats(): List<ChatDto> = backend.chats()

    override suspend fun chat(chatId: Long): ChatDto = backend.chat(chatId)

    override suspend fun createGroup(
        title: String,
        memberUserIds: List<String>,
        clientChatId: String,
        avatarPhotoId: Long?,
    ): ChatDto = backend.createGroup(title, memberUserIds, clientChatId, avatarPhotoId)

    override suspend fun renameGroup(chatId: Long, title: String): ChatDto = backend.renameGroup(chatId, title)

    override suspend fun setGroupAvatar(chatId: Long, photoId: Long?): ChatDto =
        backend.setGroupAvatar(chatId, photoId)

    override suspend fun addGroupMembers(chatId: Long, userIds: List<String>): ChatDto =
        backend.addGroupMembers(chatId, userIds)

    override suspend fun removeGroupMember(chatId: Long, userId: String): ChatDto =
        backend.removeGroupMember(chatId, userId)

    override suspend fun setGroupMemberRole(chatId: Long, userId: String, role: String): ChatDto =
        backend.setGroupMemberRole(chatId, userId, role)

    override suspend fun leaveGroup(chatId: Long) {
        backend.leaveGroup(chatId)
    }

    override suspend fun setChatMuted(chatId: Long, muted: Boolean) {
        backend.setChatMuted(chatId, muted)
    }

    override suspend fun uploadPhoto(jpeg: ByteArray, onProgress: (Float) -> Unit): PhotoDto =
        backend.uploadPhoto(jpeg).also { onProgress(1f) }

    override suspend fun messages(
        chatId: Long,
        beforeMessageId: Long?,
        limit: Int,
    ): MessagesPageDto {
        val page = backend.messages(chatId, beforeMessageId, limit)
        return MessagesPageDto(
            chatId = chatId,
            messages = page,
            nextBeforeMessageId = if (page.size == limit) page.lastOrNull()?.messageId else null,
        )
    }

    override suspend fun resolveDirect(peerUserId: String): ChatDto = backend.resolveDirect(peerUserId)

    override suspend fun setReaction(messageId: Long, emoji: String): MessageReactionsDto =
        backend.react(messageId, emoji)

    override suspend fun clearReaction(messageId: Long): MessageReactionsDto = backend.react(messageId, null)

    override suspend fun sendDirect(
        peerUserId: String,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>?,
        replyToMessageId: Long?,
    ): DirectSendResponseDto {
        val (chat, message) = backend.sendDirect(peerUserId, clientMessageId, body, album, replyToMessageId)
        return DirectSendResponseDto(chat = chat, message = message)
    }

    override suspend fun send(
        chatId: Long,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>?,
        replyToMessageId: Long?,
    ): MessageDto = backend.send(chatId, clientMessageId, body, album, replyToMessageId)

    override suspend fun uploadVideo(
        file: File,
        resuming: VideoUploadState?,
        onStarted: suspend (VideoUploadState) -> Unit,
        onProgress: (Float) -> Unit,
    ): VideoMediaDto {
        for (step in 1..4) {
            delay(150)
            onProgress(step / 5f)
        }
        return backend.uploadVideo(file).also { onProgress(1f) }
    }

    override suspend fun cancelVideoUpload(state: VideoUploadState) = Unit

    override suspend fun videoPlayback(videoId: Long): VideoPlaybackLinkDto = backend.videoPlayback(videoId)

    override suspend fun edit(messageId: Long, body: String): MessageDto = backend.edit(messageId, body)

    override suspend fun delete(messageId: Long): MessageDto = backend.delete(messageId)

    override suspend fun deleteChat(chatId: Long) {
        backend.deleteChat(chatId)
    }

    override suspend fun markRead(chatId: Long, upToMessageId: Long) {
        backend.markRead(chatId, upToMessageId)
    }

    override suspend fun sync(cursor: Long, limit: Int): SyncPageDto =
        SyncPageDto(events = emptyList(), nextCursor = cursor, hasMore = false)

    override suspend fun blockedUserIds(): Set<String> = backend.blocked.toSet()

    override suspend fun block(userId: String) {
        backend.blocked += userId
    }

    override suspend fun unblock(userId: String) {
        backend.blocked -= userId
    }

    override suspend fun mutedUserIds(): Set<String> = backend.muted.toSet()

    override suspend fun mute(userId: String) {
        backend.muted += userId
    }

    override suspend fun unmute(userId: String) {
        backend.muted -= userId
    }
}

@Singleton
class MockMessengerRealtime @Inject constructor(
    private val backend: MockMessengerBackend,
    @param:ApplicationScope private val scope: CoroutineScope,
) : MessengerRealtime {
    private val _state = MutableStateFlow(RealtimeState.DISCONNECTED)
    override val state: StateFlow<RealtimeState> = _state.asStateFlow()

    private val _signals = Channel<RealtimeSignal>(Channel.UNLIMITED)
    override val signals: Flow<RealtimeSignal> = _signals.receiveAsFlow()

    private var relay: Job? = null

    override fun connect(cursor: Long) {
        if (relay?.isActive == true) return
        relay = scope.launch {
            _state.value = RealtimeState.CONNECTED
            _signals.send(RealtimeSignal.Connected)
            backend.events.collect { event ->
                if (event.eventId > cursor) _signals.send(RealtimeSignal.Event(event))
            }
        }
    }

    override fun disconnect() {
        relay?.cancel()
        relay = null
        _state.value = RealtimeState.DISCONNECTED
    }

    override fun acknowledge(eventId: Long) = Unit
}

@Singleton
class MockRealtimeTopics @Inject constructor() : RealtimeTopics {
    override val frames: SharedFlow<TopicFrame> = MutableSharedFlow()
    override val resubscribed: SharedFlow<Unit> = MutableSharedFlow()

    override fun setTopics(owner: String, topics: Set<String>) = Unit
}
