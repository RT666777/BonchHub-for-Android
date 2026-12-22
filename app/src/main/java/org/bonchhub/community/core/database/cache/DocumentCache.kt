package org.bonchhub.community.core.database.cache

import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.time.AppClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

@Singleton
class DocumentCache @Inject constructor(
    private val dao: CachedDocumentDao,
    private val clock: AppClock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun <T, R> observe(
        key: String,
        serializer: KSerializer<T>,
        transform: (T) -> R,
    ): Flow<R?> =
        dao.observe(key)
            .distinctUntilChanged()
            .map { document -> document?.let { decode(it.payload, serializer) }?.let(transform) }
            .flowOn(ioDispatcher)

    fun <T> observe(key: String, serializer: KSerializer<T>): Flow<T?> =
        observe(key, serializer) { it }

    suspend fun <T, R> read(
        key: String,
        serializer: KSerializer<T>,
        transform: (T) -> R,
    ): R? = withContext(ioDispatcher) {
        dao.get(key)?.let { decode(it.payload, serializer) }?.let(transform)
    }

    suspend fun <T> write(key: String, serializer: KSerializer<T>, value: T) {
        withContext(ioDispatcher) {
            dao.upsert(
                CachedDocumentEntity(
                    key = key,
                    payload = json.encodeToString(serializer, value),
                    fetchedAt = clock.instant(),
                ),
            )
        }
    }

    suspend fun isFresh(key: String, freshness: Duration): Boolean = withContext(ioDispatcher) {
        val fetchedAt = dao.fetchedAt(key) ?: return@withContext false
        fetchedAt.isAfter(clock.instant().minusSeconds(freshness.inWholeSeconds))
    }

    suspend fun fetchedAt(key: String): Instant? = withContext(ioDispatcher) { dao.fetchedAt(key) }

    suspend fun evictSection(prefix: String) {
        withContext(ioDispatcher) { dao.deleteByPrefix(prefix) }
    }

    private fun <T> decode(payload: String, serializer: KSerializer<T>): T? = try {
        json.decodeFromString(serializer, payload)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
