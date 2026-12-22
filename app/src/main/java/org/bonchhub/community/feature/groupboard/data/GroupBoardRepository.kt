package org.bonchhub.community.feature.groupboard.data

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import org.bonchhub.community.feature.groupboard.domain.GroupBoardState
import org.bonchhub.community.feature.groupboard.domain.GroupMember
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.tasks.data.TasksRepository
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroupBoardRepository @Inject constructor(
    private val remote: GroupBoardRemoteDataSource,
    private val cache: DocumentCache,
    private val accounts: AccountRepository,
    private val tasks: dagger.Lazy<TasksRepository>,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    private val mutex = Mutex()

    private var syncJob: Job? = null
    private var syncWaiters = mutableListOf<CompletableDeferred<Throwable?>>()
    private var readJob: Job? = null
    private var readAttempt = 0

    private val _problem = MutableStateFlow<GroupBoardException?>(null)

    val problem: StateFlow<GroupBoardException?> = _problem.asStateFlow()

    val owner: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    val isLive: Boolean get() = remote.isLive

    fun observe(): Flow<GroupBoardState> = states

    @OptIn(ExperimentalCoroutinesApi::class)
    private val states: SharedFlow<GroupBoardState> = owner.flatMapLatest { owner ->
        if (owner == null) {
            flowOf(GroupBoardState(overview = null, posts = emptyMap(), isLoaded = true))
        } else {
            cache.observe(key(owner), GroupBoardDocument.serializer(), GroupBoardDocument::toState)
                .map { it ?: GroupBoardState.Unknown }
        }
    }.distinctUntilChanged()
        .shareIn(scope, SharingStarted.WhileSubscribed(SHARE_STOP_MILLIS, replayExpirationMillis = 0), replay = 1)

    fun peek(): GroupBoardState? = states.replayCache.firstOrNull()

    fun observeOwnPostIds(): Flow<Set<Long>> = observe()
        .map { state -> state.posts.values.filter(GroupPost::isMine).mapTo(HashSet()) { it.id } }
        .distinctUntilChanged()

    suspend fun post(id: Long): GroupPost? {
        val owner = currentOwner() ?: return null
        return read(owner)?.posts?.firstOrNull { it.id == id }?.toDomain()
    }

    fun sync() {
        scope.launch(io) { requestSync() }
    }

    suspend fun refresh(): Throwable? = requestSync().await()

    private suspend fun requestSync(): CompletableDeferred<Throwable?> {
        val waiter = CompletableDeferred<Throwable?>()
        mutex.withLock {
            syncWaiters += waiter
            if (syncJob == null) {
                syncJob = scope.launch(io) {
                    var outcome: Throwable? = null
                    try {
                        performSync()
                    } catch (error: Throwable) {
                        outcome = error
                        if (error is CancellationException) throw error
                    } finally {
                        val waiting = withContext(NonCancellable) {
                            mutex.withLock {
                                syncJob = null
                                syncWaiters.also { syncWaiters = mutableListOf() }
                            }
                        }
                        waiting.forEach { it.complete(outcome) }
                    }
                }
            }
        }
        return waiter
    }

    private suspend fun performSync() {
        val owner = currentOwner() ?: return
        try {
            val overview = remote.overview()
            if (currentOwner() != owner) return
            val groupId = overview.group?.id
            if (groupId == null) {
                edit(owner) { GroupBoardDocument(overview = overview) }
                _problem.value = null
                return
            }
            edit(owner) { it.copy(overview = overview) }
            val since = mutex.withLock { read(owner)?.takeIf { it.cursorGroupId == groupId }?.cursor }
            val snapshot = remote.posts(since, groupId)
            if (currentOwner() != owner) return
            edit(owner) { document -> document.applying(snapshot) }
            _problem.value = null
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            val failure = groupBoardFailure(error)
            if (failure is GroupBoardException) _problem.value = failure
            edit(owner) { it }
            throw failure
        }
        flushReads()
    }

    private fun GroupBoardDocument.applying(snapshot: GroupPostsSnapshotDto): GroupBoardDocument {
        val merged = mergePosts(posts, snapshot.posts, snapshot.full)
        val marked = applyPersonalMarks(
            posts = merged,
            readIds = snapshot.readIds.orEmpty().toSet(),
            hiddenIds = snapshot.hiddenIds?.toSet(),
            pendingReads = pendingReads.toSet(),
        )
        return copy(posts = marked, cursor = snapshot.cursor, cursorGroupId = snapshot.groupId)
    }

    fun markRead(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        scope.launch(io) {
            val owner = currentOwner() ?: return@launch
            var changed = false
            edit(owner) { document ->
                val wanted = ids.toSet()
                val posts = document.posts.map { post ->
                    if (post.id in wanted && post.isRead != true) {
                        changed = true
                        post.copy(isRead = true)
                    } else {
                        post
                    }
                }
                if (!changed) document else document.copy(posts = posts, pendingReads = (document.pendingReads + wanted).distinct())
            }
            if (changed) flushReads()
        }
    }

    private suspend fun flushReads() {
        mutex.withLock {
            if (readJob?.isActive == true) return
            readJob = scope.launch(io) { drainReads() }
        }
    }

    private suspend fun drainReads() {
        while (true) {
            val owner = currentOwner() ?: return
            val ids = mutex.withLock { read(owner)?.pendingReads.orEmpty() }
            if (ids.isEmpty()) return
            try {
                ids.chunked(MAX_READ_BATCH).forEach { remote.markRead(it) }
                readAttempt = 0
                edit(owner) { it.copy(pendingReads = it.pendingReads - ids.toSet()) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                val failure = groupBoardFailure(error)
                if ((failure as? GroupBoardException)?.isPermanent == true) {
                    edit(owner) { it.copy(pendingReads = it.pendingReads - ids.toSet()) }
                    continue
                }
                val delaySeconds = RetryDelaysSeconds[minOf(readAttempt, RetryDelaysSeconds.lastIndex)]
                readAttempt++
                delay(delaySeconds * MILLIS_PER_SECOND)
            }
        }
    }

    suspend fun create(draft: GroupPostDraft, clientId: String, sourceTaskId: Long? = null): GroupPost {
        val answer = remote.create(groupPostBody(draft, clientId = clientId, sourceTaskId = sourceTaskId))
        val post = adopt(answer) ?: throw GroupBoardException.Unavailable()
        afterHomeworkChange(post, sourceTaskId != null)
        return post
    }

    suspend fun update(postId: Long, draft: GroupPostDraft): GroupPost {
        val post = adopt(remote.update(postId, groupPostBody(draft))) ?: throw GroupBoardException.NotFound()
        afterHomeworkChange(post, sourceChanged = false)
        return post
    }

    suspend fun delete(postId: Long) {
        val owner = currentOwner() ?: throw GroupBoardException.SignInRequired()
        val wasHomework = read(owner)?.posts?.firstOrNull { it.id == postId }?.kind != "announcement"
        remote.delete(postId)
        edit(owner) { document -> document.copy(posts = document.posts.filterNot { it.id == postId }) }
        if (wasHomework) tasks.get().sync()
    }

    suspend fun resolve(postId: Long, approve: Boolean, draft: GroupPostDraft? = null): GroupPost? {
        val body = if (draft == null) resolveOnlyBody(approve) else groupPostBody(draft, approve = approve)
        val post = adopt(remote.resolve(postId, body))
        if (post != null) afterHomeworkChange(post, sourceChanged = true)
        return post
    }

    suspend fun restore(postId: Long) {
        adopt(remote.restore(postId), forceHidden = false)
        tasks.get().sync()
    }

    fun noteHidden(postId: Long) {
        scope.launch(io) {
            val owner = currentOwner() ?: return@launch
            edit(owner) { document ->
                document.copy(posts = document.posts.map { if (it.id == postId) it.copy(isHidden = true) else it })
            }
        }
    }

    suspend fun lessonHomework(lesson: TaskLessonLink): List<GroupPost> {
        val local = observe().first().posts.values.filter { it.isHomework && it.isPublished && it.lesson?.key == lesson.key }
        if (!remote.isLive) return local
        return try {
            remote.lessonHomework(lesson.day.toString(), lesson.pairNumber).mapNotNull { it.toDomain() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            local
        }
    }

    suspend fun setSubgroup(subgroup: Int?) {
        val owner = currentOwner() ?: throw GroupBoardException.SignInRequired()
        val overview = remote.setSubgroup(subgroup)
        edit(owner) { it.copy(overview = overview, cursor = null) }
        sync()
        tasks.get().sync()
    }

    suspend fun members(): List<GroupMember> = remote.members().map(GroupMemberDto::toDomain)

    suspend fun setAssistant(userId: String, isAssistant: Boolean) {
        val owner = currentOwner() ?: throw GroupBoardException.SignInRequired()
        val overview = remote.setAssistant(userId, isAssistant)
        edit(owner) { it.copy(overview = overview) }
    }

    suspend fun upload(bytes: ByteArray, fileName: String, mimeType: String): GroupAttachment =
        remote.upload(bytes, fileName, mimeType).toDomain()

    private suspend fun adopt(answer: GroupPostDto, forceHidden: Boolean? = null): GroupPost? {
        val owner = currentOwner() ?: return answer.toDomain()
        edit(owner) { document ->
            if (answer.deleted) return@edit document.copy(posts = document.posts.filterNot { it.id == answer.id })
            val pending = answer.id in document.pendingReads
            var dto = if (pending) answer.copy(isRead = true) else answer
            if (forceHidden != null) dto = dto.copy(isHidden = forceHidden)
            document.copy(posts = mergePosts(document.posts, listOf(dto), full = false))
        }
        return answer.toDomain()
    }

    private fun afterHomeworkChange(post: GroupPost, sourceChanged: Boolean) {
        if ((post.isHomework && post.isPublished) || sourceChanged) tasks.get().sync()
    }

    private suspend fun read(owner: String): GroupBoardDocument? =
        cache.read(key(owner), GroupBoardDocument.serializer()) { it }

    private suspend fun edit(owner: String, change: (GroupBoardDocument) -> GroupBoardDocument) {
        mutex.withLock {
            val current = read(owner) ?: GroupBoardDocument()
            cache.write(key(owner), GroupBoardDocument.serializer(), change(current))
        }
    }

    private suspend fun currentOwner(): String? = accounts.account.first()?.userId

    fun reset() {
        syncJob?.cancel()
        readJob?.cancel()
        readAttempt = 0
        _problem.value = null
    }

    private fun key(owner: String) = "$KEY_PREFIX:$owner"

    private companion object {
        const val SHARE_STOP_MILLIS = 5_000L
        const val KEY_PREFIX = "group_board"
        const val MAX_READ_BATCH = 200
        const val MILLIS_PER_SECOND = 1_000L
        val RetryDelaysSeconds = longArrayOf(2, 5, 15, 30, 60)
    }
}
