package org.bonchhub.community.core.lkdirect

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.security.KeystoreCipher
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

class LkCredentials(val userId: String, val login: String, val password: String) {
    val fingerprint: String by lazy {
        MessageDigest.getInstance("SHA-256")
            .digest("${login.lowercase()}\u0000$password".toByteArray())
            .joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
    }

    override fun equals(other: Any?): Boolean = other is LkCredentials &&
        userId == other.userId && login == other.login && password == other.password

    override fun hashCode(): Int = 31 * (31 * userId.hashCode() + login.hashCode()) + password.hashCode()

    override fun toString(): String = "LkCredentials(userId=$userId)"
}

data class LkStoredCredentials(val userId: String, val login: String, val rejected: Boolean)

interface LkCredentialStore {
    val stored: Flow<LkStoredCredentials?>

    val prefersPhone: Flow<Boolean>

    suspend fun setPrefersPhone(enabled: Boolean)

    suspend fun load(userId: String): LkCredentials?

    suspend fun save(credentials: LkCredentials)

    suspend fun clear()

    suspend fun isRejected(credentials: LkCredentials): Boolean

    suspend fun markRejected(credentials: LkCredentials)

    suspend fun session(userId: String): String?

    suspend fun saveSession(userId: String, miden: String)

    suspend fun clearSession(userId: String)
}

private val Context.lkDirectDataStore: DataStore<Preferences> by preferencesDataStore(name = "lk_direct")

@Singleton
class KeystoreLkCredentialStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LkCredentialStore {
    private val dataStore get() = context.lkDirectDataStore
    private val cipher = KeystoreCipher(KEY_ALIAS)

    override val stored: Flow<LkStoredCredentials?> = dataStore.data
        .map { preferences ->
            val credentials = preferences[CREDENTIALS]?.let(::decodeCredentials) ?: return@map null
            LkStoredCredentials(
                userId = credentials.userId,
                login = credentials.login,
                rejected = preferences[REJECTED] == credentials.fingerprint,
            )
        }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    override val prefersPhone: Flow<Boolean> =
        dataStore.data.map { it[PREFERS_PHONE] ?: false }.distinctUntilChanged()

    override suspend fun setPrefersPhone(enabled: Boolean) {
        withContext(ioDispatcher) { dataStore.edit { it[PREFERS_PHONE] = enabled } }
    }

    override suspend fun load(userId: String): LkCredentials? = withContext(ioDispatcher) {
        val credentials = dataStore.data.first()[CREDENTIALS]?.let(::decodeCredentials) ?: return@withContext null
        if (credentials.userId == userId) return@withContext credentials
        dataStore.edit { preferences ->
            if (preferences[CREDENTIALS]?.let(::decodeCredentials)?.userId != userId) forget(preferences)
        }
        null
    }

    override suspend fun save(credentials: LkCredentials) {
        withContext(ioDispatcher) {
            dataStore.edit { preferences ->
                preferences[CREDENTIALS] = cipher.encrypt(
                    listOf(credentials.userId, credentials.login, credentials.password).joinToString(SEPARATOR),
                )
                if (preferences[REJECTED] != credentials.fingerprint) preferences.remove(REJECTED)
                preferences.remove(SESSION)
            }
        }
    }

    override suspend fun clear() {
        withContext(ioDispatcher) { dataStore.edit(::forget) }
    }

    override suspend fun isRejected(credentials: LkCredentials): Boolean =
        withContext(ioDispatcher) { dataStore.data.first()[REJECTED] == credentials.fingerprint }

    override suspend fun markRejected(credentials: LkCredentials) {
        withContext(ioDispatcher) { dataStore.edit { it[REJECTED] = credentials.fingerprint } }
    }

    override suspend fun session(userId: String): String? = withContext(ioDispatcher) {
        val fields = dataStore.data.first()[SESSION]?.let(cipher::decrypt)?.split(SEPARATOR)
        fields?.takeIf { it.size == 2 && it[0] == userId }?.get(1)?.takeIf { it.isNotEmpty() }
    }

    override suspend fun saveSession(userId: String, miden: String) {
        withContext(ioDispatcher) {
            dataStore.edit { it[SESSION] = cipher.encrypt("$userId$SEPARATOR$miden") }
        }
    }

    override suspend fun clearSession(userId: String) {
        withContext(ioDispatcher) {
            dataStore.edit { preferences ->
                val owner = preferences[SESSION]?.let(cipher::decrypt)?.substringBefore(SEPARATOR)
                if (owner == null || owner == userId) preferences.remove(SESSION)
            }
        }
    }

    private fun forget(preferences: androidx.datastore.preferences.core.MutablePreferences) {
        preferences.remove(CREDENTIALS)
        preferences.remove(SESSION)
        preferences.remove(REJECTED)
    }

    private fun decodeCredentials(stored: String): LkCredentials? {
        val fields = cipher.decrypt(stored)?.split(SEPARATOR) ?: return null
        if (fields.size != 3 || fields.any { it.isEmpty() }) return null
        return LkCredentials(userId = fields[0], login = fields[1], password = fields[2])
    }

    private companion object {
        val CREDENTIALS = stringPreferencesKey("credentials")
        val SESSION = stringPreferencesKey("session")
        val REJECTED = stringPreferencesKey("rejected_fingerprint")
        val PREFERS_PHONE = booleanPreferencesKey("prefers_phone")

        const val KEY_ALIAS = "bonchhub_lk_direct"

        const val SEPARATOR = "\u001F"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class LkCredentialStoreModule {
    @Binds
    @Singleton
    abstract fun bind(impl: KeystoreLkCredentialStore): LkCredentialStore
}
