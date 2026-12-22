package org.bonchhub.community.feature.tasks.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "tasks", primaryKeys = ["ownerUserId", "clientId"])
data class TaskEntity(
    val ownerUserId: String,
    val clientId: String,
    val serverId: Long?,
    val title: String,
    val notes: String?,
    val dueKind: String,
    val dueDate: LocalDate?,
    val dueAt: Instant?,
    val lesson: String?,
    val reminder: String,
    val reminderAt: Instant?,
    val completedAt: Instant?,
    val createdAt: Instant,
    val version: Int,
    @ColumnInfo(defaultValue = "0")
    val carryOver: Boolean = false,
    val snoozedUntil: Instant? = null,
    @ColumnInfo(defaultValue = "NULL")
    val shared: String? = null,
)

@Entity(tableName = "task_sync", primaryKeys = ["ownerUserId"])
data class TaskSyncEntity(
    val ownerUserId: String,
    val cursor: Long?,
    val outbox: String,
    val serverIds: String,
)

@Dao
interface TasksDao {
    @Query("SELECT * FROM tasks WHERE ownerUserId = :owner")
    fun observeTasks(owner: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE ownerUserId = :owner")
    suspend fun tasks(owner: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE ownerUserId = :owner AND clientId = :clientId")
    suspend fun task(owner: String, clientId: String): TaskEntity?

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE ownerUserId = :owner AND clientId = :clientId")
    suspend fun delete(owner: String, clientId: String)

    @Query("DELETE FROM tasks WHERE ownerUserId = :owner AND clientId IN (:clientIds)")
    suspend fun deleteAll(owner: String, clientIds: List<String>)

    @Query("UPDATE tasks SET snoozedUntil = :until WHERE ownerUserId = :owner AND clientId = :clientId")
    suspend fun setSnooze(owner: String, clientId: String, until: Instant?)

    @Query("SELECT * FROM task_sync WHERE ownerUserId = :owner")
    suspend fun sync(owner: String): TaskSyncEntity?

    @Query("SELECT * FROM task_sync WHERE ownerUserId = :owner")
    fun observeSync(owner: String): Flow<TaskSyncEntity?>

    @Upsert
    suspend fun upsertSync(sync: TaskSyncEntity)
}
