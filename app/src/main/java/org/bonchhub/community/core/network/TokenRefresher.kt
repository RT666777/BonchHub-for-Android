package org.bonchhub.community.core.network

import org.bonchhub.community.core.account.SessionTokens
import org.bonchhub.community.core.account.TokenStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenRefresher @Inject constructor(
    private val tokenStore: TokenStore,
    private val authApi: AuthApi,
) {
    private val mutex = Mutex()

    suspend fun refresh(staleAccessToken: String?): String? = mutex.withLock {
        val current = tokenStore.read() ?: return null

        if (staleAccessToken != null && current.accessToken != staleAccessToken) {
            return current.accessToken
        }

        val session = try {
            authApi.refresh(RefreshRequest(current.refreshToken))
        } catch (failure: ApiException) {
            if (!failure.isUnauthorized) throw failure
            tokenStore.clear()
            return null
        }

        val renewed = session.toSessionTokens(fallbackRefreshToken = current.refreshToken)
        return if (tokenStore.replaceIfCurrent(current.accessToken, renewed)) {
            renewed.accessToken
        } else {
            tokenStore.read()?.accessToken
        }
    }
}

@Singleton
class TokenAuthenticator @Inject constructor(
    private val refresher: TokenRefresher,
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        val staleHeader = response.request.header("Authorization") ?: return null
        if (response.priorResponse != null) return null

        val stale = staleHeader.removePrefix("Bearer ").trim()
        val renewed = runBlocking {
            runCatching { refresher.refresh(staleAccessToken = stale) }.getOrNull()
        } ?: return null

        if (renewed == stale) return null

        return response.request.newBuilder()
            .header("Authorization", "Bearer $renewed")
            .build()
    }
}

fun AuthSessionDto.toSessionTokens(
    fallbackRefreshToken: String? = null,
    nowEpochSeconds: Long = System.currentTimeMillis() / 1000,
): SessionTokens = SessionTokens(
    accessToken = accessToken,
    refreshToken = refreshToken ?: fallbackRefreshToken.orEmpty(),
    userId = userId,
    accessExpiresAtEpochSeconds = nowEpochSeconds + (expiresIn ?: 0L),
)
