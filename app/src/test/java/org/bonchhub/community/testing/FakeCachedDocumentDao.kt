package org.bonchhub.community.testing

import org.bonchhub.community.core.database.cache.CachedDocumentDao
import org.bonchhub.community.core.database.cache.CachedDocumentEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeCachedDocumentDao : CachedDocumentDao {
    private val rows = MutableStateFlow<Map<String, CachedDocumentEntity>>(emptyMap())

    override fun observe(key: String): Flow<CachedDocumentEntity?> = rows.map { it[key] }

    override suspend fun get(key: String) = rows.value[key]

    override suspend fun fetchedAt(key: String) = rows.value[key]?.fetchedAt

    override suspend fun upsert(document: CachedDocumentEntity) {
        rows.value = rows.value + (document.key to document)
    }

    override suspend fun delete(key: String) {
        rows.value = rows.value - key
    }

    override suspend fun deleteByPrefix(prefix: String) {
        rows.value = rows.value.filterKeys { !it.startsWith(prefix) }
    }
}
