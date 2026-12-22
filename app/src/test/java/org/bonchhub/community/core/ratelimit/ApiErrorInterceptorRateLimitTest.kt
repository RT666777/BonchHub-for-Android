package org.bonchhub.community.core.ratelimit

import org.bonchhub.community.core.network.ApiErrorInterceptor
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.Instant

class ApiErrorInterceptorRateLimitTest {
    private val now = Instant.parse("2026-09-22T12:00:00Z")
    private val alerts = RateLimitAlerts(object : AppVisibility {
        override val isForeground = true
    })
    private val clock = object : AppClock {
        override fun instant(): Instant = now
    }
    private val server = MockWebServer()
    private val client = OkHttpClient.Builder()
        .addInterceptor(ApiErrorInterceptor(wireJson, alerts, clock))
        .build()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    @Test
    fun `a refusal in the common shape raises the sheet and still carries its detail`() {
        val error = call(429, wireFixture("rate_limit_username.json"), retryAfter = "4")

        assertEquals("rate_limited", error.code)
        assertEquals("username:write", error.rateLimit?.scope)
        assertEquals(now.plusSeconds(4), error.rateLimit?.retryAt)
        assertEquals(error.rateLimit, alerts.notice.value)
    }

    @Test
    fun `a quiet limit reaches the caller and raises nothing`() {
        val error = call(429, wireFixture("rate_limit_background.json"), retryAfter = "2")

        assertEquals(RateLimitPresentation.NONE, error.rateLimit?.presentation)
        assertNull(alerts.notice.value)
    }

    @Test
    fun `an ordinary refusal carries no limit`() {
        val error = call(409, """{"detail": {"code": "taken", "message": "Занято."}}""", retryAfter = null)

        assertEquals("taken", error.code)
        assertNull(error.rateLimit)
        assertNull(alerts.notice.value)
    }

    private fun call(status: Int, body: String, retryAfter: String?): ApiException {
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
