package org.bonchhub.community.feature.tasks.data

import androidx.room.withTransaction
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.database.BonchHubDatabase
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.groupboard.data.GroupBoardRepository
import org.bonchhub.community.feature.tasks.data.local.TaskEntity
import org.bonchhub.community.feature.tasks.data.local.TaskSyncCodec
import org.bonchhub.community.feature.tasks.data.local.TaskSyncEntity
import org.bonchhub.community.feature.tasks.data.local.TasksDao
import org.bonchhub.community.feature.tasks.data.local.toDomain
import org.bonchhub.community.feature.tasks.data.local.toEntity
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskField
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskOutboxOperation
import org.bonchhub.community.feature.tasks.domain.TaskReminder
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TasksRepository @Inject constructor(
    private val database: BonchHubDatabase,
    private val dao: TasksDao,
    private val remote: TasksRemoteDataSource,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    private val json: Json,
    private val groupBoard: dagger.Lazy<GroupBoardRepository>,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    private val codec = TaskSyncCodec(json)
    private val mutex = Mutex()

    private var syncJob: Job? = null
    private var syncWaiters = mutableListOf<CompletableDeferred<Throwable?>>()
    private var flushJob: Job? = null
    private var retryJob: Job? = null
    private var retryAttempt = 0

    private val _problem = MutableStateFlow<TasksException?>(null)

    val problem: StateFlow<TasksException?> = _problem.asStateFlow()

    val owner: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    val isLive: Boolean get() = remote.isLive

    @OptIn(ExperimentalCoroutinesApi::class)
    private val snapshots: SharedFlow<TasksSnapshot?> = owner.flatMapLatest { owner ->
        if (owner == null) {
            flowOf(null)
        } else {
            combine(dao.observeTasks(owner), dao.observeSync(owner)) { rows, sync ->
                TasksSnapshot(
                    owner = owner,
                    tasks = rows.mapNotNull { it.toDomain(json) },
                    isLoaded = sync?.cursor != null || rows.isNotEmpty(),
                )
            }.flowOn(io)
        }
    }.shareIn(scope, SharingStarted.WhileSubscribed(SHARE_STOP_MILLIS, replayExpirationMillis = 0), replay = 1)

    fun observe(): Flow<TasksSnapshot?> = snapshots

    fun peek(): TasksSnapshot? = snapshots.replayCache.firstOrNull()

    suspend fun find(reference: String): TaskItem? = withContext(io) {
        val owner = currentOwner() ?: return@withContext null
        dao.task(owner, reference)?.toDomain(json)
            ?: reference.toLongOrNull()?.let { number ->
                dao.tasks(owner).firstOrNull { it.serverId == number }?.toDomain(json)
            }
    }

    suspend fun findByPost(postId: Long): TaskItem? = withContext(io) {
        val owner = currentOwner() ?: return@withContext null
        dao.tasks(owner).asSequence().mapNotNull { it.toDomain(json) }.firstOrNull { it.shared?.postId == postId }
    }

    suspend fun current(): Pair<List<TaskItem>, Map<String, Instant>> = withContext(io) {
        val owner = currentOwner() ?: return@withContext emptyList<TaskItem>() to emptyMap()
        val rows = dao.tasks(owner)
        rows.mapNotNull { it.toDomain(json) } to rows.mapNotNull { row -> row.snoozedUntil?.let { row.clientId to it } }.toMap()
    }

    suspend fun create(
        title: String,
        notes: String? = null,
        due: TaskDue = TaskDue.None,
        reminder: TaskReminder = TaskReminder.None,
        carryOver: Boolean = false,
    ): TaskItem? {
        val task = TaskItem(
            clientId = UUID.randomUUID().toString(),
            serverId = null,
            title = title.trim(),
            notes = notes?.trim()?.ifEmpty { null },
            due = due,
            reminder = reminder,
            completedAt = null,
            createdAt = clock.instant(),
            version = 0,
            carryOver = carryOver,
        ).withCarryRule()
        edit { owner, state ->
            dao.upsert(task.toEntity(owner, json))
            state.enqueue(TaskOutboxOperation.Create(task.clientId))
        } ?: return null
        flush()
        return task
    }

    suspend fun update(clientId: String, change: (TaskItem) -> TaskItem) {
        val changed = edit { owner, state ->
            val row = dao.task(owner, clientId) ?: return@edit false
            val before = row.toDomain(json) ?: return@edit false
            val after = before.personalEditOf(change(before)).withCarryRule()
            val fields = TaskField.changed(before, after)
            if (fields.isEmpty()) return@edit false
            dao.upsert(after.toEntity(owner, json, snoozedUntil = row.snoozedUntil.takeUnless { after.isCompleted }))
            state.enqueue(TaskOutboxOperation.Patch(clientId, fields))
            true
        }
        if (changed == true) flush()
    }

    suspend fun setCompleted(clientId: String, completed: Boolean) = update(clientId) { task ->
        if (task.isCompleted == completed) task else task.copy(completedAt = if (completed) clock.instant() else null)
    }

    suspend fun delete(clientId: String): TaskItem? = deleteAll(listOf(clientId)).firstOrNull()

    suspend fun deleteCompleted(): List<TaskItem> {
        val owner = currentOwner() ?: return emptyList()
        val ids = withContext(io) { dao.tasks(owner).filter { it.completedAt != null }.map(TaskEntity::clientId) }
        return deleteAll(ids)
    }

    private suspend fun deleteAll(clientIds: List<String>): List<TaskItem> {
        if (clientIds.isEmpty()) return emptyList()
        val removed = edit { owner, state ->
            val rows = clientIds.mapNotNull { dao.task(owner, it) }
            dao.deleteAll(owner, rows.map(TaskEntity::clientId))
            rows.forEach { state.enqueue(TaskOutboxOperation.Delete(it.clientId)) }
            rows.mapNotNull { it.toDomain(json) }
        }.orEmpty()
        if (removed.isNotEmpty()) flush()
        removed.mapNotNull { it.shared?.postId }.forEach { groupBoard.get().noteHidden(it) }
        return removed
    }

    suspend fun restore(tasks: List<TaskItem>) {
        if (tasks.isEmpty()) return
        val (shared, own) = tasks.partition(TaskItem::isShared)
        shared.mapNotNull { it.shared?.postId }.forEach { postId ->
            scope.launch { runCatching { groupBoard.get().restore(postId) } }
        }
        if (own.isEmpty()) return
        edit { owner, state ->
            own.forEach { task ->
                val revived = task.copy(clientId = UUID.randomUUID().toString(), serverId = null, version = 0)
                dao.upsert(revived.toEntity(owner, json))
                state.enqueue(TaskOutboxOperation.Create(revived.clientId))
            }
        }
        flush()
    }

    suspend fun snooze(clientId: String, until: Instant) = withContext(io) {
        val owner = currentOwner() ?: return@withContext
        mutex.withLock { dao.setSnooze(owner, clientId, until) }
    }

    fun flush() {
        scope.launch(io) { startFlush() }
    }

    suspend fun flushAndWait() {
        startFlush()?.join()
    }

    private suspend fun startFlush(): Job? = mutex.withLock {
        flushJob?.takeIf { it.isActive }?.let { return@withLock it }
        retryJob?.cancel()
        retryJob = null
        scope.launch(io) { drain() }.also { flushJob = it }
    }

    private suspend fun drain() {
        while (true) {
            val owner = currentOwner() ?: return
            val head = mutex.withLock { readState(owner).outbox.firstOrNull() } ?: return
            try {
                send(owner, head)
                retryAttempt = 0
                _problem.value = null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                val failure = error as? TasksException ?: tasksFailure(error)
                if ((failure as? TasksException)?.isPermanent == true) {
                    edit { _, state -> state.outbox = state.outbox.filterNot { it == head } }
                    sync()
                    continue
                }
                if (failure is TasksException.SignInRequired) _problem.value = failure
                scheduleRetry()
                return
            }
        }
    }

    private fun scheduleRetry() {
        val delaySeconds = RetryDelaysSeconds[minOf(retryAttempt, RetryDelaysSeconds.lastIndex)]
        retryAttempt++
        retryJob?.cancel()
        retryJob = scope.launch(io) {
            delay(delaySeconds * MILLIS_PER_SECOND)
            flush()
        }
    }

    private suspend fun send(owner: String, operation: TaskOutboxOperation) {
        when (operation) {
            is TaskOutboxOperation.Create -> {
                val task = mutex.withLock { dao.task(owner, operation.clientId)?.toDomain(json) }
                if (task == null) {
                    settle(owner, operation)
                    return
                }
                val answer = remote.create(taskBody(task, TaskField.entries.toSet(), creating = true))
                adopt(owner, answer, operation)
            }

            is TaskOutboxOperation.Patch -> {
                val (task, serverId) = mutex.withLock {
                    val task = dao.task(owner, operation.clientId)?.toDomain(json)
                    task to (task?.serverId ?: readState(owner).serverIds[operation.clientId])
                }
                if (task == null || serverId == null) {
                    settle(owner, operation)
                    return
                }
                val answer = remote.update(serverId, taskBody(task, operation.fields, creating = false))
                adopt(owner, answer, operation)
            }

            is TaskOutboxOperation.Delete -> {
                val serverId = mutex.withLock { readState(owner).serverIds[operation.clientId] }
                if (serverId != null) {
                    val tombstones = remote.delete(serverId)
                    edit(owner) { state ->
                        tombstones.forEach { applyLocked(owner, state, it) }
                        state.serverIds.remove(operation.clientId)
                        state.removeHead(operation)
                    }
                } else {
                    settle(owner, operation)
                }
            }
        }
    }

    private suspend fun settle(owner: String, operation: TaskOutboxOperation) {
        edit(owner) { state -> state.removeHead(operation) }
    }

    private suspend fun adopt(owner: String, answer: TaskDto, operation: TaskOutboxOperation) {
        edit(owner) { state ->
            state.serverIds[answer.clientId] = answer.id
            val server = answer.toDomain()
            val row = dao.task(owner, operation.clientId)
            val local = row?.toDomain(json)
            if (server != null && local != null) {
                val pending = TaskOutboxOperation.pendingFields(state.outbox, operation.clientId, excludingHead = true)
                val merged = TaskField.merge(server, local, pending)
                if (merged != local) dao.upsert(merged.toEntity(owner, json, row.snoozedUntil))
            }
            state.removeHead(operation)
        }
    }

    fun sync() {
        scope.launch(io) { requestSync() }
    }

    suspend fun refresh(): Throwable? {
        val result = requestSync().await()
        flush()
        return result
    }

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
        val cursor = mutex.withLock { readState(owner).cursor }
        val snapshot = try {
            remote.snapshot(cursor)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            val failure = tasksFailure(error)
            if (failure is TasksException.SignInRequired) _problem.value = failure
            throw failure
        }
        if (currentOwner() != owner) return
        edit(owner) { state -> applySnapshot(owner, state, snapshot) }
        _problem.value = null
    }

    private suspend fun applySnapshot(owner: String, state: SyncState, snapshot: TaskSnapshotDto) {
        if (snapshot.full) {
            val rows = dao.tasks(owner).associateBy(TaskEntity::clientId)
            val keep = HashMap<String, TaskEntity>()
            val ids = HashMap<String, Long>()
            for (dto in snapshot.tasks) {
                ids[dto.clientId] = dto.id
                val server = dto.toDomain() ?: continue
                val pending = TaskOutboxOperation.pendingFields(state.outbox, dto.clientId)
                val row = rows[dto.clientId]
                val local = row?.toDomain(json)
                when {
                    local != null && pending.isNotEmpty() ->
                        keep[dto.clientId] = TaskField.merge(server, local, pending).toEntity(owner, json, row.snoozedUntil)
                    TaskOutboxOperation.Delete(dto.clientId) !in state.outbox ->
                        keep[dto.clientId] = server.toEntity(owner, json, row?.snoozedUntil)
                }
            }
            rows.values
                .filter { it.clientId !in keep && TaskOutboxOperation.Create(it.clientId) in state.outbox }
                .forEach { keep[it.clientId] = it }
            state.serverIds.entries
                .filter { it.key !in ids && TaskOutboxOperation.Delete(it.key) in state.outbox }
                .forEach { ids[it.key] = it.value }
            state.serverIds = ids
            dao.deleteAll(owner, rows.keys.filter { it !in keep })
            dao.upsertAll(keep.values.filter { it != rows[it.clientId] })
        } else {
            snapshot.tasks.forEach { applyLocked(owner, state, it) }
        }
        state.cursor = snapshot.cursor
    }

    suspend fun applyFrame(frame: TaskFrameDto) {
        if (frame.type != FRAME_UPSERTED) return
        val dto = frame.task ?: return
        val owner = currentOwner() ?: return
        edit(owner) { state -> applyLocked(owner, state, dto) }
    }

    private suspend fun applyLocked(owner: String, state: SyncState, dto: TaskDto) {
        if (dto.deleted) {
            state.serverIds.remove(dto.clientId)
            state.outbox = state.outbox.filterIndexed { index, item ->
                index == 0 || item.clientId != dto.clientId || item is TaskOutboxOperation.Delete
            }
            dao.delete(owner, dto.clientId)
            return
        }
        state.serverIds[dto.clientId] = dto.id
        val server = dto.toDomain() ?: return
        if (TaskOutboxOperation.Delete(dto.clientId) in state.outbox) return
        val row = dao.task(owner, dto.clientId)
        val local = row?.toDomain(json)
        if (local == null) {
            dao.upsert(server.toEntity(owner, json))
            return
        }
        if (server.version <= local.version) return
        val merged = TaskField.merge(server, local, TaskOutboxOperation.pendingFields(state.outbox, dto.clientId))
        if (merged != local) dao.upsert(merged.toEntity(owner, json, row.snoozedUntil.takeUnless { merged.isCompleted }))
    }

    private class SyncState(
        var cursor: Long?,
        var outbox: List<TaskOutboxOperation>,
        var serverIds: MutableMap<String, Long>,
    ) {
        fun enqueue(operation: TaskOutboxOperation) {
            outbox = TaskOutboxOperation.coalesced(outbox, operation)
        }

        fun removeHead(operation: TaskOutboxOperation) {
            val index = outbox.indexOf(operation)
            if (index >= 0) outbox = outbox.toMutableList().also { it.removeAt(index) }
        }
    }

    private suspend fun readState(owner: String): SyncState {
        val row = dao.sync(owner)
        return SyncState(
            cursor = row?.cursor,
            outbox = codec.outbox(row?.outbox),
            serverIds = codec.serverIds(row?.serverIds).toMutableMap(),
        )
    }

    private suspend fun <T> edit(block: suspend (owner: String, state: SyncState) -> T): T? {
        val owner = currentOwner() ?: return null
        return edit(owner) { state -> block(owner, state) }
    }

    private suspend fun <T> edit(owner: String, block: suspend (SyncState) -> T): T = withContext(io) {
        mutex.withLock {
            database.withTransaction {
                val state = readState(owner)
                val result = block(state)
                dao.upsertSync(
                    TaskSyncEntity(
                        ownerUserId = owner,
                        cursor = state.cursor,
                        outbox = codec.outbox(state.outbox),
                        serverIds = codec.serverIds(state.serverIds),
                    ),
                )
                result
            }
        }
    }

    private suspend fun currentOwner(): String? = accounts.account.first()?.userId

    fun reset() {
        syncJob?.cancel()
        flushJob?.cancel()
        retryJob?.cancel()
        retryAttempt = 0
        _problem.value = null
    }

    private companion object {
        const val FRAME_UPSERTED = "task_upserted"
        const val MILLIS_PER_SECOND = 1_000L

        val RetryDelaysSeconds = longArrayOf(2, 5, 15, 30, 60)
    }
}

private const val SHARE_STOP_MILLIS = 5_000L

data class TasksSnapshot(val owner: String, val tasks: List<TaskItem>, val isLoaded: Boolean)
