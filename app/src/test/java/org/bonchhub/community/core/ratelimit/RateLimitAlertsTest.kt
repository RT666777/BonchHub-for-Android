package org.bonchhub.community.core.ratelimit

import org.bonchhub.community.core.network.ApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class RateLimitAlertsTest {
    private val now = Instant.parse("2026-09-22T12:00:00Z")
    private val visibility = object : AppVisibility {
        override var isForeground = true
    }
    private val alerts = RateLimitAlerts(visibility)

    @Test
    fun `a refusal that asks for the sheet opens it`() {
        val notice = notice("messaging:send", 15)
        alerts.report(notice)
        assertEquals(notice, alerts.notice.value)
    }

    @Test
    fun `a refusal the server asked to keep quiet opens nothing`() {
        alerts.report(notice("http:user", 5, RateLimitPresentation.NONE))
        assertNull(alerts.notice.value)
    }

    @Test
    fun `nothing opens while the app is in the background`() {
        visibility.isForeground = false
        alerts.report(notice("messaging:send", 15))
        assertNull(alerts.notice.value)
    }

    @Test
    fun `the same limit again keeps the later moment, so the wait never shrinks`() {
        alerts.report(notice("reviews:comment", 240))
        alerts.report(notice("reviews:comment", 60))
        assertEquals(now.plusSeconds(240), alerts.notice.value?.retryAt)
    }

    @Test
    fun `a different limit replaces what the sheet says`() {
        alerts.report(notice("reviews:comment", 240))
        val newer = notice("messaging:send", 15)
        alerts.report(newer)
        assertEquals(newer, alerts.notice.value)
    }

    @Test
    fun `closing the sheet closes only the refusal that was on it`() {
        val read = notice("reviews:comment", 240)
        alerts.report(read)
        val unread = notice("messaging:send", 15)
        alerts.report(unread)

        alerts.dismiss(read)
        assertEquals(unread, alerts.notice.value)

        alerts.dismiss(unread)
        assertNull(alerts.notice.value)
    }

    @Test
    fun `a screen leaves out only what the sheet has said`() {
        assertTrue(ApiException(429, rateLimit = notice("a", 5)).isShownAsRateLimitAlert)
        assertFalse(ApiException(429, rateLimit = notice("a", 5, RateLimitPresentation.NONE)).isShownAsRateLimitAlert)
        assertFalse(ApiException(429).isShownAsRateLimitAlert)
        assertFalse(IOException().isShownAsRateLimitAlert)
    }

    private fun notice(
        scope: String,
        seconds: Long,
        presentation: RateLimitPresentation = RateLimitPresentation.ALERT,
    ) = RateLimitNotice(scope, "t", "m", now.plusSeconds(seconds), presentation)
}
