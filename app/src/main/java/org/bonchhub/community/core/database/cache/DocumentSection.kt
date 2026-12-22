package org.bonchhub.community.core.database.cache

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlin.time.Duration

class DocumentSection<Dto : Any, Domain : Any>(
    private val cache: DocumentCache,
    private val serializer: KSerializer<Dto>,
    private val keyPrefix: String,
    private val freshness: Duration,
    private val fetch: suspend (userId: String) -> Dto,
    private val toDomain: (Dto) -> Domain,
) {
    fun observe(userId: String): Flow<Domain?> =
        cache.observe(key(userId), serializer, toDomain)

    suspend fun peek(userId: String): Domain? = cache.read(key(userId), serializer, toDomain)

    suspend fun isFresh(userId: String): Boolean = cache.isFresh(key(userId), freshness)

    suspend fun refresh(userId: String) {
        val seen = writes.withLock { edits }
        val document = fetch(userId)
        writes.withLock {
            if (edits == seen) cache.write(key(userId), serializer, document)
        }
    }

    suspend fun edit(
        userId: String,
        empty: Dto,
        change: (Dto) -> Dto,
        push: suspend (Dto) -> Unit,
    ): Unit = editConfirmed(userId, empty, change) { next ->
        push(next)
        next
    }

    suspend fun editConfirmed(
        userId: String,
        empty: Dto,
        change: (Dto) -> Dto,
        confirm: suspend (Dto) -> Dto,
    ): Unit = editLock.withLock {
        val previous = peekDocument(userId) ?: empty
        val next = change(previous)
        store(userId, next)
        try {
            val confirmed = confirm(next)
            if (confirmed != next) store(userId, confirmed)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            store(userId, previous)
            throw error
        }
    }

    suspend fun replace(userId: String, document: Dto): Unit = editLock.withLock {
        store(userId, document)
    }

    suspend fun replaceWith(userId: String, empty: Dto, write: suspend (Dto) -> Dto): Unit = editLock.withLock {
        store(userId, write(peekDocument(userId) ?: empty))
    }

    private suspend fun peekDocument(userId: String): Dto? = cache.read(key(userId), serializer) { it }

    private suspend fun store(userId: String, value: Dto) = writes.withLock {
        edits++
        cache.write(key(userId), serializer, value)
    }

    suspend fun fetchedAt(userId: String) = cache.fetchedAt(key(userId))

    private fun key(userId: String) = "$keyPrefix:$userId"

    private val writes = Mutex()
    private var edits = 0L

    private val editLock = Mutex()
}
