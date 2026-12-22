package org.bonchhub.community.core.network

import org.bonchhub.community.core.account.SessionTokens
import org.bonchhub.community.core.account.TokenStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenRefresherTest {
    private class FakeTokenStore(initial: SessionTokens?) : TokenStore {
        private val state = MutableStateFlow(initial)
        override val tokens: StateFlow<SessionTokens?> = state

        override suspend fun read(): SessionTokens? = state.value

        override suspend fun save(tokens: SessionTokens) {
            state.value = tokens
        }

        override suspend fun clear() {
            state.value = null
        }

        override suspend fun replaceIfCurrent(
            expectedAccessToken: String,
            tokens: SessionTokens,
        ): Boolean {
            if (state.value?.accessToken != expectedAccessToken) return false
            state.value = tokens
            return true
        }
    }

    private class FakeAuthApi(
        private val latencyMillis: Long = 0,
        private val failure: Exception? = null,
    ) : AuthApi {
        var refreshCalls = 0
            private set

        override suspend fun signIn(request: LkLoginRequest): AuthSessionDto =
            throw UnsupportedOperationException("sign-in is not part of these tests")

        override suspend fun refresh(request: RefreshRequest): AuthSessionDto {
            refreshCalls++
            if (latencyMillis > 0) delay(latencyMillis)
            failure?.let { throw it }
            return AuthSessionDto(
                accessToken = "access-$refreshCalls",
                refreshToken = "refresh-$refreshCalls",
                userId = "student",
                expiresIn = 3600,
            )
        }
    }

    private fun session(accessToken: String = "access-0") = SessionTokens(
        accessToken = accessToken,
        refreshToken = "refresh-0",
        userId = "student",
        accessExpiresAtEpochSeconds = 0,
    )

    @Test
    fun `four screens hitting 401 together produce one refresh`() = runTest {
        val store = FakeTokenStore(session())
        val api = FakeAuthApi(latencyMillis = 50)
        val refresher = TokenRefresher(store, api)

        val results = List(4) { async { refresher.refresh(staleAccessToken = "access-0") } }.awaitAll()

        assertEquals(1, api.refreshCalls)
        assertEquals(listOf("access-1", "access-1", "access-1", "access-1"), results)
    }

    @Test
    fun `a caller holding a token that was already replaced does not refresh again`() = runTest {
        val store = FakeTokenStore(session())
        val api = FakeAuthApi()
        val refresher = TokenRefresher(store, api)

        refresher.refresh(staleAccessToken = "access-0")
        val second = refresher.refresh(staleAccessToken = "access-0")

        assertEquals(1, api.refreshCalls)
        assertEquals("access-1", second)
    }

    @Test
    fun `the renewed pair replaces the stored one`() = runTest {
        val store = FakeTokenStore(session())
        val refresher = TokenRefresher(store, FakeAuthApi())

        refresher.refresh(staleAccessToken = "access-0")

        val stored = assertNotNull(store.read()).let { store.read()!! }
        assertEquals("access-1", stored.accessToken)
        assertEquals("refresh-1", stored.refreshToken)
        assertTrue(stored.accessExpiresAtEpochSeconds > 0)
    }

    @Test
    fun `a rejected refresh token ends the session`() = runTest {
        val store = FakeTokenStore(session())
        val refresher = TokenRefresher(
            store,
            FakeAuthApi(failure = ApiException(statusCode = 401, code = "invalid_refresh")),
        )

        val renewed = refresher.refresh(staleAccessToken = "access-0")

        assertNull(renewed)
        assertNull(store.read())
    }

    @Test
    fun `a server that is merely unwell does not sign the student out`() = runTest {
        val store = FakeTokenStore(session())
        val refresher = TokenRefresher(
            store,
            FakeAuthApi(failure = ApiException(statusCode = 503, code = "unavailable")),
        )

        val failure = runCatching { refresher.refresh(staleAccessToken = "access-0") }
            .exceptionOrNull()

        assertTrue(failure is ApiException)
        assertNotNull(store.read())
    }

    @Test
    fun `signing out during a refresh is not undone by it`() = runTest {
        val store = FakeTokenStore(session())
        val api = FakeAuthApi(latencyMillis = 50)
        val refresher = TokenRefresher(store, api)

        val refreshing = async { refresher.refresh(staleAccessToken = "access-0") }
        delay(10)
        store.clear()
        refreshing.await()

        assertNull(store.read())
    }

    @Test
    fun `refreshing without a session asks nothing of the server`() = runTest {
        val api = FakeAuthApi()
        val refresher = TokenRefresher(FakeTokenStore(null), api)

        assertNull(refresher.refresh(staleAccessToken = null))
        assertEquals(0, api.refreshCalls)
    }
}
