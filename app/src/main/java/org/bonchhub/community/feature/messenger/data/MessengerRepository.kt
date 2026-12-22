package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.video.data.VideoPreparation
import org.bonchhub.community.core.video.data.VideoPreparationException
import org.bonchhub.community.core.video.data.VideoUploadException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.messenger.data.local.ChatEntity
import org.bonchhub.community.feature.messenger.data.local.ChatMemberEntity
import org.bonchhub.community.feature.messenger.data.local.ChatMessageEntity
import org.bonchhub.community.feature.messenger.data.local.ChatOutboxEntity
import org.bonchhub.community.feature.messenger.data.local.MessengerDao
import org.bonchhub.community.feature.messenger.data.local.OutboxKind
import org.bonchhub.community.feature.messenger.data.local.mergeMessage
import org.bonchhub.community.feature.messenger.data.realtime.MessengerRealtime
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeSignal
import org.bonchhub.community.feature.messenger.domain.ChatGroup
import org.bonchhub.community.feature.messenger.domain.ChatMessage
import org.bonchhub.community.feature.messenger.domain.ChatPeer
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.messenger.domain.GroupMember
import org.bonchhub.community.feature.messenger.domain.GroupRole
import org.bonchhub.community.feature.messenger.domain.MAX_MESSAGE_PHOTOS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.bonchhub.community.feature.messenger.domain.reactionsShowing
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessengerRepository @Inject constructor(
    private val dao: MessengerDao,
    private val remote: MessengerRemoteDataSource,
    private val realtime: MessengerRealtime,
    private val relationsSection: DocumentSection<MessengerRelationsDto, MessengerRelations>,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    private val json: Json,
    private val photoFiles: MessengerPhotoFiles,
    private val uploadProgress: MessengerUploadProgress,
    private val videoPreparation: dagger.Lazy<VideoPreparation>,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val outboxLock = Mutex()

    private val syncLock = Mutex()

    private val uploadLock = Mutex()

    private val prunedOwners = HashSet<String>()

    val uploadFractions: Flow<Map<String, Float>> get() = uploadProgress.progress

    private val ownerUserId: Flow<String?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeChats(): Flow<List<ChatSummary>> = ownerUserId.flatMapLatest { owner ->
        if (owner == null) {
            flowOf(emptyList())
        } else {
            combine(dao.observeChats(owner), dao.observeAllMembers(owner)) { rows, members ->
                val namesByChat = members.groupBy { it.chatId }.mapValues { (_, chatMembers) ->
                    chatMembers.reversed().associate { it.userId to it.toDomain().displayName }
                }
                rows.map { it.toDomain(owner, namesByChat[it.chatId].orEmpty(), photoPath(owner)) }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeHeader(chatId: Long): Flow<ChatHeader?> = ownerUserId.flatMapLatest { owner ->
        if (owner == null) {
            flowOf(null)
        } else {
            dao.observeChat(owner, chatId).map { chat ->
                chat?.let {
                    val group = it.group()
                    ChatHeader(
                        peer = if (group == null) it.peer() else null,
                        group = group,
                        isMuted = it.isMuted,
                        hasUnseenReaction = it.unseenReactionJson != null,
                    )
                }
            }
        }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMembers(chatId: Long): Flow<List<GroupMember>> = ownerUserId.flatMapLatest { owner ->
        if (owner == null) {
            flowOf(emptyList())
        } else {
            dao.observeMembers(owner, chatId).map { rows -> rows.map { it.toDomain() } }
        }
    }.distinctUntilChanged()

    val currentUserId: Flow<String?> get() = ownerUserId

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUnreadTotal(): Flow<Int> = ownerUserId.flatMapLatest { owner ->
        if (owner == null) flowOf(0) else dao.observeUnreadTotal(owner)
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeChatId(chatId: Long, peerUserId: String): Flow<Long> =
        if (!isDraftChatId(chatId) || peerUserId.isBlank()) {
            flowOf(chatId)
        } else {
            ownerUserId.flatMapLatest { owner ->
                if (owner == null) {
                    flowOf(chatId)
                } else {
                    dao.observeChatWithPeer(owner, peerUserId)
                        .map { chatIdFor(openedWith = chatId, cachedWithPeer = it?.chatId) }
                }
            }.distinctUntilChanged()
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeChatWithPeer(peerUserId: String): Flow<Long?> = ownerUserId.flatMapLatest { owner ->
        if (owner == null || peerUserId.isBlank()) {
            flowOf(null)
        } else {
            dao.observeConversationWithPeer(owner, peerUserId)
        }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMessages(chatId: Long): Flow<List<ChatMessage>> = ownerUserId.flatMapLatest { owner ->
        if (owner == null) {
            flowOf(emptyList())
        } else {
            combine(dao.observeMessages(owner, chatId), dao.observeQueuedReactions(owner, chatId)) { rows, queued ->
                val desired = queued.filter { it.messageId != null }.associate { it.messageId!! to it.body }
                rows.map { row ->
                    val message = row.toDomain(owner, photoPath(owner))
                    val id = message.messageId
                    if (id == null || message.isDeleted || id !in desired) {
                        message
                    } else {
                        message.copy(reactions = reactionsShowing(message.reactions, owner, desired[id]))
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRelations(): Flow<MessengerRelations> = ownerUserId
        .flatMapLatest { owner ->
            if (owner == null) flowOf(null) else relationsSection.observe(owner)
        }
        .map { it ?: MessengerRelations() }

    suspend fun refreshChats() {
        val owner = owner() ?: return
        val chats = remote.chats()

        val entities = ArrayList<ChatEntity>(chats.size)
        val messages = ArrayList<MessageDto>(chats.size)
        val members = ArrayList<Pair<Long, List<ChatMemberEntity>>>()
        for (dto in chats) {
            val chatId = dto.chatId ?: continue
            entities += dto.toEntity(owner, chatId)
            dto.lastMessage?.let { messages += it }
            if (dto.isGroup) members += chatId to dto.memberEntities(owner, chatId)
        }

        dao.deleteChatsMissingFrom(owner, entities.map { it.chatId })
        dao.deleteOrphanedMessages(owner)
        dao.deleteOrphanedMembers(owner)
        members.forEach { (chatId, rows) -> dao.replaceMembers(owner, chatId, rows) }

        val local = dao.chats(owner).associateBy { it.chatId }
        dao.upsertChats(
            entities.map { entity ->
                val known = local[entity.chatId] ?: return@map entity
                entity.copy(updatedAt = maxOf(entity.updatedAt, known.updatedAt))
            },
        )
        messages.forEach { storeServerMessage(owner, it) }

        entities.mapNotNull { it.lastEventId }.maxOrNull()?.let { dao.advanceCursor(owner, it) }
    }

    suspend fun loadOlderMessages(chatId: Long): Boolean {
        val owner = owner() ?: return false
        if (isDraftChatId(chatId)) return false

        val before = dao.oldestMessageId(owner, chatId)
        val page = remote.messages(chatId, before, MESSAGE_PAGE_SIZE)
        page.messages.forEach { storeServerMessage(owner, it) }
        return page.nextBeforeMessageId != null
    }

    suspend fun refreshMessages(chatId: Long) {
        val owner = owner() ?: return
        if (isDraftChatId(chatId)) return
        val page = remote.messages(chatId, beforeMessageId = null, limit = MESSAGE_PAGE_SIZE)
        page.messages.forEach { storeServerMessage(owner, it) }
    }

    suspend fun openDirectChat(peerUserId: String): Long {
        val owner = owner() ?: error("Открыть чат можно только с активной сессией")

        dao.chatWithPeer(owner, peerUserId)?.let { return it.chatId }

        val resolved = remote.resolveDirect(peerUserId)
        val chatId = resolved.chatId
        if (chatId != null) {
            dao.upsertChat(resolved.toEntity(owner, chatId))
            resolved.lastMessage?.let { storeServerMessage(owner, it) }
            return chatId
        }

        return outboxLock.withLock {
            dao.chatWithPeer(owner, peerUserId)?.chatId ?: run {
                val draftId = dao.nextDraftChatId(owner)
                val now = clock.instant()
                dao.upsertChat(
                    resolved.toEntity(owner, draftId).copy(createdAt = now, updatedAt = now),
                )
                draftId
            }
        }
    }

    suspend fun sendMessage(chatId: Long, body: String, replyToMessageId: Long? = null) {
        val owner = owner() ?: return
        val text = body.trim()
        if (text.isEmpty()) return

        val clientMessageId = UUID.randomUUID().toString()
        val localId = ChatMessageEntity.localIdFor(clientMessageId)
        val now = clock.instant()

        outboxLock.withLock {
            val chat = dao.chat(owner, chatId)
            val reply = replyFields(owner, chatId, replyToMessageId)
            dao.upsertMessage(
                ChatMessageEntity(
                    ownerUserId = owner,
                    localId = localId,
                    chatId = chatId,
                    messageId = null,
                    senderUserId = owner,
                    clientMessageId = clientMessageId,
                    body = text,
                    messageType = "text",
                    sentAt = now,
                    deliveredAt = null,
                    readAt = null,
                    editedAt = null,
                    deletedAt = null,
                    version = 1,
                    isDeleted = false,
                    replyToMessageId = reply?.first,
                    replyJson = reply?.second,
                ),
            )
            dao.upsertMutation(
                ChatOutboxEntity(
                    ownerUserId = owner,
                    id = UUID.randomUUID().toString(),
                    kind = OutboxKind.SEND.wireName,
                    chatId = chatId,
                    peerUserId = chat?.peerUserId?.takeIf { isDraftChatId(chatId) },
                    localMessageId = localId,
                    clientMessageId = clientMessageId,
                    messageId = null,
                    body = text,
                    createdAt = now,
                    replyToMessageId = reply?.first,
                ),
            )
            dao.touchChat(owner, chatId, now)
        }

        scope.launch { drainOutbox() }
    }

    suspend fun stagePhoto(uri: android.net.Uri): StagedPhoto {
        val owner = owner() ?: error("Отправить фото можно только с активной сессией")
        return if (videoPreparation.get().isVideo(uri)) photoFiles.stageVideo(owner, uri) else photoFiles.stage(owner, uri)
    }

    suspend fun discardStagedPhotos(photos: List<StagedPhoto>) {
        val owner = owner() ?: return
        photoFiles.delete(owner, photos.map { it.file })
    }

    fun discardStagedPhotosLater(photos: List<StagedPhoto>) {
        scope.launch { discardStagedPhotos(photos) }
    }

    suspend fun sendPhotos(chatId: Long, photos: List<StagedPhoto>, caption: String, replyToMessageId: Long? = null) {
        val owner = owner() ?: return
        val album = photos.take(MAX_MESSAGE_PHOTOS)
        if (album.isEmpty()) return
        val text = caption.trim()

        val clientMessageId = UUID.randomUUID().toString()
        val localId = ChatMessageEntity.localIdFor(clientMessageId)
        val now = clock.instant()
        album.forEach { uploadProgress.set(it.file, 0f) }

        outboxLock.withLock {
            val chat = dao.chat(owner, chatId)
            val reply = replyFields(owner, chatId, replyToMessageId)
            dao.upsertMessage(
                ChatMessageEntity(
                    ownerUserId = owner,
                    localId = localId,
                    chatId = chatId,
                    messageId = null,
                    senderUserId = owner,
                    clientMessageId = clientMessageId,
                    replyToMessageId = reply?.first,
                    replyJson = reply?.second,
                    body = text.ifEmpty { null },
                    messageType = if (album.any { it.video != null }) MESSAGE_TYPE_MEDIA else MESSAGE_TYPE_PHOTO,
                    sentAt = now,
                    deliveredAt = null,
                    readAt = null,
                    editedAt = null,
                    deletedAt = null,
                    version = 1,
                    isDeleted = false,
                    photosJson = encodeStoredPhotos(
                        album.map { staged ->
                            StoredMessagePhoto(
                                width = staged.width,
                                height = staged.height,
                                file = staged.file,
                                video = staged.video?.let { StoredMessageVideo(it.durationMs, it.hasAudio) },
                            )
                        },
                    ),
                ),
            )
            dao.upsertMutation(
                ChatOutboxEntity(
                    ownerUserId = owner,
                    id = UUID.randomUUID().toString(),
                    kind = OutboxKind.SEND.wireName,
                    chatId = chatId,
                    peerUserId = chat?.peerUserId?.takeIf { isDraftChatId(chatId) },
                    localMessageId = localId,
                    clientMessageId = clientMessageId,
                    messageId = null,
                    body = text,
                    createdAt = now,
                    replyToMessageId = reply?.first,
                    photosJson = encodePendingPhotos(
                        album.map { staged ->
                            PendingMessagePhoto(
                                file = staged.file,
                                width = staged.width,
                                height = staged.height,
                                video = staged.video?.let { PendingMessageVideo(it.durationMs, it.hasAudio) },
                            )
                        },
                    ),
                ),
            )
            dao.touchChat(owner, chatId, now)
        }
        scope.launch { drainOutbox() }
    }

    suspend fun editMessage(localId: String, body: String) {
        val owner = owner() ?: return
        val text = body.trim()

        outboxLock.withLock {
            val message = dao.messageByLocalId(owner, localId) ?: return@withLock
            val messageId = message.messageId ?: return@withLock
            if (text.isEmpty() && message.photosJson == null) return@withLock
            dao.upsertMessage(
                message.copy(body = text.ifEmpty { null }, editedAt = clock.instant(), version = message.version + 1),
            )
            dao.upsertMutation(
                ChatOutboxEntity(
                    ownerUserId = owner,
                    id = UUID.randomUUID().toString(),
                    kind = OutboxKind.EDIT.wireName,
                    chatId = message.chatId,
                    peerUserId = null,
                    localMessageId = localId,
                    clientMessageId = null,
                    messageId = messageId,
                    body = text,
                    createdAt = clock.instant(),
                ),
            )
        }
        scope.launch { drainOutbox() }
    }

    suspend fun deleteMessage(localId: String) {
        val owner = owner() ?: return

        outboxLock.withLock {
            val message = dao.messageByLocalId(owner, localId) ?: return@withLock
            val messageId = message.messageId
            if (messageId == null) {
                dao.deleteMessage(owner, localId)
                message.clientMessageId?.let { clientMessageId ->
                    val started = dao.pendingMutations(owner)
                        .filter { it.clientMessageId == clientMessageId }
                        .flatMap { decodePendingPhotos(it.photosJson).orEmpty() }
                        .mapNotNull { it.video?.upload?.toState() }
                    if (started.isNotEmpty()) scope.launch { started.forEach { remote.cancelVideoUpload(it) } }
                    dao.deleteSendFor(owner, clientMessageId)
                }
                decodeStoredPhotos(message.photosJson)?.mapNotNull { it.file }?.takeIf { it.isNotEmpty() }?.let { files ->
                    uploadProgress.clear(files)
                    photoFiles.delete(owner, files)
                }
                return@withLock
            }
            dao.upsertMessage(
                message.copy(
                    body = null,
                    isDeleted = true,
                    deletedAt = clock.instant(),
                    editedAt = null,
                    failure = null,
                ),
            )
            dao.upsertMutation(
                ChatOutboxEntity(
                    ownerUserId = owner,
                    id = UUID.randomUUID().toString(),
                    kind = OutboxKind.DELETE.wireName,
                    chatId = message.chatId,
                    peerUserId = null,
                    localMessageId = localId,
                    clientMessageId = null,
                    messageId = messageId,
                    body = null,
                    createdAt = clock.instant(),
                ),
            )
        }
        scope.launch { drainOutbox() }
    }

    suspend fun retry(localId: String) {
        val owner = owner() ?: return
        outboxLock.withLock {
            dao.setMessageFailure(owner, localId, failure = null)
            dao.pendingMutations(owner)
                .filter { it.localMessageId == localId }
                .forEach { dao.upsertMutation(it.copy(lastError = null)) }
        }
        scope.launch { drainOutbox() }
    }

    suspend fun deleteChat(chatId: Long) {
        val owner = owner() ?: return
        dao.purgeChat(owner, chatId)
        if (chatId > 0) remote.deleteChat(chatId)
    }

    suspend fun markRead(chatId: Long) {
        val owner = owner() ?: return
        val upTo = dao.newestMessageId(owner, chatId) ?: return
        dao.clearUnread(owner, chatId)
        dao.setUnseenReaction(owner, chatId, null)
        dao.markReadThrough(
            ownerUserId = owner,
            chatId = chatId,
            senderUserId = owner,
            upToMessageId = upTo,
            readAt = clock.instant(),
        )
        if (chatId > 0) runCatching { remote.markRead(chatId, upTo) }
    }

    suspend fun refreshChat(chatId: Long) {
        val owner = owner() ?: return
        if (chatId <= 0) return
        storeChat(owner, remote.chat(chatId))
    }

    suspend fun createGroup(
        title: String,
        memberUserIds: List<String>,
        clientChatId: String,
        avatarJpeg: ByteArray?,
    ): Long {
        val owner = owner() ?: error("Создать группу можно только с активной сессией")
        val photoId = avatarJpeg?.let { remote.uploadPhoto(it).id }
        val chat = groupCall { remote.createGroup(title, memberUserIds, clientChatId, photoId) }
        return storeChat(owner, chat) ?: error("Сервер не назвал созданную группу")
    }

    suspend fun ensureChat(chatId: Long) {
        val owner = owner() ?: return
        if (chatId > 0 && dao.chat(owner, chatId) == null) refreshChat(chatId)
    }

    suspend fun renameGroup(chatId: Long, title: String) = groupWrite { remote.renameGroup(chatId, title) }

    suspend fun setGroupAvatar(chatId: Long, jpeg: ByteArray?) {
        val photoId = jpeg?.let { remote.uploadPhoto(it).id }
        groupWrite { remote.setGroupAvatar(chatId, photoId) }
    }

    suspend fun addGroupMembers(chatId: Long, userIds: List<String>) =
        groupWrite { remote.addGroupMembers(chatId, userIds) }

    suspend fun removeGroupMember(chatId: Long, userId: String) =
        groupWrite { remote.removeGroupMember(chatId, userId) }

    suspend fun setGroupMemberRole(chatId: Long, userId: String, role: GroupRole) =
        groupWrite { remote.setGroupMemberRole(chatId, userId, role.wireName) }

    suspend fun leaveGroup(chatId: Long) {
        val owner = owner() ?: return
        remote.leaveGroup(chatId)
        dao.purgeChat(owner, chatId)
    }

    suspend fun setChatMuted(chatId: Long, muted: Boolean) {
        val owner = owner() ?: return
        val before = dao.chat(owner, chatId)?.isMuted ?: return
        dao.setMuted(owner, chatId, muted)
        try {
            remote.setChatMuted(chatId, muted)
        } catch (error: Exception) {
            dao.setMuted(owner, chatId, before)
            throw error
        }
    }

    private suspend fun groupWrite(call: suspend () -> ChatDto) {
        val owner = owner() ?: return
        storeChat(owner, groupCall(call))
    }

    private suspend fun groupCall(call: suspend () -> ChatDto): ChatDto = try {
        call()
    } catch (error: ApiException) {
        if (error.statusCode == 403 && error.code == MEMBERS_UNAVAILABLE) {
            val ids = error.detail?.get("userIds")?.let { element ->
                runCatching { element.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull()
            }.orEmpty()
            throw MembersUnavailableException(ids)
        }
        throw error
    }

    private suspend fun storeChat(owner: String, dto: ChatDto): Long? {
        val chatId = dto.chatId ?: return null
        val entity = dto.toEntity(owner, chatId)
        val known = dao.chat(owner, chatId)
        dao.upsertChat(
            known?.let {
                entity.copy(
                    updatedAt = maxOf(entity.updatedAt, it.updatedAt),
                    unseenReactionJson = entity.unseenReactionJson ?: it.unseenReactionJson,
                )
            } ?: entity,
        )
        if (dto.isGroup) dao.replaceMembers(owner, chatId, dto.memberEntities(owner, chatId))
        dto.lastMessage?.let { storeServerMessage(owner, it) }
        return chatId
    }

    private fun scheduleMemberRefresh(chatId: Long) {
        synchronized(memberRefreshLock) {
            if (chatId in memberRefreshRunning) {
                memberRefreshAgain += chatId
                return
            }
            memberRefreshRunning += chatId
        }
        scope.launch {
            while (true) {
                runCatching { refreshChat(chatId) }
                synchronized(memberRefreshLock) {
                    if (!memberRefreshAgain.remove(chatId)) {
                        memberRefreshRunning -= chatId
                        return@launch
                    }
                }
            }
        }
    }

    private val memberRefreshLock = Any()
    private val memberRefreshRunning = HashSet<Long>()
    private val memberRefreshAgain = HashSet<Long>()

    suspend fun refreshRelations() {
        val owner = owner() ?: return
        relationsSection.refresh(owner)
    }

    suspend fun setBlocked(userId: String, blocked: Boolean) {
        val owner = owner() ?: return
        relationsSection.edit(
            userId = owner,
            empty = MessengerRelationsDto(),
            change = { document ->
                document.copy(
                    blocked = if (blocked) {
                        (document.blocked + userId).distinct()
                    } else {
                        document.blocked - userId
                    },
                )
            },
            push = { if (blocked) remote.block(userId) else remote.unblock(userId) },
        )
    }

    suspend fun setMuted(userId: String, muted: Boolean) {
        val owner = owner() ?: return
        relationsSection.edit(
            userId = owner,
            empty = MessengerRelationsDto(),
            change = { document ->
                document.copy(
                    muted = if (muted) {
                        (document.muted + userId).distinct()
                    } else {
                        document.muted - userId
                    },
                )
            },
            push = { if (muted) remote.mute(userId) else remote.unmute(userId) },
        )
    }

    fun startObservingRealtime() {
        scope.launch {
            realtime.signals.collect { signal ->
                when (signal) {
                    is RealtimeSignal.Connected -> {
                        runCatching { refreshChats() }
                    }

                    is RealtimeSignal.Event -> {
                        applyEvent(signal.event)
                        realtime.acknowledge(signal.event.eventId)
                    }

                    is RealtimeSignal.ResyncRequired -> runCatching { resync() }
                }
            }
        }
    }

    suspend fun connectRealtime() {
        val owner = owner() ?: return
        realtime.connect(dao.cursor(owner) ?: 0)
    }

    fun disconnectRealtime() {
        realtime.disconnect()
    }

    val connectionState = realtime.state

    suspend fun catchUp() = syncLock.withLock {
        val owner = owner() ?: return@withLock
        var cursor = dao.cursor(owner) ?: 0
        var pages = 0
        while (pages < MAX_SYNC_PAGES) {
            val page = remote.sync(cursor, SYNC_PAGE_SIZE)
            if (page.resyncRequired) {
                resync()
                return@withLock
            }
            page.events.forEach { applyEvent(it) }
            cursor = page.nextCursor
            dao.advanceCursor(owner, cursor)
            if (!page.hasMore) return@withLock
            pages += 1
        }
        resync()
    }

    private suspend fun resync() {
        refreshChats()
    }

    private suspend fun applyEvent(event: RealtimeEventDto) {
        val owner = owner() ?: return

        when (event.eventType) {
            MessengerEventType.MESSAGE_SENT,
            MessengerEventType.MESSAGE_EDITED,
            MessengerEventType.MESSAGE_DELETED,
            -> {
                val message = decodeMessage(event.payload) ?: return
                storeServerMessage(owner, message)
                if (event.eventType == MessengerEventType.MESSAGE_SENT &&
                    message.senderUserId != owner
                ) {
                    dao.adjustUnread(owner, message.chatId, delta = 1)
                    if (dao.chat(owner, message.chatId) == null) runCatching { refreshChats() }
                }
            }

            MessengerEventType.MESSAGE_DELIVERED -> {
                val ids = event.payload.messageIds()
                if (ids.isNotEmpty()) dao.markDelivered(owner, ids, clock.instant())
            }

            MessengerEventType.MESSAGE_READ -> {
                val ids = event.payload.messageIds()
                if (ids.isNotEmpty()) dao.markRead(owner, ids, clock.instant())
                val isGroup = (event.chatType ?: event.payload.chatType()) == CHAT_TYPE_GROUP ||
                    dao.chat(owner, event.chatId)?.chatType == CHAT_TYPE_GROUP
                if (event.payload.readerUserId() == owner && !isGroup) dao.clearUnread(owner, event.chatId)
            }

            MessengerEventType.CHAT_DELETED -> dao.purgeChat(owner, event.chatId)

            MessengerEventType.CHAT_CREATED -> runCatching { refreshChats() }

            MessengerEventType.CHAT_UPDATED -> applyGroupHeader(owner, event)

            MessengerEventType.CHAT_READ_CHANGED -> event.payload["unreadCount"]
                ?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
                ?.let { dao.setUnread(owner, event.chatId, it) }

            MessengerEventType.CHAT_MUTE_CHANGED -> event.payload["muted"]
                ?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() }
                ?.let { dao.setMuted(owner, event.chatId, it) }

            MessengerEventType.MESSAGE_REACTIONS_CHANGED -> runCatching {
                json.decodeFromJsonElement(MessageReactionsDto.serializer(), event.payload)
            }.getOrNull()?.let { storeReactions(owner, it) }

            MessengerEventType.CHAT_UNSEEN_REACTION_CHANGED -> {
                val unseen = event.payload["unseenReaction"]
                    ?.takeIf { it !is JsonNull }
                    ?.let { runCatching { json.decodeFromJsonElement(UnseenReactionDto.serializer(), it) }.getOrNull() }
                dao.setUnseenReaction(owner, event.chatId, encodeUnseenReaction(unseen))
            }

            else -> Unit
        }

        dao.advanceCursor(owner, event.eventId)
    }

    private suspend fun applyGroupHeader(owner: String, event: RealtimeEventDto) {
        val chat = dao.chat(owner, event.chatId)
        if (chat == null) {
            runCatching { refreshChats() }
            return
        }
        val payload = event.payload
        val title = payload["title"]
            ?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val memberCount = payload["memberCount"]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
        var updated = chat.copy(
            title = title ?: chat.title,
            memberCount = memberCount ?: chat.memberCount,
        )
        if (payload.containsKey("avatar")) {
            val photo = payload["avatar"]
                ?.takeIf { it !is JsonNull }
                ?.let { runCatching { json.decodeFromJsonElement(PhotoDto.serializer(), it) }.getOrNull() }
                ?.toGroupPhoto()
            updated = updated.copy(
                groupPhotoId = photo?.id,
                groupPhotoThumbnailUrl = photo?.thumbnailUrl,
                groupPhotoPreviewUrl = photo?.previewUrl,
                groupPhotoPlaceholder = photo?.placeholder,
            )
        }
        if (updated != chat) dao.upsertChat(updated)
        val membersChanged = payload["membersChanged"]
            ?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() } == true
        if (membersChanged) scheduleMemberRefresh(event.chatId)
    }

    suspend fun drainOutbox() {
        val owner = owner() ?: return
        pruneOutboxFiles(owner)
        if (!uploadLock.withLock { uploadQueuedPhotos(owner) }) return
        outboxLock.withLock { drainQueue(owner) }
    }

    private suspend fun drainQueue(owner: String) {
        for (queued in dao.pendingMutations(owner)) {
            val mutation = dao.mutation(owner, queued.id) ?: continue
            if (mutation.lastError != null) continue
            if (OutboxKind.of(mutation.kind) == OutboxKind.REACT) {
                drainReaction(owner, mutation)
                continue
            }
            try {
                perform(owner, mutation)
                dao.deleteMutation(owner, mutation.id)
                dao.setMessageFailure(owner, mutation.localMessageId, failure = null)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (isWorthRetrying(error)) {
                    dao.upsertMutation(mutation.copy(attempts = mutation.attempts + 1))
                    return
                }
                markRefused(owner, mutation, error)
            }
        }
    }

    private suspend fun drainReaction(owner: String, mutation: ChatOutboxEntity) {
        val token = mutation.clientMessageId.orEmpty()
        try {
            perform(owner, mutation)
            dao.deleteReactionIfUnchanged(owner, mutation.id, token)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (!isWorthRetrying(error)) dao.deleteReactionIfUnchanged(owner, mutation.id, token)
        }
    }

    private suspend fun markRefused(owner: String, mutation: ChatOutboxEntity, error: Exception) {
        val reason = error.message ?: failureOf(error)
        if (OutboxKind.of(mutation.kind) == OutboxKind.SEND) {
            dao.upsertMutation(mutation.copy(attempts = mutation.attempts + 1, lastError = reason))
        } else {
            dao.deleteMutation(owner, mutation.id)
        }
        dao.setMessageFailure(owner, mutation.localMessageId, failure = failureOf(error))
        decodePendingPhotos(mutation.photosJson)?.let { photos -> uploadProgress.clear(photos.map { it.file }) }
    }

    private suspend fun uploadQueuedPhotos(owner: String): Boolean {
        val queued = dao.pendingMutations(owner).filter {
            it.lastError == null && it.photosJson != null && OutboxKind.of(it.kind) == OutboxKind.SEND
        }
        for (row in queued) {
            try {
                uploadAlbum(owner, row.id, force = false, holdsOutbox = false)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: AlbumWithdrawnException) {
                continue
            } catch (error: Exception) {
                if (isWorthRetrying(error)) return false
                outboxLock.withLock { dao.mutation(owner, row.id)?.let { markRefused(owner, it, error) } }
            }
        }
        return true
    }

    private suspend fun uploadAlbum(owner: String, outboxId: String, force: Boolean, holdsOutbox: Boolean): List<MediaRefDto> {
        suspend fun <T> outbox(block: suspend () -> T): T = if (holdsOutbox) block() else outboxLock.withLock { block() }

        suspend fun updateEntry(index: Int, change: (PendingMessagePhoto) -> PendingMessagePhoto) = outbox {
            val row = dao.mutation(owner, outboxId) ?: throw AlbumWithdrawnException()
            val photos = decodePendingPhotos(row.photosJson)?.toMutableList()
            if (photos != null && index in photos.indices) {
                photos[index] = change(photos[index])
                dao.upsertMutation(row.copy(photosJson = encodePendingPhotos(photos)))
            }
        }

        val start = dao.mutation(owner, outboxId) ?: throw AlbumWithdrawnException()
        val count = decodePendingPhotos(start.photosJson)?.size ?: 0
        for (index in 0 until count) {
            val current = decodePendingPhotos(dao.mutation(owner, outboxId)?.photosJson)
                ?: throw AlbumWithdrawnException()
            val photo = current[index]
            if (!force && photo.usableUpload(clock.instant()) != null) continue
            val video = photo.video
            val uploaded = if (video == null) {
                val bytes = photoFiles.read(owner, photo.file) ?: throw MissingPhotoException()
                val dto = remote.uploadPhoto(bytes) { fraction ->
                    uploadProgress.set(photo.file, fraction.coerceIn(0.04f, 0.95f))
                }
                dto.toStored() ?: throw IllegalStateException("Сервер вернул фото без адреса")
            } else {
                uploadVideo(owner, photo, video) { state ->
                    try {
                        updateEntry(index) { entry ->
                            entry.copy(video = entry.video?.copy(upload = state.toStored()))
                        }
                    } catch (withdrawn: AlbumWithdrawnException) {
                        remote.cancelVideoUpload(state)
                        throw withdrawn
                    }
                }
            }
            updateEntry(index) { it.copy(uploaded = uploaded, uploadedAtMillis = clock.instant().toEpochMilli()) }
            uploaded.previewUrl?.let { photoFiles.seedCache(owner, photo.file, it) }
            uploadProgress.set(photo.file, 0.95f)
        }
        val done = decodePendingPhotos(dao.mutation(owner, outboxId)?.photosJson)
            ?: throw AlbumWithdrawnException()
        return done.map { photo ->
            val uploaded = photo.usableUpload(clock.instant()) ?: throw IllegalStateException("Фото не загружено")
            MediaRefDto(type = uploaded.mediaType, id = uploaded.id ?: throw IllegalStateException("Фото не загружено"))
        }
    }

    private suspend fun uploadVideo(
        owner: String,
        photo: PendingMessagePhoto,
        video: PendingMessageVideo,
        onStarted: suspend (org.bonchhub.community.core.video.data.VideoUploadState) -> Unit,
    ): StoredMessagePhoto {
        val report: (Float) -> Unit = { fraction -> uploadProgress.set(photo.file, fraction.coerceIn(0.04f, 0.95f)) }
        var prepared = photoFiles.file(owner, preparedVideoFileName(photo.file))
        if (!prepared.isFile) {
            val source = photoFiles.file(owner, videoSourceFileName(photo.file))
            if (!source.isFile) throw MissingPhotoException(video = true)
            val made = videoPreparation.get().prepare(android.net.Uri.fromFile(source)) { report(it * VIDEO_PREPARE_SHARE) }
            prepared = photoFiles.keepPreparedVideo(owner, photo.file, made.file)
        }
        val dto = remote.uploadVideo(
            file = prepared,
            resuming = video.upload?.toState(),
            onStarted = onStarted,
            onProgress = { report(VIDEO_PREPARE_SHARE + it * (1 - VIDEO_PREPARE_SHARE)) },
        )
        return dto.toStoredMessageVideo() ?: throw IllegalStateException("Сервер вернул видео без обложки")
    }

    private suspend fun forgetUploads(owner: String, outboxId: String) {
        val row = dao.mutation(owner, outboxId) ?: return
        val photos = decodePendingPhotos(row.photosJson) ?: return
        dao.upsertMutation(
            row.copy(
                photosJson = encodePendingPhotos(
                    photos.map { it.copy(uploaded = null, uploadedAtMillis = null, video = it.video?.copy(upload = null)) },
                ),
            ),
        )
    }

    private suspend fun pruneOutboxFiles(owner: String) = outboxLock.withLock {
        if (!prunedOwners.add(owner)) return@withLock
        val keep = HashSet<String>()
        dao.pendingMutations(owner).forEach { row ->
            decodePendingPhotos(row.photosJson)?.forEach { keep += it.file }
        }
        for (message in dao.messagesWithLocalPhotos(owner)) {
            val photos = decodeStoredPhotos(message.photosJson) ?: continue
            if (message.messageId == null) {
                keep += photos.mapNotNull { it.file }
            } else {
                dao.setMessagePhotos(owner, message.localId, encodeStoredPhotos(photos.map { it.copy(file = null) }))
            }
        }
        runCatching { photoFiles.prune(owner, keep) }
    }

    private fun photoPath(owner: String): (String) -> String? = { name -> photoFiles.file(owner, name).absolutePath }

    suspend fun setReaction(localId: String, emoji: String?) {
        val owner = owner() ?: return
        val message = dao.messageByLocalId(owner, localId) ?: return
        val messageId = message.messageId ?: return
        if (message.isDeleted || message.serviceJson != null) return
        dao.upsertMutation(
            ChatOutboxEntity(
                ownerUserId = owner,
                id = reactionOutboxId(messageId),
                kind = OutboxKind.REACT.wireName,
                chatId = message.chatId,
                peerUserId = null,
                localMessageId = localId,
                clientMessageId = UUID.randomUUID().toString(),
                messageId = messageId,
                body = emoji?.let(ReactionCatalog::canonical),
                createdAt = clock.instant(),
            ),
        )
        scope.launch { drainOutbox() }
    }

    private suspend fun storeReactions(owner: String, dto: MessageReactionsDto) {
        val reactions = encodeReactions(dto.reactions) ?: return
        dao.setReactions(owner, dto.messageId, reactions, dto.reactionsVersion)
    }

    private suspend fun replyFields(owner: String, chatId: Long, replyToMessageId: Long?): Pair<Long, String?>? {
        replyToMessageId ?: return null
        val original = dao.messageByServerId(owner, replyToMessageId)
            ?.takeIf { it.chatId == chatId && !it.isDeleted && it.serviceJson == null }
            ?: return null
        return replyToMessageId to encodeStoredReply(StoredReply.quoting(original))
    }

    private suspend fun perform(owner: String, mutation: ChatOutboxEntity) {
        when (OutboxKind.of(mutation.kind)) {
            OutboxKind.SEND -> {
                val clientMessageId = mutation.clientMessageId ?: return
                val body = mutation.body.orEmpty()
                val album = decodePendingPhotos(mutation.photosJson)
                suspend fun send(media: List<MediaRefDto>?) {
                    if (isDraftChatId(mutation.chatId)) {
                        val peerUserId = checkNotNull(mutation.peerUserId) {
                            "Черновик чата ${mutation.chatId} без собеседника"
                        }
                        val response = remote.sendDirect(peerUserId, clientMessageId, body, media, mutation.replyToMessageId)
                        val chatId = response.chat.chatId ?: response.message.chatId
                        dao.materialiseDraft(
                            ownerUserId = owner,
                            draftChatId = mutation.chatId,
                            chat = response.chat.toEntity(owner, chatId),
                        )
                        storeServerMessage(owner, response.message)
                    } else {
                        storeServerMessage(
                            owner,
                            remote.send(mutation.chatId, clientMessageId, body, media, mutation.replyToMessageId),
                        )
                    }
                }
                if (album == null) {
                    send(media = null)
                    return
                }
                val ids = uploadAlbum(owner, mutation.id, force = false, holdsOutbox = true)
                try {
                    send(ids)
                } catch (error: ApiException) {
                    if (error.statusCode != 409) throw error
                    forgetUploads(owner, mutation.id)
                    send(uploadAlbum(owner, mutation.id, force = true, holdsOutbox = true))
                }
                uploadProgress.clear(album.map { it.file })
            }

            OutboxKind.EDIT -> {
                val messageId = mutation.messageId ?: return
                storeServerMessage(owner, remote.edit(messageId, mutation.body.orEmpty()))
            }

            OutboxKind.DELETE -> {
                val messageId = mutation.messageId ?: return
                storeServerMessage(owner, remote.delete(messageId))
            }

            OutboxKind.REACT -> {
                val messageId = mutation.messageId ?: return
                val emoji = mutation.body
                val answer = if (emoji == null) remote.clearReaction(messageId) else remote.setReaction(messageId, emoji)
                storeReactions(owner, answer)
            }

            null -> Unit
        }
    }

    private fun isWorthRetrying(error: Exception): Boolean = when (error) {
        is ApiException -> error.isTransient && error.rateLimit?.scope != VIDEO_QUOTA_SCOPE
        is VideoPreparationException -> false
        is VideoUploadException.Refused -> false
        is MissingPhotoException -> false
        is AlbumWithdrawnException -> false
        is IllegalStateException -> false
        else -> true
    }

    private fun failureOf(error: Exception): String =
        (error as? MissingPhotoException)?.message
            ?: videoFailureOf(error)
            ?: (error as? ApiException)?.rateLimit?.takeIf { it.scope == VIDEO_QUOTA_SCOPE }?.message?.takeIf { it.isNotBlank() }
            ?: (error as? ApiException)?.serverMessage?.takeIf { it.isNotBlank() }
            ?: error.message
            ?: "Не удалось отправить"

    private suspend fun storeServerMessage(owner: String, dto: MessageDto) {
        val derivedLocalId = dto.localId()
        val existing = dao.messageByLocalId(owner, derivedLocalId)
            ?: dao.messageByServerId(owner, dto.messageId)
        val incoming = dto.toEntity(owner, localId = existing?.localId ?: derivedLocalId)

        dao.upsertMessage(existing?.let { mergeMessage(it, incoming) } ?: incoming)
        dao.touchChat(owner, incoming.chatId, incoming.sentAt)
        dto.clientMessageId?.let { dao.deleteSendFor(owner, it) }
    }

    private fun decodeMessage(payload: JsonObject): MessageDto? {
        val message = payload["message"] ?: return null
        return runCatching {
            json.decodeFromJsonElement(MessageDto.serializer(), message)
        }.getOrNull()
    }

    private suspend fun owner(): String? = accounts.account.first()?.userId

    private companion object {
        const val MEMBERS_UNAVAILABLE = "members_unavailable"

        const val MAX_SYNC_PAGES = 10
    }
}

internal fun isDraftChatId(chatId: Long): Boolean = chatId < 0

internal fun chatIdFor(openedWith: Long, cachedWithPeer: Long?): Long =
    if (!isDraftChatId(openedWith)) openedWith else cachedWithPeer ?: openedWith

private fun JsonObject.messageIds(): List<Long> =
    this["messageIds"]?.let { element ->
        runCatching { element.jsonArray.mapNotNull { it.jsonPrimitive.longOrNull } }.getOrNull()
    }.orEmpty()

private fun JsonObject.readerUserId(): String? =
    this["readerUserId"]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

private fun JsonObject.chatType(): String? =
    this["chatType"]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

private class AlbumWithdrawnException : Exception("album withdrawn")

class MissingPhotoException(video: Boolean = false) : Exception(
    if (video) {
        "Видео для отправки больше нет на устройстве. Удалите сообщение и отправьте видео заново."
    } else {
        "Фото для отправки больше нет на устройстве. Удалите сообщение и отправьте фото заново."
    },
)

private const val VIDEO_QUOTA_SCOPE = "media:video_quota"

private const val VIDEO_PREPARE_SHARE = 0.3f

private fun videoFailureOf(error: Exception): String? = when (error) {
    is VideoPreparationException -> when (error.reason) {
        VideoPreparationException.Reason.UNREADABLE -> "Не удалось прочитать видео. Попробуйте другое."
        VideoPreparationException.Reason.TOO_LONG -> "Видео больше 64 МБ даже после сжатия. Обрежьте его и отправьте снова."
        VideoPreparationException.Reason.DISK_FULL -> "Не хватает места на устройстве, чтобы подготовить видео."
    }
    is VideoUploadException.Refused -> error.serverMessage.takeIf { it.isNotBlank() }
    else -> null
}

data class ChatHeader(
    val peer: ChatPeer?,
    val group: ChatGroup?,
    val isMuted: Boolean,
    val hasUnseenReaction: Boolean = false,
)

class MembersUnavailableException(val userIds: List<String>) : Exception("members_unavailable")

internal fun reactionOutboxId(messageId: Long): String = "react-$messageId"
