package org.bonchhub.community.core.database.cache

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Entity(tableName = "cached_documents")
data class CachedDocumentEntity(
    @PrimaryKey val key: String,
    val payload: String,
    val fetchedAt: Instant,
)

@Dao
interface CachedDocumentDao {
    @Query("SELECT * FROM cached_documents WHERE `key` = :key")
    fun observe(key: String): Flow<CachedDocumentEntity?>

    @Query("SELECT * FROM cached_documents WHERE `key` = :key")
    suspend fun get(key: String): CachedDocumentEntity?

    @Query("SELECT fetchedAt FROM cached_documents WHERE `key` = :key")
    suspend fun fetchedAt(key: String): Instant?

    @Upsert
    suspend fun upsert(document: CachedDocumentEntity)

    @Query("DELETE FROM cached_documents WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM cached_documents WHERE `key` LIKE :prefix || '%'")
    suspend fun deleteByPrefix(prefix: String)
}
