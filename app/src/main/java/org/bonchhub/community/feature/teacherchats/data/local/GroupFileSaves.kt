package org.bonchhub.community.feature.teacherchats.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Entity(tableName = "group_file_saves")
data class GroupFileSaveEntity(
    @PrimaryKey val url: String,
    val documentUri: String,
    val fileName: String,
    val savedAt: Instant,
)

@Dao
interface GroupFileSaveDao {
    @Query("SELECT * FROM group_file_saves")
    fun observeAll(): Flow<List<GroupFileSaveEntity>>

    @Query("SELECT * FROM group_file_saves")
    suspend fun all(): List<GroupFileSaveEntity>

    @Query("SELECT * FROM group_file_saves WHERE url = :url")
    suspend fun find(url: String): GroupFileSaveEntity?

    @Upsert
    suspend fun upsert(save: GroupFileSaveEntity)

    @Query("DELETE FROM group_file_saves WHERE url IN (:urls)")
    suspend fun delete(urls: List<String>)
}
