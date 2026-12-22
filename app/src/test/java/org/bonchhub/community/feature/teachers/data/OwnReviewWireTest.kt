package org.bonchhub.community.feature.teachers.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.teachers.domain.CreateBlockReason
import org.bonchhub.community.feature.teachers.domain.ReviewRefusal
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class OwnReviewWireTest {
    private val receivedAt = Instant.parse("2026-09-19T08:00:00Z")

    private fun snapshot() = wirePayload(OwnReviewSnapshotResponse.serializer(), "own_review_snapshot.json")

    @Test
    fun `a wait becomes a moment at the instant it is received`() {
        val limits = snapshot().toDocument(receivedAt).toDomain().limits

        assertEquals(receivedAt.plusSeconds(3600), limits.editAvailableAt)
        assertFalse(limits.canEdit(receivedAt))
        assertTrue(limits.canEdit(receivedAt.plusSeconds(3600)))
    }

    @Test
    fun `a cached snapshot still names the same moment when read back later`() {
        val document = snapshot().toDocument(receivedAt)
        val reread = wireJson.decodeFromString(
            OwnReviewDocument.serializer(),
            wireJson.encodeToString(OwnReviewDocument.serializer(), document),
        )

        assertEquals(receivedAt.plusSeconds(3600), reread.toDomain().limits.editAvailableAt)
    }

    @Test
    fun `the review is dated by the server's Moscow day and knows it was edited`() {
        val review = snapshot().toDocument(receivedAt).toDomain().review!!

        assertEquals(LocalDate.of(2026, 9, 18), review.createdOn)
        assertTrue(review.isEdited)
        assertEquals("Марина Гусева", review.authorName)
        assertEquals(5, review.content.rating)
    }

    @Test
    fun `no review is no review, and the create block names its reason`() {
        val response = wireJson.decodeFromString(
            OwnReviewSnapshotResponse.serializer(),
            """{"teacherId": 1, "review": null, "limits": {"editsPerDay": 3, "editsLeft": 3,
                "editAvailableInSeconds": null, "createBlockedReason": "create_limit",
                "createAvailableInSeconds": 600, "recreateCooldownHours": 24}}""",
        )
        val snapshot = response.toDocument(receivedAt).toDomain()

        assertNull(snapshot.review)
        assertEquals(CreateBlockReason.DAILY_LIMIT, snapshot.limits.createBlock?.reason)
        assertEquals(receivedAt.plusSeconds(600), snapshot.limits.activeCreateBlock(receivedAt)?.availableAt)
        assertNull(snapshot.limits.activeCreateBlock(receivedAt.plusSeconds(600)))
    }

    @Test
    fun `an unknown block reason is still a wait`() {
        val response = wireJson.decodeFromString(
            OwnReviewSnapshotResponse.serializer(),
            """{"teacherId": 1, "limits": {"editsPerDay": 3, "editsLeft": 3,
                "createBlockedReason": "something_new", "createAvailableInSeconds": 60}}""",
        )

        assertEquals(
            CreateBlockReason.RECENTLY_DELETED,
            response.toDocument(receivedAt).toDomain().limits.createBlock?.reason,
        )
    }

    private fun refusal(status: Int, body: String): ReviewRefusal {
        val detail = wireJson.parseToJsonElement(body).jsonObject["detail"]
        val exception = if (detail != null && detail is kotlinx.serialization.json.JsonObject) {
            ApiException(
                statusCode = status,
                code = (detail["code"] as? kotlinx.serialization.json.JsonPrimitive)?.content,
                serverMessage = (detail["message"] as? kotlinx.serialization.json.JsonPrimitive)?.content,
                detail = detail,
            )
        } else {
            ApiException(statusCode = status, serverMessage = body)
        }
        return exception.toReviewRefusal(receivedAt)
    }

    @Test
    fun `an edit limit carries the limit and when the next edit frees up`() {
        val refusal = refusal(
            429,
            """{"detail": {"code": "edit_limit", "message": "…", "retryAfterSeconds": 5400, "limit": 3}}""",
        )

        assertEquals(ReviewRefusal.EditLimit(limit = 3, availableAt = receivedAt.plusSeconds(5400)), refusal)
    }

    @Test
    fun `a second review names the one that exists`() {
        assertEquals(
            ReviewRefusal.AlreadyReviewed(reviewId = 4412),
            refusal(409, """{"detail": {"code": "already_reviewed", "message": "…", "reviewId": 4412}}"""),
        )
    }

    @Test
    fun `the pause after a delete says when`() {
        assertEquals(
            ReviewRefusal.RecentlyDeleted(receivedAt.plusSeconds(7200)),
            refusal(429, """{"detail": {"code": "recreate_cooldown", "message": "…", "retryAfterSeconds": 7200}}"""),
        )
    }

    @Test
    fun `a throttle the server asked no sheet for is told in the server's words`() {
        assertEquals(
            ReviewRefusal.Refused("Отзывы можно отправлять не чаще нескольких раз в минуту."),
            refusal(
                429,
                """{"detail": {"code": "rate_limited", "message": "Отзывы можно отправлять не чаще нескольких раз в минуту.", "retryAfterSeconds": 12}}""",
            ),
        )
    }

    @Test
    fun `a code this build does not know is shown in the server's words`() {
        assertEquals(
            ReviewRefusal.Refused("Новое правило."),
            refusal(400, """{"detail": {"code": "something_new", "message": "Новое правило."}}"""),
        )
    }

    @Test
    fun `a refusal without a code falls back to its status`() {
        assertEquals(ReviewRefusal.NotFound, refusal(404, """{"detail": "Not Found"}"""))
        assertEquals(ReviewRefusal.SignInRequired, refusal(401, """{"detail": "Not authenticated"}"""))
        assertEquals(ReviewRefusal.Unavailable, refusal(422, """{"detail": [{"loc": ["body"], "msg": "x"}]}"""))
    }

}
