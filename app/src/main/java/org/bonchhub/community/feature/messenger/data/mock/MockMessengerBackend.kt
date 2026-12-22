package org.bonchhub.community.feature.messenger.data.mock

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.time.AppClock
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import org.bonchhub.community.core.video.data.VideoMediaDto
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.messenger.data.CHAT_TYPE_GROUP
import org.bonchhub.community.feature.messenger.data.ChatDto
import org.bonchhub.community.feature.messenger.data.ChatParticipantDto
import org.bonchhub.community.feature.messenger.data.MEDIA_TYPE_PHOTO
import org.bonchhub.community.feature.messenger.data.MEDIA_TYPE_VIDEO
import org.bonchhub.community.feature.messenger.data.MESSAGE_TYPE_MEDIA
import org.bonchhub.community.feature.messenger.data.MESSAGE_TYPE_PHOTO
import org.bonchhub.community.feature.messenger.data.MediaRefDto
import org.bonchhub.community.feature.messenger.data.MessageMediaItemDto
import org.bonchhub.community.feature.messenger.data.VideoPlaybackLinkDto
import org.bonchhub.community.feature.messenger.domain.albumLabel
import org.bonchhub.community.feature.messenger.data.MESSAGE_TYPE_SERVICE
import org.bonchhub.community.feature.messenger.data.MESSAGE_TYPE_TEXT
import org.bonchhub.community.feature.messenger.data.MessageDto
import org.bonchhub.community.feature.messenger.data.MessengerEventType
import org.bonchhub.community.feature.messenger.data.PhotoDto
import org.bonchhub.community.feature.messenger.data.ReplyPreviewDto
import org.bonchhub.community.feature.messenger.data.MessageReactionDto
import org.bonchhub.community.feature.messenger.data.MessageReactionsDto
import org.bonchhub.community.feature.messenger.data.UnseenReactionDto
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import kotlinx.serialization.json.jsonObject
import org.bonchhub.community.feature.messenger.data.RealtimeEventDto
import org.bonchhub.community.feature.messenger.domain.GROUP_MAX_MEMBERS
import org.bonchhub.community.feature.messenger.domain.GroupRole
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import java.io.File
import org.bonchhub.community.core.time.UniversityZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class MockMessengerBackend @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val university: MockUniversitySource,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val chats = LinkedHashMap<Long, MockChat>()
    private val messages = LinkedHashMap<Long, MutableList<MessageDto>>()

    private var nextChatId = 1L
    private var nextMessageId = 1L
    private var nextEventId = 1L
    private var nextPhotoId = 1L
    private val photos = HashMap<Long, PhotoDto>()
    private var nextVideoId = 1L
    private val videos = HashMap<Long, MockVideo>()

    private val attachedPhotoIds = HashSet<Long>()
    private val attachedVideoIds = HashSet<Long>()
    private val groupCreations = HashMap<String, Long>()
    private var seededFor: String? = null

    private val _events = MutableSharedFlow<RealtimeEventDto>(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeEventDto> = _events.asSharedFlow()

    val blocked = mutableSetOf<String>()
    val muted = mutableSetOf<String>()

    suspend fun chats(): List<ChatDto> = withState { owner ->
        chats.values
            .filter { it.isVisibleTo(owner) }
            .sortedByDescending { chat ->
                lastMessage(chat.chatId)?.let { parse(it.sentAt) } ?: chat.createdAt
            }
            .map { it.toDto(owner) }
    }

    suspend fun messages(chatId: Long, beforeMessageId: Long?, limit: Int): List<MessageDto> =
        withState {
            val all = messages[chatId].orEmpty()
            all.asReversed()
                .dropWhile { beforeMessageId != null && it.messageId >= beforeMessageId }
                .take(limit)
        }

    suspend fun resolveDirect(peerUserId: String): ChatDto = withState { owner ->
        chats.values.firstOrNull { it.peerUserId == peerUserId }?.toDto(owner)
            ?: ChatDto(
                chatId = null,
                peer = participant(peerUserId),
                participants = listOfNotNull(participant(peerUserId)),
                isDraft = true,
            )
    }

    suspend fun sendDirect(
        peerUserId: String,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>? = null,
        replyToMessageId: Long? = null,
    ): Pair<ChatDto, MessageDto> =
        withState { owner ->
            val chat = chats.values.firstOrNull { it.peerUserId == peerUserId }
                ?: MockChat(
                    chatId = nextChatId++,
                    peerUserId = peerUserId,
                    createdAt = clock.instant(),
                ).also { chats[it.chatId] = it }

            val message = appendOwnMessage(chat.chatId, owner, clientMessageId, body, album, replyToMessageId)
            chat.toDto(owner) to message
        }

    suspend fun send(
        chatId: Long,
        clientMessageId: String,
        body: String,
        album: List<MediaRefDto>? = null,
        replyToMessageId: Long? = null,
    ): MessageDto = withState { owner -> appendOwnMessage(chatId, owner, clientMessageId, body, album, replyToMessageId) }

    suspend fun edit(messageId: Long, body: String): MessageDto = withState {
        mutate(messageId) { message ->
            val photoCount = message.photos?.size ?: message.media?.count { it.type != MEDIA_TYPE_VIDEO }
            if (photoCount != null) {
                val caption = body.takeIf { it.isNotEmpty() }
                message.copy(
                    body = legacyAlbumBody(photoCount, message.media?.count { it.type == MEDIA_TYPE_VIDEO } ?: 0, caption),
                    caption = caption,
                    editedAt = stamp(clock.instant()),
                    version = message.version + 1,
                )
            } else {
                message.copy(body = body, editedAt = stamp(clock.instant()), version = message.version + 1)
            }
        }.also { publish(MessengerEventType.MESSAGE_EDITED, it) }
    }

    suspend fun delete(messageId: Long): MessageDto = withState {
        mutate(messageId) {
            it.copy(
                body = null,
                caption = null,
                photos = it.photos?.let { emptyList() },
                media = it.media?.let { emptyList() },
                isDeleted = true,
                deletedAt = stamp(clock.instant()),
                reactions = emptyList(),
                reactionsVersion = (it.reactionsVersion ?: 0) + 1,
            )
        }.also { publish(MessengerEventType.MESSAGE_DELETED, it) }
    }

    suspend fun react(messageId: Long, emoji: String?): MessageReactionsDto = withState { owner ->
        val canonical = emoji?.let(ReactionCatalog::canonical)
        if (canonical != null && ReactionCatalog.All.none { ReactionCatalog.canonical(it) == canonical }) {
            throw ApiException(400, serverMessage = "Unsupported reaction")
        }
        val target = messages.values.flatten().firstOrNull { it.messageId == messageId }
            ?: throw ApiException(404, serverMessage = "Message not found")
        if (target.isDeleted) throw ApiException(409, serverMessage = "Message is deleted")
        val updated = withReaction(target, owner, canonical)
        if (updated !== target) mutate(messageId) { updated }
        reactionsOf(updated).also { if (updated !== target) emitReactions(it, owner) }
    }

    private fun withReaction(message: MessageDto, userId: String, emoji: String?): MessageDto {
        val chips = message.reactions.orEmpty()
        val current = chips.firstOrNull { userId in it.userIds }?.emoji
        if (current == emoji) return message
        val next = chips.mapNotNull { chip ->
            if (userId !in chip.userIds) chip else (chip.userIds - userId).takeIf { it.isNotEmpty() }?.let { chip.copy(count = it.size, userIds = it) }
        }.toMutableList()
        if (emoji != null) {
            val index = next.indexOfFirst { it.emoji == emoji }
            if (index >= 0) {
                next[index] = next[index].let { it.copy(count = it.count + 1, userIds = it.userIds + userId) }
            } else {
                next += MessageReactionDto(emoji = emoji, count = 1, userIds = listOf(userId))
            }
        }
        return message.copy(reactions = next, reactionsVersion = (message.reactionsVersion ?: 0) + 1)
    }

    private fun reactionsOf(message: MessageDto) = MessageReactionsDto(
        chatId = message.chatId,
        messageId = message.messageId,
        reactionsVersion = message.reactionsVersion ?: 0,
        reactions = message.reactions.orEmpty(),
    )

    private fun emitReactions(reactions: MessageReactionsDto, actorUserId: String) {
        emit(
            RealtimeEventDto(
                eventId = nextEventId++,
                eventType = MessengerEventType.MESSAGE_REACTIONS_CHANGED,
                chatId = reactions.chatId,
                messageId = reactions.messageId,
                actorUserId = actorUserId,
                payload = Json.encodeToJsonElement(MessageReactionsDto.serializer(), reactions).jsonObject,
            ),
        )
    }

    suspend fun deleteChat(chatId: Long) = withState {
        chats.remove(chatId)
        messages.remove(chatId)
    }

    suspend fun markRead(chatId: Long, upToMessageId: Long) = withState { owner ->
        messages[chatId] = messages[chatId].orEmpty().map { message ->
            if (message.senderUserId != owner && message.messageId <= upToMessageId) {
                message.copy(readAt = message.readAt ?: stamp(clock.instant()))
            } else {
                message
            }
        }.toMutableList()
    }

    suspend fun chat(chatId: Long): ChatDto = withState { owner ->
        chats[chatId]?.takeIf { it.isVisibleTo(owner) }?.toDto(owner) ?: throw notFound()
    }

    suspend fun createGroup(
        title: String,
        memberUserIds: List<String>,
        clientChatId: String,
        avatarPhotoId: Long?,
    ): ChatDto = withState { owner ->
        groupCreations[clientChatId]?.let { existing -> return@withState chats.getValue(existing).toDto(owner) }
        val unavailable = memberUserIds.filter { it in blocked || it !in names }
        if (unavailable.isNotEmpty()) throw membersUnavailable(unavailable)
        val chat = MockChat(
            chatId = nextChatId++,
            peerUserId = "",
            createdAt = clock.instant(),
            group = MockGroup(
                title = title.trim(),
                members = (listOf(owner) + memberUserIds.distinct().filter { it != owner }).toMutableList(),
                roles = mutableMapOf(owner to GroupRole.OWNER.wireName),
                avatar = avatarPhotoId?.let { photos[it] },
            ),
        )
        chats[chat.chatId] = chat
        groupCreations[clientChatId] = chat.chatId
        appendService(
            chat.chatId,
            owner,
            "group_created",
            title = title.trim(),
            targets = memberUserIds,
            photo = chat.group?.avatar,
            announce = false,
        )
        chat.toDto(owner)
    }

    suspend fun renameGroup(chatId: Long, title: String): ChatDto = withGroup(chatId) { owner, chat, group ->
        requireRole(group, owner) { it.canEditInfo }
        if (group.title != title.trim()) {
            group.title = title.trim()
            appendService(chatId, owner, "title_changed", title = group.title)
            announceHeader(chat)
        }
        chat.toDto(owner)
    }

    suspend fun setGroupAvatar(chatId: Long, photoId: Long?): ChatDto = withGroup(chatId) { owner, chat, group ->
        requireRole(group, owner) { it.canEditInfo }
        val photo = photoId?.let { photos[it] ?: throw ApiException(409, serverMessage = "Photo is no longer available") }
        group.avatar = photo
        appendService(chatId, owner, if (photo != null) "avatar_changed" else "avatar_removed", photo = photo)
        announceHeader(chat)
        chat.toDto(owner)
    }

    suspend fun addGroupMembers(chatId: Long, userIds: List<String>): ChatDto = withGroup(chatId) { owner, chat, group ->
        val newcomers = userIds.distinct().filter { it !in group.members }
        val unavailable = newcomers.filter { it in blocked || it !in names }
        if (unavailable.isNotEmpty()) throw membersUnavailable(unavailable)
        if (group.members.size + newcomers.size > GROUP_MAX_MEMBERS) throw ApiException(409, serverMessage = "Group is full")
        if (newcomers.isNotEmpty()) {
            group.members += newcomers
            appendService(chatId, owner, "members_added", targets = newcomers)
            announceHeader(chat)
        }
        chat.toDto(owner)
    }

    suspend fun removeGroupMember(chatId: Long, userId: String): ChatDto = withGroup(chatId) { owner, chat, group ->
        if (userId !in group.members) throw notFound()
        val target = GroupRole.of(group.roles[userId])
        requireRole(group, owner) { it.canRemove(target) }
        group.members -= userId
        group.roles -= userId
        appendService(chatId, owner, "member_removed", targets = listOf(userId))
        announceHeader(chat)
        chat.toDto(owner)
    }

    suspend fun setGroupMemberRole(chatId: Long, userId: String, role: String): ChatDto =
        withGroup(chatId) { owner, chat, group ->
            requireRole(group, owner) { it.canManageRoles }
            if (userId == owner) throw ApiException(400, serverMessage = "Cannot change your own role")
            if (userId !in group.members) throw notFound()
            when (GroupRole.of(role)) {
                GroupRole.OWNER -> {
                    group.roles[userId] = GroupRole.OWNER.wireName
                    group.roles[owner] = GroupRole.ADMIN.wireName
                }
                GroupRole.ADMIN -> group.roles[userId] = GroupRole.ADMIN.wireName
                GroupRole.MEMBER -> group.roles -= userId
            }
            announceHeader(chat)
            chat.toDto(owner)
        }

    suspend fun leaveGroup(chatId: Long) = withGroup(chatId) { owner, _, group ->
        if (GroupRole.of(group.roles[owner]) == GroupRole.OWNER) {
            val heir = group.members.firstOrNull { it != owner && group.roles[it] == GroupRole.ADMIN.wireName }
                ?: group.members.firstOrNull { it != owner }
            heir?.let { group.roles[it] = GroupRole.OWNER.wireName }
        }
        appendService(chatId, owner, "member_left", targets = listOf(owner), announce = false)
        group.members -= owner
        group.roles -= owner
    }

    suspend fun setChatMuted(chatId: Long, muted: Boolean) = withState {
        chats[chatId]?.muted = muted
    }

    suspend fun uploadPhoto(jpeg: ByteArray): PhotoDto = withState {
        val id = nextPhotoId++
        val file = File(context.filesDir, "mock_messaging_photos").apply { mkdirs() }
            .resolve("$id-${java.util.UUID.randomUUID()}.jpg")
        file.writeBytes(jpeg)
        val url = file.toURI().toString()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        PhotoDto(
            id = id,
            url = url,
            previewUrl = url,
            thumbnailUrl = url,
            width = bounds.outWidth.takeIf { it > 0 } ?: 1024,
            height = bounds.outHeight.takeIf { it > 0 } ?: 1024,
        ).also { photos[id] = it }
    }

    suspend fun uploadVideo(source: File): VideoMediaDto = withState {
        val id = nextVideoId++
        val folder = File(context.filesDir, "mock_messaging_videos").apply { mkdirs() }
        val base = "$id-${java.util.UUID.randomUUID()}"
        val video = folder.resolve("$base.mp4")
        source.copyTo(video, overwrite = true)
        val poster = folder.resolve("$base.jpg")
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(video.absolutePath)
            fun int(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
            val rotated = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
            val width = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val height = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val durationMs = int(MediaMetadataRetriever.METADATA_KEY_DURATION).toLong()
            val frame = retriever.getFrameAtTime(minOf(500L, durationMs / 2) * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: throw ApiException(400, code = "video_corrupted", serverMessage = "Не удалось прочитать видео.")
            poster.outputStream().use { frame.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
            frame.recycle()
            val posterUrl = poster.toURI().toString()
            val item = MessageMediaItemDto(
                type = MEDIA_TYPE_VIDEO,
                id = id,
                width = if (rotated) height else width,
                height = if (rotated) width else height,
                posterUrl = posterUrl,
                thumbnailUrl = posterUrl,
                durationMs = durationMs,
                hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes",
            )
            videos[id] = MockVideo(item, video)
            VideoMediaDto(
                id = id,
                width = item.width ?: 0,
                height = item.height ?: 0,
                durationMs = item.durationMs,
                hasAudio = item.hasAudio,
                sizeBytes = video.length(),
                posterUrl = posterUrl,
                thumbnailUrl = posterUrl,
            )
        } finally {
            retriever.release()
        }
    }

    suspend fun videoPlayback(videoId: Long): VideoPlaybackLinkDto = withState {
        val video = videos[videoId] ?: throw ApiException(404, serverMessage = "Video not found")
        VideoPlaybackLinkDto(url = video.file.toURI().toString(), expiresAt = clock.instant().epochSecond + 6 * 3600)
    }

    private suspend fun <T> withGroup(chatId: Long, block: (String, MockChat, MockGroup) -> T): T =
        withState { owner ->
            val chat = chats[chatId]?.takeIf { it.isVisibleTo(owner) } ?: throw notFound()
            val group = chat.group ?: throw ApiException(400, serverMessage = "Not a group chat")
            block(owner, chat, group)
        }

    private fun requireRole(group: MockGroup, userId: String, allowed: (GroupRole) -> Boolean) {
        if (!allowed(GroupRole.of(group.roles[userId]))) throw ApiException(403, serverMessage = "Not allowed")
    }

    private fun notFound() = ApiException(404, serverMessage = "Chat not found")

    private fun membersUnavailable(userIds: List<String>) = ApiException(
        statusCode = 403,
        code = "members_unavailable",
        serverMessage = "Some of these people cannot be added",
        detail = buildJsonObject {
            put("code", "members_unavailable")
            putJsonArray("userIds") { userIds.forEach { add(it) } }
        },
    )

    private fun announceHeader(chat: MockChat) {
        val group = chat.group ?: return
        emit(
            RealtimeEventDto(
                eventId = nextEventId++,
                eventType = MessengerEventType.CHAT_UPDATED,
                chatId = chat.chatId,
                chatType = CHAT_TYPE_GROUP,
                payload = buildJsonObject {
                    put("title", group.title)
                    put("avatar", group.avatar?.let { Json.encodeToJsonElement(PhotoDto.serializer(), it) } ?: kotlinx.serialization.json.JsonNull)
                    put("memberCount", group.members.size)
                    put("membersChanged", true)
                },
            ),
        )
    }

    private fun appendService(
        chatId: Long,
        actorUserId: String,
        action: String,
        title: String? = null,
        targets: List<String> = emptyList(),
        photo: PhotoDto? = null,
        announce: Boolean = true,
        at: Instant = clock.instant(),
    ): MessageDto {
        val message = MessageDto(
            messageId = nextMessageId++,
            chatId = chatId,
            senderUserId = actorUserId,
            clientMessageId = "mock-service-$nextMessageId",
            body = null,
            messageType = MESSAGE_TYPE_SERVICE,
            sentAt = stamp(at),
            service = serviceObject(action, title, targets, photo),
        )
        messages.getOrPut(chatId) { mutableListOf() } += message
        if (announce) publish(MessengerEventType.MESSAGE_SENT, message)
        return message
    }

    private fun serviceObject(action: String, title: String?, targets: List<String>, photo: PhotoDto?): JsonObject =
        buildJsonObject {
            put("action", action)
            if (targets.isNotEmpty()) putJsonArray("targetUserIds") { targets.forEach { add(it) } }
            title?.let { put("title", it) }
            photo?.let { put("photo", Json.encodeToJsonElement(PhotoDto.serializer(), it)) }
        }

    private fun scheduleReply(chatId: Long, ownerUserId: String) {
        scope.launch {
            delay(REPLY_DELAY_MILLIS)
            val pending = mutex.withLock {
                val chat = chats[chatId] ?: return@withLock null
                messages[chatId] = messages[chatId].orEmpty().map { message ->
                    if (message.senderUserId == ownerUserId) {
                        message.copy(
                            deliveredAt = message.deliveredAt ?: stamp(clock.instant()),
                            readAt = message.readAt ?: stamp(clock.instant()),
                        )
                    } else {
                        message
                    }
                }.toMutableList()

                val read = messages[chatId].orEmpty().filter { it.senderUserId == ownerUserId }
                val reacted = read.lastOrNull()
                    ?.takeIf { !it.isDeleted && seededRandom("mock_react", chatId, nextMessageId).nextInt(3) == 0 }
                    ?.let { target ->
                        val reactor = chat.group?.members?.firstOrNull { it != ownerUserId } ?: chat.peerUserId
                        val emoji = listOf("👍", "❤", "🔥").random(seededRandom("mock_react_emoji", chatId, nextMessageId))
                        val updated = withReaction(target, reactor, emoji)
                        mutate(target.messageId) { updated }
                        Triple(reactor, emoji, reactionsOf(updated))
                    }
                val responder = chat.group
                    ?.members
                    ?.filter { it != ownerUserId }
                    ?.takeIf { it.isNotEmpty() }
                    ?.random(seededRandom("mock_group_reply", chatId, nextMessageId))
                    ?: chat.peerUserId
                val quoted = read.lastOrNull()
                    ?.takeIf { seededRandom("mock_reply_quote", chatId, nextMessageId).nextInt(3) == 0 }
                    ?.let(::quoteOf)
                val reply = MessageDto(
                    messageId = nextMessageId++,
                    chatId = chatId,
                    senderUserId = responder,
                    clientMessageId = "mock-${nextMessageId}",
                    body = replyLine(chatId),
                    sentAt = stamp(clock.instant()),
                    deliveredAt = stamp(clock.instant()),
                    replyToMessageId = quoted?.messageId,
                    replyTo = quoted,
                )
                messages.getOrPut(chatId) { mutableListOf() } += reply
                Triple(responder, read.map { it.messageId }, reply) to reacted
            } ?: return@launch

            val (peerUserId, readIds, reply) = pending.first
            pending.second?.let { (reactor, emoji, reactions) ->
                emitReactions(reactions, reactor)
                emit(
                    RealtimeEventDto(
                        eventId = nextEventId++,
                        eventType = MessengerEventType.CHAT_UNSEEN_REACTION_CHANGED,
                        chatId = chatId,
                        actorUserId = reactor,
                        payload = buildJsonObject {
                            put("chatId", chatId)
                            put(
                                "unseenReaction",
                                Json.encodeToJsonElement(
                                    UnseenReactionDto.serializer(),
                                    UnseenReactionDto(
                                        messageId = reactions.messageId,
                                        userId = reactor,
                                        emoji = emoji,
                                        reactedAt = stamp(clock.instant()),
                                        messageBody = messages[chatId].orEmpty()
                                            .firstOrNull { it.messageId == reactions.messageId }?.body,
                                    ),
                                ),
                            )
                        },
                    ),
                )
            }
            if (readIds.isNotEmpty()) {
                emit(
                    RealtimeEventDto(
                        eventId = nextEventId++,
                        eventType = MessengerEventType.MESSAGE_READ,
                        chatId = chatId,
                        actorUserId = peerUserId,
                        payload = buildJsonObject {
                            put("readerUserId", peerUserId)
                            put("messageIds", buildJsonArray { readIds.forEach { add(JsonPrimitive(it)) } })
                        },
                    ),
                )
            }
            publish(MessengerEventType.MESSAGE_SENT, reply)
        }
    }

    private fun appendOwnMessage(
        chatId: Long,
        ownerUserId: String,
        clientMessageId: String,
        body: String,
        refs: List<MediaRefDto>? = null,
        replyToMessageId: Long? = null,
    ): MessageDto {
        val existing = messages[chatId].orEmpty().firstOrNull { it.clientMessageId == clientMessageId }
        if (existing != null) return existing
        val replyTo = replyToMessageId?.let { id ->
            messages[chatId].orEmpty().firstOrNull { it.messageId == id }?.let(::quoteOf)
                ?: throw ApiException(400, serverMessage = "Reply target is not a message of this chat")
        }

        val album = refs?.takeIf { it.isNotEmpty() }?.map { ref ->
            if (ref.type == MEDIA_TYPE_VIDEO) {
                if (ref.id in attachedVideoIds) throw ApiException(409, serverMessage = "Video is no longer available")
                videos[ref.id]?.item ?: throw ApiException(409, serverMessage = "Video is no longer available")
            } else {
                if (ref.id in attachedPhotoIds) throw ApiException(409, serverMessage = "Photo is no longer available")
                val photo = photos[ref.id] ?: throw ApiException(409, serverMessage = "Photo is no longer available")
                MessageMediaItemDto(
                    type = MEDIA_TYPE_PHOTO,
                    id = photo.id,
                    width = photo.width,
                    height = photo.height,
                    url = photo.url,
                    previewUrl = photo.previewUrl,
                    thumbnailUrl = photo.thumbnailUrl,
                )
            }
        }
        album?.forEach { if (it.type == MEDIA_TYPE_VIDEO) attachedVideoIds += it.id else attachedPhotoIds += it.id }
        val caption = body.takeIf { it.isNotEmpty() }
        val videoCount = album?.count { it.type == MEDIA_TYPE_VIDEO } ?: 0

        val message = MessageDto(
            messageId = nextMessageId++,
            chatId = chatId,
            senderUserId = ownerUserId,
            clientMessageId = clientMessageId,
            body = if (album != null) legacyAlbumBody(album.size - videoCount, videoCount, caption) else body,
            messageType = when {
                album == null -> MESSAGE_TYPE_TEXT
                videoCount > 0 -> MESSAGE_TYPE_MEDIA
                else -> MESSAGE_TYPE_PHOTO
            },
            sentAt = stamp(clock.instant()),
            caption = if (album != null) caption else null,
            photos = album?.takeIf { videoCount == 0 }?.map { photos.getValue(it.id) },
            media = album?.takeIf { videoCount > 0 },
            replyToMessageId = replyTo?.messageId,
            replyTo = replyTo,
        )
        messages.getOrPut(chatId) { mutableListOf() } += message
        scheduleReply(chatId, ownerUserId)
        return message
    }

    private fun mutate(messageId: Long, transform: (MessageDto) -> MessageDto): MessageDto {
        for ((chatId, list) in messages) {
            val index = list.indexOfFirst { it.messageId == messageId }
            if (index >= 0) {
                val updated = transform(list[index])
                messages[chatId] = list.toMutableList().apply { set(index, updated) }
                return updated
            }
        }
        error("Сообщение $messageId не найдено")
    }

    private fun publish(eventType: String, message: MessageDto) {
        emit(
            RealtimeEventDto(
                eventId = nextEventId++,
                eventType = eventType,
                chatId = message.chatId,
                messageId = message.messageId,
                actorUserId = message.senderUserId,
                payload = buildJsonObject {
                    put("message", Json.encodeToJsonElement(MessageDto.serializer(), message))
                },
            ),
        )
    }

    private fun emit(event: RealtimeEventDto) {
        _events.tryEmit(event)
    }

    private fun lastMessage(chatId: Long): MessageDto? = messages[chatId]?.lastOrNull()

    private fun MockChat.toDto(ownerUserId: String) = group?.let { group ->
        ChatDto(
            chatId = chatId,
            chatType = CHAT_TYPE_GROUP,
            title = group.title,
            peer = null,
            participants = group.members.mapNotNull { id ->
                participant(id)?.copy(role = group.roles[id] ?: GroupRole.MEMBER.wireName)
            },
            lastMessage = lastMessage(chatId),
            unreadCount = messages[chatId].orEmpty().count {
                it.senderUserId != ownerUserId && it.readAt == null
            },
            lastEventId = nextEventId,
            createdAt = stamp(createdAt),
            updatedAt = stamp(lastMessage(chatId)?.let { parse(it.sentAt) } ?: createdAt),
            avatar = group.avatar,
            memberCount = group.members.size,
            viewerRole = group.roles[ownerUserId] ?: GroupRole.MEMBER.wireName,
            muted = muted,
        )
    } ?: ChatDto(
        chatId = chatId,
        peer = participant(peerUserId),
        participants = listOfNotNull(participant(peerUserId), participant(ownerUserId)),
        muted = muted,
        lastMessage = lastMessage(chatId),
        unreadCount = messages[chatId].orEmpty().count {
            it.senderUserId != ownerUserId && it.readAt == null
        },
        lastEventId = nextEventId,
        createdAt = stamp(createdAt),
        updatedAt = stamp(lastMessage(chatId)?.let { parse(it.sentAt) } ?: createdAt),
    )

    private fun participant(userId: String): ChatParticipantDto? {
        val name = names[userId] ?: directory[userId] ?: return ChatParticipantDto(userId = userId)
        val parts = name.split(' ', limit = 2)
        return ChatParticipantDto(
            userId = userId,
            firstName = parts.firstOrNull(),
            lastName = parts.getOrNull(1),
            status = statuses[userId],
            isPublic = true,
        )
    }

    private suspend fun <T> withState(block: (ownerUserId: String) -> T): T {
        val owner = accounts.account.first()?.userId ?: error("Мессенджер требует сессии")
        university.simulateNetworkLatency()
        return mutex.withLock {
            if (seededFor != owner) seed(owner)
            block(owner)
        }
    }

    private suspend fun seed(ownerUserId: String) {
        chats.clear()
        messages.clear()
        names.clear()
        statuses.clear()
        nextChatId = 1
        nextMessageId = 1
        nextEventId = 1
        groupCreations.clear()
        seededFor = ownerUserId

        val catalog = university.catalog()
        val peers = catalog.students
            .filter { it != catalog.demoStudent }
            .sortedBy { catalog.studentIdOf(it) }
            .take(CHAT_COUNT)

        names[ownerUserId] = catalog.demoStudent
        directory.clear()
        catalog.students.forEach { directory[catalog.studentIdOf(it)] = it }
        peers.forEach { name ->
            val id = catalog.studentIdOf(name)
            names[id] = name
            val random = seededRandom("mock_messenger_status", name)
            if (catalog.statusLines.isNotEmpty() && random.nextInt(100) < 60) {
                statuses[id] = catalog.statusLines.random(random)
            }
        }

        peers.forEachIndexed { index, name ->
            val peerUserId = catalog.studentIdOf(name)
            val random = seededRandom("mock_messenger", name)
            val chat = MockChat(
                chatId = nextChatId++,
                peerUserId = peerUserId,
                createdAt = clock.instant().minus((index + 2).toLong(), ChronoUnit.DAYS),
            )
            chats[chat.chatId] = chat
            messages[chat.chatId] = seedConversation(chat, ownerUserId, random)
        }

        seedGroups(ownerUserId, peers.map { catalog.studentIdOf(it) }, catalog.students
            .filter { it != catalog.demoStudent && it !in peers }
            .sortedBy { catalog.studentIdOf(it) }
            .take(4)
            .onEach { names[catalog.studentIdOf(it)] = it }
            .map { catalog.studentIdOf(it) })
    }

    private fun seedGroups(ownerUserId: String, friends: List<String>, others: List<String>) {
        if (friends.size < 3) return
        val start = clock.instant().minus(3, ChronoUnit.DAYS)

        val course = MockChat(
            chatId = nextChatId++,
            peerUserId = "",
            createdAt = start,
            group = MockGroup(
                title = "Курсовая по сетям",
                members = (listOf(ownerUserId) + friends.take(3)).toMutableList(),
                roles = mutableMapOf(ownerUserId to GroupRole.OWNER.wireName, friends[0] to GroupRole.ADMIN.wireName),
                avatar = null,
            ),
        )
        chats[course.chatId] = course
        appendService(course.chatId, ownerUserId, "group_created", title = course.group!!.title,
            targets = friends.take(3), announce = false, at = start)
        seedGroupTalk(course, ownerUserId, start.plusSeconds(600), GROUP_LINES)

        val creator = others.firstOrNull() ?: friends.last()
        val classmates = (others.drop(1) + friends.drop(3)).take(5)
        val year = MockChat(
            chatId = nextChatId++,
            peerUserId = "",
            createdAt = start.plus(1, ChronoUnit.DAYS),
            group = MockGroup(
                title = "Поток · объявления",
                members = (listOf(creator, ownerUserId) + classmates).distinct().toMutableList(),
                roles = mutableMapOf(creator to GroupRole.OWNER.wireName),
                avatar = null,
            ),
        )
        chats[year.chatId] = year
        val yearStart = start.plus(1, ChronoUnit.DAYS)
        appendService(year.chatId, creator, "group_created", title = year.group!!.title,
            targets = classmates, announce = false, at = yearStart)
        appendService(year.chatId, creator, "members_added", targets = listOf(ownerUserId),
            announce = false, at = yearStart.plusSeconds(120))
        seedGroupTalk(year, ownerUserId, yearStart.plusSeconds(900), ANNOUNCEMENT_LINES)
    }

    private fun seedGroupTalk(chat: MockChat, ownerUserId: String, from: Instant, lines: List<String>) {
        val members = chat.group?.members.orEmpty()
        val random = seededRandom("mock_group", chat.chatId)
        var at = from
        lines.forEachIndexed { index, line ->
            at = at.plusSeconds(random.nextLong(40, 9_000))
            val sender = if (random.nextInt(100) < 25) ownerUserId else members.filter { it != ownerUserId }.random(random)
            val isLast = index == lines.lastIndex
            messages.getOrPut(chat.chatId) { mutableListOf() } += MessageDto(
                messageId = nextMessageId++,
                chatId = chat.chatId,
                senderUserId = sender,
                clientMessageId = "mock-${chat.chatId}-g$index",
                body = line,
                sentAt = stamp(at),
                deliveredAt = stamp(at),
                readAt = if (sender != ownerUserId && isLast) null else stamp(at),
            )
        }
    }

    private fun seedConversation(
        chat: MockChat,
        ownerUserId: String,
        random: Random,
    ): MutableList<MessageDto> {
        val count = random.nextInt(6, 18)
        val list = ArrayList<MessageDto>(count)
        val now = clock.instant()
        var at = now.minus(random.nextLong(1, 4), ChronoUnit.DAYS)

        repeat(count) { index ->
            val fromPeer = random.nextInt(100) < 55
            at = minOf(at.plusSeconds(random.nextLong(90, 26_000)), now.minusSeconds((count - index) * 90L))
            val isLast = index == count - 1
            val sender = if (fromPeer) chat.peerUserId else ownerUserId
            val quoted = list.lastOrNull { it.senderUserId != sender }
                ?.takeIf { random.nextInt(100) < 18 }
                ?.let(::quoteOf)
            list += MessageDto(
                messageId = nextMessageId++,
                chatId = chat.chatId,
                senderUserId = sender,
                replyToMessageId = quoted?.messageId,
                replyTo = quoted,
                reactions = (if (fromPeer) ownerUserId else chat.peerUserId)
                    .takeIf { random.nextInt(100) < 15 }
                    ?.let { reactor -> listOf(MessageReactionDto(listOf("❤", "👍", "🔥", "🤔").random(random), 1, listOf(reactor))) }
                    .orEmpty(),
                reactionsVersion = 1,
                clientMessageId = "mock-${chat.chatId}-$index",
                body = LINES.random(random),
                sentAt = stamp(at),
                deliveredAt = stamp(at),
                readAt = if (fromPeer && isLast && random.nextInt(3) == 0) null else stamp(at),
            )
        }
        return list
    }

    private val names = mutableMapOf<String, String>()

    private val directory = mutableMapOf<String, String>()
    private val statuses = mutableMapOf<String, String>()

    private fun replyLine(chatId: Long): String =
        REPLIES.random(seededRandom("mock_reply", chatId, nextMessageId))

    private fun stamp(instant: Instant): String =
        LocalDateTime.ofInstant(instant, UniversityZone).toString()

    private fun parse(raw: String?): Instant? =
        raw?.let { runCatching { LocalDateTime.parse(it).atZone(UniversityZone).toInstant() }.getOrNull() }

    private data class MockChat(
        val chatId: Long,
        val peerUserId: String,
        val createdAt: Instant,
        val group: MockGroup? = null,
        var muted: Boolean = false,
    ) {
        fun isVisibleTo(userId: String): Boolean = group == null || userId in group.members
    }

    private class MockGroup(
        var title: String,
        val members: MutableList<String>,
        val roles: MutableMap<String, String>,
        var avatar: PhotoDto?,
    )

    private companion object {
        const val CHAT_COUNT = 5
        const val REPLY_DELAY_MILLIS = 1_400L

        val LINES = listOf(
            "Привет! Ты идёшь на пары завтра?",
            "Скинь, пожалуйста, конспект по сетям",
            "Первая пара отменилась, сказали в чате группы",
            "Ага, я в 305 аудитории",
            "Спасибо большое!",
            "Лабу приняли, можно не переделывать",
            "Во сколько встречаемся у входа?",
            "Я опаздываю минут на десять",
            "Слушай, а зачёт автоматом дают?",
            "Не забудь, дедлайн в пятницу",
        )

        val GROUP_LINES = listOf(
            "Всем привет! Давайте поделим разделы",
            "Я возьму введение и обзор протоколов",
            "Тогда на мне расчётная часть",
            "Ок, а схему сети кто рисует?",
            "Могу я, в draw.io",
            "Отлично. Сдаём черновик до четверга",
            "Скину шаблон оформления вечером",
        )

        val ANNOUNCEMENT_LINES = listOf(
            "Напоминаю: завтра лекция в 513/1, а не в 220",
            "Спасибо!",
            "А семинар переносится?",
            "Нет, семинар по расписанию",
            "Кто-нибудь записал домашку по матанализу?",
        )

        val REPLIES = listOf(
            "Хорошо, договорились",
            "Сейчас посмотрю и напишу",
            "Понял, спасибо",
            "Да, конечно",
            "Буду через двадцать минут",
        )
    }
}

private fun legacyAlbumBody(photos: Int, videos: Int, caption: String?): String {
    val header = if (videos > 0) "🎬 " + albumLabel(photos, videos) else "📷 " + albumLabel(photos)
    return if (caption != null) "$header\n$caption" else header
}

private class MockVideo(val item: MessageMediaItemDto, val file: File)

private fun quoteOf(original: MessageDto): ReplyPreviewDto {
    val deleted = original.isDeleted || original.deletedAt != null
    if (deleted) return ReplyPreviewDto(messageId = original.messageId, senderUserId = original.senderUserId, isDeleted = true)
    return ReplyPreviewDto(
        messageId = original.messageId,
        senderUserId = original.senderUserId,
        body = original.body?.take(500),
        caption = original.caption.takeIf { original.photos != null || original.media != null },
        photo = original.photos?.firstOrNull(),
        photoCount = original.photos?.size,
        media = original.media?.firstOrNull(),
        mediaCount = original.media?.size,
    )
}
