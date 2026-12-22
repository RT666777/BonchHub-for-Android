package org.bonchhub.community.core.lkdirect

import android.util.Log
import androidx.compose.runtime.Immutable
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.TokenStore
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

enum class LkRequestKind {
    READ,

    IDEMPOTENT_ACTION,

    ACTION,
}

@Immutable
data class LkAccessState(
    val prefersPhone: Boolean = false,
    val hasCredentials: Boolean = false,
    val credentialsRejected: Boolean = false,
    val storedLogin: String? = null,
    val lastPhoneSuccess: Instant? = null,
    val lastPhoneFailure: Throwable? = null,
    val isServerDegraded: Boolean = false,
) {
    val switchOn: Boolean get() = prefersPhone && hasCredentials && !credentialsRejected
}

@Singleton
class LkAccess internal constructor(
    private val store: LkCredentialStore,
    private val tokenStore: TokenStore,
    private val cabinet: dagger.Lazy<LkDirectCabinet>,
    private val clock: AppClock,
    private val scope: CoroutineScope,
    private val available: Boolean,
) {
    @Inject
    constructor(
        store: LkCredentialStore,
        tokenStore: TokenStore,
        cabinet: dagger.Lazy<LkDirectCabinet>,
        clock: AppClock,
        @ApplicationScope scope: CoroutineScope,
    ) : this(store, tokenStore, cabinet, clock, scope, available = !BuildConfig.USE_MOCK_DATA)

    private class Runtime(
        val lastPhoneSuccess: Instant? = null,
        val lastPhoneFailure: Throwable? = null,
        val degradedUntil: Instant? = null,
    )

    private val runtime = MutableStateFlow(Runtime())
    private var degradedReset: Job? = null
    private val lastStaleAttempt = ConcurrentHashMap<String, Instant>()

    val state: Flow<LkAccessState> = combine(
        store.stored,
        store.prefersPhone,
        tokenStore.tokens.map { it?.userId }.distinctUntilChanged(),
        runtime,
    ) { stored, prefersPhone, userId, runtime ->
        val own = stored?.takeIf { available && it.userId == userId }
        LkAccessState(
            prefersPhone = prefersPhone,
            hasCredentials = own != null,
            credentialsRejected = own?.rejected == true,
            storedLogin = own?.login,
            lastPhoneSuccess = runtime.lastPhoneSuccess,
            lastPhoneFailure = runtime.lastPhoneFailure,
            isServerDegraded = runtime.degradedUntil?.isAfter(clock.instant()) == true,
        )
    }.distinctUntilChanged()

    suspend fun rememberSignIn(userId: String, login: String, password: String) {
        if (!available || userId.isBlank() || login.isBlank() || password.isEmpty()) return
        bestEffort { store.save(LkCredentials(userId.trim(), login.trim(), password)) }
        cabinet.get().forgetSession(userId.trim())
    }

    suspend fun verifyAndSave(login: String, password: String) {
        val userId = tokenStore.read()?.userId ?: throw LkDirectException.NoCredentials
        val candidate = LkCredentials(userId, login.trim(), password)
        unbroken { cabinet.get().verify(candidate) }
        store.save(candidate)
        runtime.update { Runtime(clock.instant(), null, it.degradedUntil) }
    }

    suspend fun forgetCredentials() {
        bestEffort { store.clear() }
        tokenStore.read()?.userId?.let { cabinet.get().forgetSession(it) }
        runtime.update { Runtime(degradedUntil = it.degradedUntil) }
    }

    private inline fun bestEffort(block: () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            log("credential store — $failure")
        }
    }

    suspend fun setPrefersPhone(enabled: Boolean) = store.setPrefersPhone(enabled)

    suspend fun <T> perform(
        resource: String,
        kind: LkRequestKind = LkRequestKind.READ,
        server: suspend () -> T,
        phone: suspend (LkCredentials) -> T,
        isStale: (T) -> Boolean = { false },
    ): T {
        val credentials = usableCredentials() ?: return server()
        val prefersPhone = store.prefersPhone.first()

        if (prefersPhone || serverIsDegraded()) {
            val phoneError = try {
                return viaPhone(resource, credentials, phone)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                failure
            }
            if (kind == LkRequestKind.ACTION && !LkRouting.phoneSurelyDidNotAct(phoneError)) throw phoneError
            try {
                return server()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (serverError: Exception) {
                throw if (prefersPhone) phoneError else serverError
            }
        }

        val value = try {
            server()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (serverError: Exception) {
            if (!LkRouting.serverCouldNotReachCabinet(serverError, kind)) throw serverError
            try {
                return viaPhone(resource, credentials, phone).also {
                    markServerDegraded()
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                throw serverError
            }
        }

        if (kind == LkRequestKind.READ && isStale(value) && shouldRefreshStale(resource)) {
            lastStaleAttempt[resource] = clock.instant()
            try {
                return viaPhone(resource, credentials, phone)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
            }
        }
        return value
    }

    suspend fun <T> onPhone(userId: String, resource: String, phone: suspend (LkCredentials) -> T): T {
        if (!available || tokenStore.read()?.userId != userId) throw LkDirectException.NoCredentials
        val credentials = store.load(userId) ?: throw LkDirectException.NoCredentials
        if (store.isRejected(credentials)) throw LkDirectException.CredentialsRejected
        return viaPhone(resource, credentials, phone)
    }

    fun isStale(isCached: Boolean?, updatedAt: String?): Boolean =
        LkRouting.isStale(isCached, updatedAt, clock.instant())

    private suspend fun usableCredentials(): LkCredentials? {
        if (!available) return null
        val userId = tokenStore.read()?.userId ?: return null
        val credentials = store.load(userId) ?: return null
        return credentials.takeUnless { store.isRejected(it) }
    }

    private suspend fun <T> viaPhone(resource: String, credentials: LkCredentials, phone: suspend (LkCredentials) -> T): T {
        try {
            val value = unbroken { phone(credentials) }
            runtime.update { Runtime(clock.instant(), null, it.degradedUntil) }
            log("$resource — ok")
            return value
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            runtime.update { Runtime(it.lastPhoneSuccess, failure, it.degradedUntil) }
            log("$resource — $failure")
            throw failure
        }
    }

    private inline fun <T> unbroken(block: () -> T): T = try {
        block()
    } catch (broken: LinkageError) {
        throw IllegalStateException("the direct cabinet path is broken", broken)
    }

    private fun serverIsDegraded(): Boolean = runtime.value.degradedUntil?.isAfter(clock.instant()) == true

    private fun markServerDegraded() {
        runtime.update { Runtime(it.lastPhoneSuccess, it.lastPhoneFailure, clock.instant().plus(DEGRADED_WINDOW)) }
        degradedReset?.cancel()
        degradedReset = scope.launch {
            delay(DEGRADED_WINDOW.toMillis())
            runtime.update { Runtime(it.lastPhoneSuccess, it.lastPhoneFailure, it.degradedUntil) }
        }
    }

    private fun shouldRefreshStale(resource: String): Boolean {
        val last = lastStaleAttempt[resource] ?: return true
        return Duration.between(last, clock.instant()) >= STALE_RETRY_INTERVAL
    }

    private fun log(message: String) {
        if (BuildConfig.DEBUG) runCatching { Log.d(TAG, message) }
    }

    companion object {
        val DEGRADED_WINDOW: Duration = Duration.ofMinutes(5)

        val STALE_RETRY_INTERVAL: Duration = Duration.ofMinutes(3)

        private const val TAG = "LkDirect"
    }
}

internal object LkRouting {
    val STALE_AGE: Duration = Duration.ofMinutes(20)

    fun isStale(isCached: Boolean?, updatedAt: String?, now: Instant): Boolean {
        if (isCached != true) return false
        val updated = parseServerTimestamp(updatedAt) ?: return true
        return Duration.between(updated, now) > STALE_AGE
    }

    fun parseServerTimestamp(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        runCatching { return OffsetDateTime.parse(value).toInstant() }
        runCatching { return LocalDateTime.parse(value.replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME).atZone(UniversityZone).toInstant() }
        return null
    }

    fun phoneSurelyDidNotAct(error: Throwable): Boolean = when (error) {
        LkDirectException.NoCredentials,
        LkDirectException.CredentialsRejected,
        LkDirectException.Offline,
        LkDirectException.Blocked,
        is LkDirectException.Rejected,
        -> true
        is LkDirectException.Unreachable -> !error.requestMayHaveArrived
        else -> false
    }

    fun serverCouldNotReachCabinet(error: Throwable, kind: LkRequestKind): Boolean = when (error) {
        is ApiException -> when {
            error.statusCode == 401 -> error.serverMessage?.contains("ЛК") == true
            error.statusCode == 429 -> true
            kind == LkRequestKind.ACTION -> error.statusCode in setOf(502, 503, 504)
            else -> error.statusCode >= 500 || error.statusCode == 408
        }
        is LkDirectException -> false
        is UnknownHostException, is ConnectException, is NoRouteToHostException, is SSLException -> true
        is IOException -> kind != LkRequestKind.ACTION
        is SerializationException -> kind == LkRequestKind.READ
        else -> false
    }
}
