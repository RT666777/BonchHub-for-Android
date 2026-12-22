package org.bonchhub.community.feature.username.domain

import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.username.data.UsernameRepository
import org.bonchhub.community.feature.users.data.PublicProfileMemory
import org.bonchhub.community.feature.users.domain.PublicUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UsernameDirectory @Inject constructor(
    private val repository: UsernameRepository,
    private val memory: PublicProfileMemory,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val unknown = mutableMapOf<String, Long>()
    private val inFlight = mutableMapOf<String, Deferred<PublicUser?>>()

    fun peek(username: String): PublicUser? =
        keyOf(username)?.let { memory.byUsername(it) }

    suspend fun profile(username: String): PublicUser? {
        val key = keyOf(username) ?: return null
        memory.byUsername(key)?.let { return it }

        val pending = mutex.withLock {
            val refusedAt = unknown[key]
            if (refusedAt != null) {
                if (System.currentTimeMillis() - refusedAt < UNKNOWN_TTL_MILLIS) return null
                unknown.remove(key)
            }
            inFlight.getOrPut(key) { scope.async { repository.resolve(key) } }
        }

        val profile = try {
            pending.await()
        } finally {
            mutex.withLock { if (inFlight[key] === pending) inFlight.remove(key) }
        }

        mutex.withLock {
            if (profile == null) unknown[key] = System.currentTimeMillis() else unknown.remove(key)
        }
        profile?.let { memory.remember(listOf(it)) }
        return profile
    }

    suspend fun forgetRefusal(username: String) {
        val key = keyOf(username) ?: return
        mutex.withLock { unknown.remove(key) }
    }

    private fun keyOf(username: String): String? =
        Username.normalize(username).lowercase().takeIf { it.isNotEmpty() }

    private companion object {
        const val UNKNOWN_TTL_MILLIS = 5L * 60 * 1000
    }
}
