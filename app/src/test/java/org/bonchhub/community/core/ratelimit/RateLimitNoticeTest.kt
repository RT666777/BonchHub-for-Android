package org.bonchhub.community.core.ratelimit

import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class RateLimitNoticeTest {
    private val receivedAt = Instant.parse("2026-09-22T12:00:00Z")

    @Test
    fun `the block decides everything, and the wait counts from receipt`() {
        val notice = notice(429, fixture("rate_limit_comment.json"), retryAfter = "42")

        assertEquals(
            RateLimitNotice(
                scope = "reviews:comment",
                title = "Слишком много комментариев",
                message = "Комментарии можно оставлять не чаще нескольких раз в минуту.",
                retryAt = receivedAt.plusSeconds(42),
                presentation = RateLimitPresentation.ALERT,
            ),
            notice,
        )
    }

    @Test
    fun `a background limit asks for no sheet`() {
        assertEquals(
            RateLimitPresentation.NONE,
            notice(429, fixture("rate_limit_background.json"), retryAfter = "2")?.presentation,
        )
    }

    @Test
    fun `without seconds in the block the header's are used`() {
        val body = json("""{"rateLimit": {"scope": "a", "title": "t", "message": "m", "presentation": "alert"}}""")
        assertEquals(receivedAt.plusSeconds(30), notice(429, body, retryAfter = "30")?.retryAt)
    }

    @Test
    fun `a presentation this build has never heard of is a sheet rather than silence`() {
        val body = json("""{"rateLimit": {"scope": "a", "presentation": "banner"}}""")
        val notice = notice(429, body, retryAfter = null)

        assertEquals(RateLimitPresentation.ALERT, notice?.presentation)
        assertNull("a wait nobody stated is unknown, not «now»", notice?.retryAt)
    }

    @Test
    fun `blank words are left for the sheet's own`() {
        val notice = notice(429, json("""{"rateLimit": {"title": "  ", "message": ""}}"""), retryAfter = null)
        assertNull(notice?.title)
        assertNull(notice?.message)
    }

    @Test
    fun `a 429 without the block is a limit nothing is known about, and opens no sheet`() {
        val proxy = notice(429, body = null, retryAfter = "10")
        assertEquals(RateLimitPresentation.NONE, proxy?.presentation)
        assertEquals(receivedAt.plusSeconds(10), proxy?.retryAt)

        val oldServer = notice(429, json("""{"detail": {"code": "rate_limited", "message": "Слишком часто."}}"""), "60")
        assertEquals(RateLimitPresentation.NONE, oldServer?.presentation)
    }

    @Test
    fun `an ordinary refusal is not a limit`() {
        assertNull(notice(409, json("""{"detail": {"code": "taken"}}"""), retryAfter = null))
        assertNull(notice(500, body = null, retryAfter = null))
    }

    @Test
    fun `a negative Retry-After does not put the moment in the past`() {
        assertEquals(receivedAt, notice(429, body = null, retryAfter = "-5")?.retryAt)
    }

    private fun notice(status: Int, body: JsonObject?, retryAfter: String?) =
        rateLimitNoticeOf(status, body, retryAfter, receivedAt)

    private fun fixture(name: String): JsonObject = json(wireFixture(name))

    private fun json(text: String): JsonObject = wireJson.parseToJsonElement(text).jsonObject
}
