package org.bonchhub.community.core.lkdirect

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.feed.data.FakeTokenStore
import org.bonchhub.community.testing.InMemoryLkCredentialStore
import org.bonchhub.community.testing.SteppingClock
import org.bonchhub.community.testing.unusedLkCabinet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Duration
import java.time.Instant

class LkAccessTest {
    private val clock = SteppingClock()
    private val store = InMemoryLkCredentialStore(LkCredentials("student", "login", "secret"))
    private val tokens = FakeTokenStore("student")

    private fun access(available: Boolean = true) = LkAccess(
        store = store,
        tokenStore = tokens,
        cabinet = { unusedLkCabinet(clock) },
        clock = clock,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        available = available,
    )

    private class Calls {
        var server = 0
        var phone = 0
    }

    private suspend fun LkAccess.read(
        calls: Calls,
        server: () -> String = { "server" },
        phone: () -> String = { "phone" },
        kind: LkRequestKind = LkRequestKind.READ,
        stale: Boolean = false,
    ): String = perform(
        resource = "zachetka",
        kind = kind,
        server = { calls.server++; server() },
        phone = { calls.phone++; phone() },
        isStale = { stale && it == "server" },
    )

    private val lkUnavailable = ApiException(statusCode = 502, serverMessage = "ЛК недоступен.")

    @Test
    fun `with no password on the phone the server is the only path`() = runTest {
        store.credentials.value = null
        val calls = Calls()

        val failure = runCatching { access().read(calls, server = { throw lkUnavailable }) }.exceptionOrNull()

        assertSame(lkUnavailable, failure)
        assertEquals(0, calls.phone)
    }

    @Test
    fun `a working server is asked alone`() = runTest {
        val calls = Calls()

        assertEquals("server", access().read(calls))
        assertEquals(1, calls.server)
        assertEquals(0, calls.phone)
    }

    @Test
    fun `the demo build never asks the cabinet`() = runTest {
        val calls = Calls()

        val failure = runCatching { access(available = false).read(calls, server = { throw lkUnavailable }) }

        assertTrue(failure.isFailure)
        assertEquals(0, calls.phone)
    }

    @Test
    fun `a server that cannot reach the cabinet is answered by the phone`() = runTest {
        val calls = Calls()

        assertEquals("phone", access().read(calls, server = { throw lkUnavailable }))
        assertEquals(1, calls.phone)
    }

    @Test
    fun `after the phone has answered for the server it goes first for five minutes`() = runTest {
        val access = access()
        access.read(Calls(), server = { throw lkUnavailable })

        val during = Calls()
        assertEquals("phone", access.read(during))
        assertEquals(0, during.server)
        assertTrue(access.state.first().isServerDegraded)

        clock.now = clock.now.plus(LkAccess.DEGRADED_WINDOW).plusSeconds(1)
        val after = Calls()
        assertEquals("server", access.read(after))
        assertEquals(0, after.phone)
    }

    @Test
    fun `a phone that fails too leaves the server first and reports the server's failure`() = runTest {
        val access = access()
        val phoneFailure = LkDirectException.Offline

        val failure = runCatching {
            access.read(Calls(), server = { throw lkUnavailable }, phone = { throw phoneFailure })
        }.exceptionOrNull()

        assertSame(lkUnavailable, failure)
        val next = Calls()
        access.read(next)
        assertEquals(0, next.phone)
        assertFalse(access.state.first().isServerDegraded)
    }

    @Test
    fun `our own session refused is not a reason to ask the cabinet`() = runTest {
        val calls = Calls()
        val unauthorized = ApiException(statusCode = 401, serverMessage = "Not authenticated")

        val failure = runCatching { access().read(calls, server = { throw unauthorized }) }.exceptionOrNull()

        assertSame(unauthorized, failure)
        assertEquals(0, calls.phone)
    }

    @Test
    fun `the cabinet session dead on the server is`() = runTest {
        val calls = Calls()
        val deadCabinetSession = ApiException(
            statusCode = 401,
            serverMessage = "Сессия ЛК истекла, автоматическая переавторизация не удалась. Нужно войти заново.",
        )

        assertEquals("phone", access().read(calls, server = { throw deadCabinetSession }))
    }

    @Test
    fun `an answer the server has not refreshed in a long while is refreshed from the phone`() = runTest {
        val calls = Calls()

        assertEquals("phone", access().read(calls, stale = true))
        assertEquals(1, calls.server)
        assertEquals(1, calls.phone)
    }

    @Test
    fun `a stale answer is retried from the phone no more than once in three minutes`() = runTest {
        val access = access()
        access.read(Calls(), stale = true, phone = { throw LkDirectException.Offline })

        val soon = Calls()
        assertEquals("server", access.read(soon, stale = true))
        assertEquals(0, soon.phone)

        clock.now = clock.now.plus(LkAccess.STALE_RETRY_INTERVAL)
        val later = Calls()
        assertEquals("phone", access.read(later, stale = true))
    }

    @Test
    fun `a stale answer is kept when the phone cannot do better`() = runTest {
        assertEquals("server", access().read(Calls(), stale = true, phone = { throw LkDirectException.Blocked }))
    }

    @Test
    fun `staleness is about reads only`() = runTest {
        val calls = Calls()

        access().read(calls, stale = true, kind = LkRequestKind.IDEMPOTENT_ACTION)

        assertEquals(0, calls.phone)
    }

    @Test
    fun `with the switch on the phone goes first`() = runTest {
        store.prefers.value = true
        val calls = Calls()

        assertEquals("phone", access().read(calls))
        assertEquals(0, calls.server)
    }

    @Test
    fun `with the switch on the server is the fallback`() = runTest {
        store.prefers.value = true
        val calls = Calls()

        assertEquals("server", access().read(calls, phone = { throw LkDirectException.Unreachable(true) }))
    }

    @Test
    fun `with the switch on the cabinet's failure is the one reported`() = runTest {
        store.prefers.value = true
        val phoneFailure = LkDirectException.Blocked

        val failure = runCatching {
            access().read(Calls(), server = { throw lkUnavailable }, phone = { throw phoneFailure })
        }.exceptionOrNull()

        assertSame(phoneFailure, failure)
    }

    @Test
    fun `with the switch on but no password the server is still the path`() = runTest {
        store.prefers.value = true
        store.credentials.value = null
        val calls = Calls()

        assertEquals("server", access().read(calls))
        assertFalse(access().state.first().switchOn)
    }

    @Test
    fun `a refused password never reaches the phone path`() = runTest {
        store.markRejected(store.credentials.value!!)
        store.prefers.value = true
        val calls = Calls()

        val failure = runCatching { access().read(calls, server = { throw lkUnavailable }) }

        assertTrue(failure.isFailure)
        assertEquals(0, calls.phone)
        assertTrue(access().state.first().credentialsRejected)
    }

    @Test
    fun `another account's password is never lent and is forgotten`() = runTest {
        tokens.signIn("someone-else")
        val calls = Calls()

        runCatching { access().read(calls, server = { throw lkUnavailable }) }

        assertEquals(0, calls.phone)
        assertNull(store.credentials.value)
    }

    @Test
    fun `a new pair forgets the refusal of the old one`() = runTest {
        val old = store.credentials.value!!
        store.markRejected(old)

        access().rememberSignIn("student", "login", "new-secret")

        assertFalse(store.isRejected(store.credentials.value!!))
        assertFalse(access().state.first().credentialsRejected)
    }

    @Test
    fun `signing out forgets the password`() = runTest {
        access().forgetCredentials()

        assertNull(store.credentials.value)
    }

    @Test
    fun `a letter is sent from the phone only when the server surely sent nothing`() = runTest {
        for ((failure, expectedPhone) in listOf(
            ApiException(statusCode = 503) to 1,
            ApiException(statusCode = 502) to 1,
            ApiException(statusCode = 500) to 0,
            ConnectException() to 1,
            UnknownHostException() to 1,
            SocketTimeoutException() to 0,
        )) {
            val calls = Calls()
            runCatching { access().read(calls, kind = LkRequestKind.ACTION, server = { throw failure }) }
            assertEquals("$failure", expectedPhone, calls.phone)
        }
    }

    @Test
    fun `a letter that may have reached the cabinet from the phone is not sent again by the server`() = runTest {
        store.prefers.value = true
        for ((failure, expectedServer) in listOf(
            LkDirectException.Unreachable(requestMayHaveArrived = true) to 0,
            LkDirectException.Unreachable(requestMayHaveArrived = false) to 1,
            LkDirectException.Offline to 1,
            LkDirectException.Rejected("Тема сообщения обязательна.") to 1,
            LkDirectException.BadStatus(500) to 0,
        )) {
            val calls = Calls()
            runCatching { access().read(calls, kind = LkRequestKind.ACTION, phone = { throw failure }) }
            assertEquals("$failure", expectedServer, calls.server)
        }
    }

    @Test
    fun `an attendance mark is repeated by the other path whatever happened`() = runTest {
        store.prefers.value = true
        val calls = Calls()

        val answer = access().read(
            calls,
            kind = LkRequestKind.IDEMPOTENT_ACTION,
            phone = { throw LkDirectException.Unreachable(requestMayHaveArrived = true) },
        )

        assertEquals("server", answer)
    }

    @Test
    fun `a defect of the phone path never takes the app down`() = runTest {
        val behindServer = runCatching {
            access().read(Calls(), server = { throw lkUnavailable }, phone = { throw ExceptionInInitializerError("regex") })
        }.exceptionOrNull()
        assertSame(lkUnavailable, behindServer)

        store.prefers.value = true
        val phoneFirst = access().read(Calls(), phone = { throw NoClassDefFoundError("LkPageParsers") })
        assertEquals("server", phoneFirst)
    }

    @Test
    fun `reads fall back on almost any failure of the server`() {
        val read = LkRequestKind.READ
        assertTrue(LkRouting.serverCouldNotReachCabinet(ApiException(500), read))
        assertTrue(LkRouting.serverCouldNotReachCabinet(ApiException(408), read))
        assertTrue(LkRouting.serverCouldNotReachCabinet(ApiException(429), read))
        assertTrue(LkRouting.serverCouldNotReachCabinet(SocketTimeoutException(), read))
        assertTrue(LkRouting.serverCouldNotReachCabinet(IOException("reset"), read))
        assertTrue(LkRouting.serverCouldNotReachCabinet(SerializationException("odd"), read))
        assertFalse(LkRouting.serverCouldNotReachCabinet(ApiException(404), read))
        assertFalse(LkRouting.serverCouldNotReachCabinet(ApiException(403), read))
        assertFalse(LkRouting.serverCouldNotReachCabinet(IllegalStateException(), read))
    }

    @Test
    fun `the server's answer is stale only when cached and older than twenty minutes`() {
        val now = Instant.parse("2026-11-20T12:00:00Z")
        assertFalse(LkRouting.isStale(isCached = null, updatedAt = null, now = now))
        assertFalse(LkRouting.isStale(isCached = false, updatedAt = "2026-11-19T10:00:00", now = now))
        assertFalse(LkRouting.isStale(isCached = true, updatedAt = "2026-11-20T14:50:00", now = now))
        assertTrue(LkRouting.isStale(isCached = true, updatedAt = "2026-11-20T14:30:00", now = now))
        assertTrue(LkRouting.isStale(isCached = true, updatedAt = null, now = now))
        assertTrue(LkRouting.isStale(isCached = true, updatedAt = "garbage", now = now))
    }

    @Test
    fun `a naive server timestamp is a Moscow wall clock, a zoned one is taken as written`() {
        assertEquals(Instant.parse("2026-11-20T11:00:00Z"), LkRouting.parseServerTimestamp("2026-11-20T14:00:00"))
        assertEquals(Instant.parse("2026-11-20T11:00:00.123456Z"), LkRouting.parseServerTimestamp("2026-11-20T14:00:00.123456"))
        assertEquals(Instant.parse("2026-11-20T11:00:00Z"), LkRouting.parseServerTimestamp("2026-11-20 14:00:00"))
        assertEquals(Instant.parse("2026-11-20T14:00:00Z"), LkRouting.parseServerTimestamp("2026-11-20T14:00:00+00:00"))
        assertNull(LkRouting.parseServerTimestamp(""))
    }

    @Test
    fun `the stale threshold is iOS's`() {
        assertEquals(Duration.ofMinutes(20), LkRouting.STALE_AGE)
        assertEquals(Duration.ofMinutes(5), LkAccess.DEGRADED_WINDOW)
        assertEquals(Duration.ofMinutes(3), LkAccess.STALE_RETRY_INTERVAL)
    }

    @Test
    fun `the phone surely did not act only when nothing could have reached the cabinet`() {
        assertTrue(LkRouting.phoneSurelyDidNotAct(LkDirectException.NoCredentials))
        assertTrue(LkRouting.phoneSurelyDidNotAct(LkDirectException.CredentialsRejected))
        assertTrue(LkRouting.phoneSurelyDidNotAct(LkDirectException.Blocked))
        assertFalse(LkRouting.phoneSurelyDidNotAct(LkDirectException.SessionExpired))
        assertFalse(LkRouting.phoneSurelyDidNotAct(LkDirectException.UnexpectedPage("?")))
        assertFalse(LkRouting.phoneSurelyDidNotAct(IOException()))
        assertTrue(LkRouting.phoneSurelyDidNotAct(LkDirectException.Offline))
    }

}
