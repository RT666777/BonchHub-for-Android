package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.network.ApiErrorInterceptor
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.AppVisibility
import org.bonchhub.community.core.ratelimit.RateLimitAlerts
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.domain.FeedException
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.time.Instant

class FeedFailureTest {
    private val alerts = RateLimitAlerts(object : AppVisibility {
        override val isForeground = true
    })
    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-10-30T12:00:00Z")
    }
    private val server = MockWebServer().apply { start() }
    private val client = OkHttpClient.Builder()
        .addInterceptor(ApiErrorInterceptor(wireJson, alerts, clock))
        .build()

    @After
    fun stop() = server.close()

    private fun api(status: Int, code: String? = null, message: String? = null) =
        ApiException(statusCode = status, code = code, serverMessage = message)

    @Test
    fun `a snapshot the server forgot is a session that expired, by its code on any request`() {
        assertTrue(feedFailure(api(409, "feed_session_expired", "Лента обновилась.")) is FeedException.SessionExpired)
        assertTrue(feedFailure(api(409, "feed_session_expired"), isPageRequest = true) is FeedException.SessionExpired)
    }

    @Test
    fun `a 409 with no code is the snapshot only on a page request`() {
        assertTrue(feedFailure(api(409), isPageRequest = true) is FeedException.SessionExpired)
        assertTrue(feedFailure(api(409)) is WallException.Unavailable)
        assertTrue(feedFailure(api(409, "edit_window_closed", "Поздно."), isPageRequest = true) is WallException.Refused)
    }

    @Test
    fun `an answer FastAPI gave for a malformed request is rejected, not a lost connection`() {
        val error = call(422, wireFixture("feed_error_schema_422.json"))

        val failure = feedFailure(error)

        assertNull(error.code)
        assertTrue(failure is FeedException.Rejected)
        assertSame(error, failure.cause)
    }

    @Test
    fun `a 422 that has a code is the server's rule speaking`() {
        val failure = feedFailure(api(422, "empty_body", "Нельзя отправить пустую запись."))

        assertTrue(failure is WallException.Refused)
        assertEquals("empty_body", (failure as WallException.Refused).code)
        assertEquals("Нельзя отправить пустую запись.", failure.serverMessage)
    }

    @Test
    fun `a limit that raised no sheet is throttled and carries the server's words`() {
        val error = call(429, wireFixture("rate_limit_background.json"), retryAfter = "2")

        val failure = feedFailure(error)

        assertTrue(failure is FeedException.Throttled)
        assertEquals("Приложение отправило слишком много запросов подряд.", (failure as FeedException.Throttled).serverMessage)
        assertNull(alerts.notice.value)
    }

    @Test
    fun `a 429 with no notice at all is throttled with nothing to quote`() {
        val failure = feedFailure(api(429))

        assertTrue(failure is FeedException.Throttled)
        assertNull((failure as FeedException.Throttled).serverMessage)
    }

    @Test
    fun `a limit that did raise its sheet passes through untouched`() {
        val error = call(429, wireFixture("rate_limit_username.json"), retryAfter = "4")

        assertSame(error, feedFailure(error))
        assertEquals(error.rateLimit, alerts.notice.value)
    }

    @Test
    fun `the wall's sorting still applies to everything this feed shares with it`() {
        assertTrue(feedFailure(api(404, "post_not_found", "Запись удалена или недоступна.")) is WallException.NotFound)
        assertTrue(feedFailure(api(401, "sign_in", "Войдите в профиль, чтобы видеть этот раздел.")) is WallException.SignInRequired)
        assertTrue(feedFailure(api(401)) is WallException.SignInRequired)
        assertTrue(feedFailure(api(409, "photo_unavailable", "Фото больше недоступно.")) is WallException.PhotoUnavailable)
        assertTrue(feedFailure(IOException("timeout")) is WallException.Unavailable)
    }

    @Test
    fun `a reply that is gone is a refusal and never a post that is gone`() {
        val reply = feedFailure(api(404, "reply_not_found", "Ответ уже удалён."))
        val person = feedFailure(api(404, "user_not_found", "Профиля нет или он приватный."))

        assertTrue(reply is WallException.Refused)
        assertEquals("Ответ уже удалён.", (reply as WallException.Refused).serverMessage)
        assertTrue(person is WallException.Refused)
    }

    @Test
    fun `a failure that is already sorted is not sorted again`() {
        val expired = FeedException.SessionExpired()
        val unavailable = WallException.Unavailable()

        assertSame(expired, feedFailure(expired))
        assertSame(unavailable, feedFailure(unavailable))
    }

    private fun call(status: Int, body: String, retryAfter: String? = null): ApiException {
        server.enqueue(
            MockResponse.Builder()
                .code(status)
                .body(body)
                .apply { if (retryAfter != null) addHeader("Retry-After", retryAfter) }
                .build(),
        )
        try {
            client.newCall(Request.Builder().url(server.url("/x")).build()).execute().close()
        } catch (error: ApiException) {
            return error
        }
        fail("expected an ApiException for HTTP $status")
        error("unreachable")
    }
}
