package org.bonchhub.community.testing

import org.bonchhub.community.core.account.TokenStore
import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkCredentialStore
import org.bonchhub.community.core.lkdirect.LkCredentials
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkDirectHttp
import org.bonchhub.community.core.lkdirect.LkStoredCredentials
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.data.FakeTokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import java.time.Instant

class InMemoryLkCredentialStore(initial: LkCredentials? = null) : LkCredentialStore {
    val credentials = MutableStateFlow(initial)
    val rejectedFingerprint = MutableStateFlow<String?>(null)
    val prefers = MutableStateFlow(false)
    private val sessions = HashMap<String, String>()

    override val stored: Flow<LkStoredCredentials?> = combine(credentials, rejectedFingerprint) { stored, rejected ->
        stored?.let { LkStoredCredentials(it.userId, it.login, rejected == it.fingerprint) }
    }

    override val prefersPhone: Flow<Boolean> = prefers.map { it }

    override suspend fun setPrefersPhone(enabled: Boolean) {
        prefers.value = enabled
    }

    override suspend fun load(userId: String): LkCredentials? {
        val stored = credentials.value ?: return null
        if (stored.userId == userId) return stored
        clear()
        return null
    }

    override suspend fun save(credentials: LkCredentials) {
        this.credentials.value = credentials
        if (rejectedFingerprint.value != credentials.fingerprint) rejectedFingerprint.value = null
        sessions.clear()
    }

    override suspend fun clear() {
        credentials.value = null
        rejectedFingerprint.value = null
        sessions.clear()
    }

    override suspend fun isRejected(credentials: LkCredentials): Boolean = rejectedFingerprint.value == credentials.fingerprint

    override suspend fun markRejected(credentials: LkCredentials) {
        rejectedFingerprint.value = credentials.fingerprint
    }

    override suspend fun session(userId: String): String? = sessions[userId]

    override suspend fun saveSession(userId: String, miden: String) {
        sessions[userId] = miden
    }

    override suspend fun clearSession(userId: String) {
        sessions.remove(userId)
    }
}

class SteppingClock(var now: Instant = Instant.parse("2026-11-20T12:00:00Z")) : AppClock {
    override fun instant(): Instant = now
}

fun unusedLkCabinet(clock: AppClock = SteppingClock()): LkDirectCabinet = LkDirectCabinet(
    http = LkDirectHttp(OkHttpClient(), Dispatchers.Unconfined),
    store = InMemoryLkCredentialStore(),
    clock = clock,
    parsing = Dispatchers.Unconfined,
    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
)

fun serverOnlyLkAccess(tokens: TokenStore = FakeTokenStore("student")): LkAccess = LkAccess(
    store = InMemoryLkCredentialStore(),
    tokenStore = tokens,
    cabinet = { unusedLkCabinet() },
    clock = SteppingClock(),
    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    available = true,
)
