package org.bonchhub.community.core.account

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.security.KeystoreCipher
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

data class SessionTokens(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val accessExpiresAtEpochSeconds: Long,
) {
    fun isExpiringWithin(seconds: Long, nowEpochSeconds: Long): Boolean =
        nowEpochSeconds + seconds >= accessExpiresAtEpochSeconds
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SessionPreferences

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "session_tokens",
)

interface TokenStore {
    val tokens: Flow<SessionTokens?>

    suspend fun read(): SessionTokens?

    suspend fun save(tokens: SessionTokens)

    suspend fun clear()

    suspend fun replaceIfCurrent(expectedAccessToken: String, tokens: SessionTokens): Boolean
}

@Singleton
class KeystoreTokenStore @Inject constructor(
    @param:SessionPreferences private val dataStore: DataStore<Preferences>,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : TokenStore {
    private val cipher = KeystoreCipher(KEY_ALIAS)

    override val tokens: Flow<SessionTokens?> = dataStore.data.map { preferences ->
        preferences[SESSION]?.let(::decode)
    }

    override suspend fun read(): SessionTokens? = withContext(ioDispatcher) { tokens.first() }

    override suspend fun save(tokens: SessionTokens) {
        withContext(ioDispatcher) {
            dataStore.edit { preferences -> preferences[SESSION] = encode(tokens) }
        }
    }

    override suspend fun clear() {
        withContext(ioDispatcher) {
            dataStore.edit { preferences -> preferences.remove(SESSION) }
        }
    }

    override suspend fun replaceIfCurrent(
        expectedAccessToken: String,
        tokens: SessionTokens,
    ): Boolean =
        withContext(ioDispatcher) {
            var written = false
            dataStore.edit { preferences ->
                val current = preferences[SESSION]?.let(::decode)
                if (current != null && current.accessToken == expectedAccessToken) {
                    preferences[SESSION] = encode(tokens)
                    written = true
                }
            }
            written
        }

    private fun encode(tokens: SessionTokens): String = cipher.encrypt(
        listOf(
            tokens.accessToken,
            tokens.refreshToken,
            tokens.userId,
            tokens.accessExpiresAtEpochSeconds.toString(),
        ).joinToString(FIELD_SEPARATOR)
    )

    private fun decode(stored: String): SessionTokens? {
        val fields = cipher.decrypt(stored)?.split(FIELD_SEPARATOR) ?: return null
        if (fields.size != 4) return null
        return SessionTokens(
            accessToken = fields[0],
            refreshToken = fields[1],
            userId = fields[2],
            accessExpiresAtEpochSeconds = fields[3].toLongOrNull() ?: 0L,
        )
    }

    private companion object {
        val SESSION = stringPreferencesKey("session")

        const val KEY_ALIAS = "bonchhub_session_tokens"

        const val FIELD_SEPARATOR = "\u001F"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TokenStoreModule {
    @Binds
    @Singleton
    abstract fun bindTokenStore(impl: KeystoreTokenStore): TokenStore

    companion object {
        @Provides
        @Singleton
        @SessionPreferences
        fun provideSessionDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = context.sessionDataStore
    }
}
