package org.bonchhub.community.feature.teachers.data

import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.teachers.domain.CreateBlock
import org.bonchhub.community.feature.teachers.domain.CreateBlockReason
import org.bonchhub.community.feature.teachers.domain.OwnReviewSnapshot
import org.bonchhub.community.feature.teachers.domain.OwnTeacherReview
import org.bonchhub.community.feature.teachers.domain.ReviewContent
import org.bonchhub.community.feature.teachers.domain.ReviewLimits
import org.bonchhub.community.feature.teachers.domain.ReviewRefusal
import org.bonchhub.community.feature.teachers.domain.ReviewRefusedException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

interface OwnReviewApi {
    @GET("teacher_reviews/mine")
    suspend fun mine(@Query("teacherId") teacherId: Int): OwnReviewSnapshotResponse

    @POST("teacher_reviews")
    suspend fun create(@Body request: CreateOwnReviewRequest): OwnReviewSnapshotResponse

    @PUT("teacher_reviews/{reviewId}")
    suspend fun update(
        @Path("reviewId") reviewId: Int,
        @Body request: OwnReviewContentRequest,
    ): OwnReviewSnapshotResponse

    @DELETE("teacher_reviews/{reviewId}")
    suspend fun delete(@Path("reviewId") reviewId: Int): OwnReviewSnapshotResponse
}

@Serializable
data class CreateOwnReviewRequest(
    val teacherId: Int,
    val text: String,
    val stars: Int,
    val isAnonymous: Boolean,
)

@Serializable
data class OwnReviewContentRequest(
    val text: String,
    val stars: Int,
    val isAnonymous: Boolean,
)

@Serializable
data class OwnReviewSnapshotResponse(
    val teacherId: Int,
    val review: OwnReviewResponse? = null,
    val limits: OwnReviewLimitsResponse,
)

@Serializable
data class OwnReviewResponse(
    val id: Int,
    val teacherId: Int,
    val text: String = "",
    val stars: Int? = null,
    val isAnonymous: Boolean = false,
    val author: String? = null,
    val createdAt: String? = null,
    val editedAt: String? = null,
)

@Serializable
data class OwnReviewLimitsResponse(
    val editsPerDay: Int,
    val editsLeft: Int,
    val editAvailableInSeconds: Long? = null,
    val createBlockedReason: String? = null,
    val createAvailableInSeconds: Long? = null,
    val recreateCooldownHours: Int = 24,
)

@Serializable
data class OwnReviewDocument(
    val teacherId: Int,
    val review: OwnReviewEntry? = null,
    val limits: OwnReviewLimitsEntry,
)

@Serializable
data class OwnReviewEntry(
    val id: Int,
    val teacherId: Int,
    val text: String,
    val stars: Int,
    val isAnonymous: Boolean,
    val author: String,
    val createdOn: String? = null,
    val isEdited: Boolean = false,
)

@Serializable
data class OwnReviewLimitsEntry(
    val editsPerDay: Int,
    val editsLeft: Int,
    val editAvailableAtMillis: Long? = null,
    val createBlockReason: String? = null,
    val createAvailableAtMillis: Long? = null,
    val recreateCooldownHours: Int = 24,
)

internal fun OwnReviewSnapshotResponse.toDocument(receivedAt: Instant) = OwnReviewDocument(
    teacherId = teacherId,
    review = review?.let { review ->
        OwnReviewEntry(
            id = review.id,
            teacherId = review.teacherId,
            text = review.text,
            stars = review.stars ?: 0,
            isAnonymous = review.isAnonymous,
            author = review.author?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (review.isAnonymous) ANONYMOUS_LABEL else STUDENT_LABEL,
            createdOn = parseServerTimestamp(review.createdAt)?.atZone(UniversityZone)?.toLocalDate()?.toString(),
            isEdited = review.editedAt != null,
        )
    },
    limits = OwnReviewLimitsEntry(
        editsPerDay = limits.editsPerDay,
        editsLeft = limits.editsLeft,
        editAvailableAtMillis = limits.editAvailableInSeconds?.let { receivedAt.plusSeconds(it).toEpochMilli() },
        createBlockReason = limits.createBlockedReason,
        createAvailableAtMillis = limits.createAvailableInSeconds?.let { receivedAt.plusSeconds(it).toEpochMilli() },
        recreateCooldownHours = limits.recreateCooldownHours,
    ),
)

internal fun OwnReviewDocument.toDomain() = OwnReviewSnapshot(
    teacherId = teacherId,
    review = review?.let {
        OwnTeacherReview(
            id = it.id,
            teacherId = it.teacherId,
            content = ReviewContent(text = it.text, rating = it.stars.coerceIn(0, 5), isAnonymous = it.isAnonymous),
            authorName = it.author,
            createdOn = it.createdOn?.let { day -> runCatching { LocalDate.parse(day) }.getOrNull() },
            isEdited = it.isEdited,
        )
    },
    limits = ReviewLimits(
        editsPerDay = limits.editsPerDay,
        editsLeft = limits.editsLeft,
        editAvailableAt = limits.editAvailableAtMillis?.let(Instant::ofEpochMilli),
        createBlock = limits.createAvailableAtMillis?.let { millis ->
            CreateBlock(
                reason = if (limits.createBlockReason == CREATE_LIMIT) {
                    CreateBlockReason.DAILY_LIMIT
                } else {
                    CreateBlockReason.RECENTLY_DELETED
                },
                availableAt = Instant.ofEpochMilli(millis),
            )
        },
        recreateCooldownHours = limits.recreateCooldownHours,
    ),
)

internal fun ApiException.toReviewRefusal(receivedAt: Instant): ReviewRefusal {
    val detail = detail
    if (code != null && detail != null) {
        val availableAt = detail.long("retryAfterSeconds")?.let(receivedAt::plusSeconds)
        val limit = detail.int("limit")
        when (code) {
            "already_reviewed" -> return ReviewRefusal.AlreadyReviewed(detail.int("reviewId"))
            "edit_limit" -> return ReviewRefusal.EditLimit(limit, availableAt)
            CREATE_LIMIT -> return ReviewRefusal.CreateLimit(limit, availableAt)
            "recreate_cooldown" -> return ReviewRefusal.RecentlyDeleted(availableAt)
            "review_not_found" -> return ReviewRefusal.NotFound
            "not_review_author" -> return ReviewRefusal.NotAuthor
        }
        serverMessage?.takeIf { it.isNotBlank() }?.let { return ReviewRefusal.Refused(it) }
    }
    return when (statusCode) {
        UNAUTHORIZED -> ReviewRefusal.SignInRequired
        NOT_FOUND -> ReviewRefusal.NotFound
        else -> ReviewRefusal.Unavailable
    }
}

private fun JsonObject.int(name: String): Int? = runCatching { get(name)?.jsonPrimitive?.intOrNull }.getOrNull()

private fun JsonObject.long(name: String): Long? = runCatching { get(name)?.jsonPrimitive?.longOrNull }.getOrNull()

interface OwnReviewRemoteDataSource {
    suspend fun snapshot(teacherId: Int): OwnReviewDocument
    suspend fun create(teacherId: Int, content: ReviewContent): OwnReviewDocument
    suspend fun update(reviewId: Int, content: ReviewContent): OwnReviewDocument
    suspend fun delete(reviewId: Int): OwnReviewDocument
}

@Singleton
class RetrofitOwnReviewRemoteDataSource @Inject constructor(
    private val api: OwnReviewApi,
    private val clock: AppClock,
) : OwnReviewRemoteDataSource {
    override suspend fun snapshot(teacherId: Int) = call { api.mine(teacherId) }

    override suspend fun create(teacherId: Int, content: ReviewContent) = call {
        api.create(
            CreateOwnReviewRequest(
                teacherId = teacherId,
                text = content.text,
                stars = content.rating,
                isAnonymous = content.isAnonymous,
            ),
        )
    }

    override suspend fun update(reviewId: Int, content: ReviewContent) = call {
        api.update(
            reviewId,
            OwnReviewContentRequest(text = content.text, stars = content.rating, isAnonymous = content.isAnonymous),
        )
    }

    override suspend fun delete(reviewId: Int) = call { api.delete(reviewId) }

    private suspend fun call(request: suspend () -> OwnReviewSnapshotResponse): OwnReviewDocument {
        val response = try {
            request()
        } catch (error: ApiException) {
            if (error.isShownAsRateLimitAlert) throw error
            throw ReviewRefusedException(error.toReviewRefusal(clock.instant()))
        }
        return response.toDocument(clock.instant())
    }
}

@Singleton
class MockOwnReviews @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : OwnReviewRemoteDataSource {
    private class Stored(val id: Int, val content: ReviewContent, val createdOn: LocalDate, val isEdited: Boolean)

    private val lock = Any()
    private val reviews = mutableMapOf<Int, Stored>()
    private val edits = mutableMapOf<Int, List<Instant>>()
    private val deletions = mutableMapOf<Int, Instant>()
    private var creates = emptyList<Instant>()

    private var nextId = 900_000_000

    override suspend fun snapshot(teacherId: Int): OwnReviewDocument {
        university.simulateNetworkLatency()
        val author = university.catalog().demoStudent
        return synchronized(lock) { document(teacherId, clock.instant(), author) }
    }

    override suspend fun create(teacherId: Int, content: ReviewContent): OwnReviewDocument {
        university.simulateNetworkLatency()
        val author = university.catalog().demoStudent
        return synchronized(lock) {
            val now = clock.instant()
            reviews[teacherId]?.let { refuse(ReviewRefusal.AlreadyReviewed(it.id)) }
            val limits = limits(teacherId, now, hasReview = false)
            limits.createAvailableAtMillis?.let { millis ->
                val at = Instant.ofEpochMilli(millis)
                refuse(
                    if (limits.createBlockReason == CREATE_LIMIT) {
                        ReviewRefusal.CreateLimit(CREATES_PER_DAY, at)
                    } else {
                        ReviewRefusal.RecentlyDeleted(at)
                    },
                )
            }
            val clean = validated(content)
            reviews[teacherId] = Stored(++nextId, clean, clock.today(), isEdited = false)
            creates = creates + now
            document(teacherId, now, author)
        }
    }

    override suspend fun update(reviewId: Int, content: ReviewContent): OwnReviewDocument {
        university.simulateNetworkLatency()
        val author = university.catalog().demoStudent
        return synchronized(lock) {
            val now = clock.instant()
            val (teacherId, stored) = reviews.entries.firstOrNull { it.value.id == reviewId }
                ?.let { it.key to it.value }
                ?: refuse(ReviewRefusal.NotFound)
            val clean = validated(content)
            if (clean == stored.content) return@synchronized document(teacherId, now, author)

            val recent = recentEdits(teacherId, now)
            if (recent.size >= EDITS_PER_DAY) {
                refuse(ReviewRefusal.EditLimit(EDITS_PER_DAY, recent[recent.size - EDITS_PER_DAY].plus(DAY)))
            }
            edits[teacherId] = recent + now
            reviews[teacherId] = Stored(stored.id, clean, stored.createdOn, isEdited = true)
            document(teacherId, now, author)
        }
    }

    override suspend fun delete(reviewId: Int): OwnReviewDocument {
        university.simulateNetworkLatency()
        val author = university.catalog().demoStudent
        return synchronized(lock) {
            val now = clock.instant()
            val teacherId = reviews.entries.firstOrNull { it.value.id == reviewId }?.key
                ?: refuse(ReviewRefusal.NotFound)
            reviews.remove(teacherId)
            deletions[teacherId] = now
            document(teacherId, now, author)
        }
    }

    suspend fun reviewAsListed(teacherId: Int): TeacherReviewDto? {
        val author = university.catalog().demoStudent
        val stored = synchronized(lock) { reviews[teacherId] } ?: return null
        return TeacherReviewDto(
            id = stored.id,
            author = authorLabel(stored.content, author),
            stars = stored.content.rating,
            date = stored.createdOn.toString(),
            text = stored.content.text,
            isEdited = stored.isEdited,
        )
    }

    private fun validated(content: ReviewContent): ReviewContent {
        val clean = content.normalized()
        if (clean.text.isEmpty()) refuse(ReviewRefusal.Refused("Напишите текст отзыва."))
        if (clean.rating !in 1..5) refuse(ReviewRefusal.Refused("Оценка — от 1 до 5 звёзд."))
        return clean
    }

    private fun recentEdits(teacherId: Int, now: Instant): List<Instant> =
        edits[teacherId].orEmpty().filter { it.plus(DAY).isAfter(now) }.sorted()

    private fun limits(teacherId: Int, now: Instant, hasReview: Boolean): OwnReviewLimitsEntry {
        val recent = recentEdits(teacherId, now)
        val editsLeft = (EDITS_PER_DAY - recent.size).coerceAtLeast(0)
        val editAvailableAt = if (editsLeft == 0) recent[recent.size - EDITS_PER_DAY].plus(DAY) else null

        val recentCreates = creates.filter { it.plus(DAY).isAfter(now) }.sorted()
        val blocks = listOfNotNull(
            deletions[teacherId]?.plus(COOLDOWN)?.takeIf { it.isAfter(now) }?.let { RECREATE_COOLDOWN to it },
            recentCreates.takeIf { it.size >= CREATES_PER_DAY }
                ?.let { CREATE_LIMIT to it[it.size - CREATES_PER_DAY].plus(DAY) },
        )
        val block = if (hasReview) null else blocks.maxByOrNull { it.second }

        return OwnReviewLimitsEntry(
            editsPerDay = EDITS_PER_DAY,
            editsLeft = editsLeft,
            editAvailableAtMillis = editAvailableAt?.toEpochMilli(),
            createBlockReason = block?.first,
            createAvailableAtMillis = block?.second?.toEpochMilli(),
            recreateCooldownHours = COOLDOWN.toHours().toInt(),
        )
    }

    private fun document(teacherId: Int, now: Instant, author: String): OwnReviewDocument {
        val stored = reviews[teacherId]
        return OwnReviewDocument(
            teacherId = teacherId,
            review = stored?.let {
                OwnReviewEntry(
                    id = it.id,
                    teacherId = teacherId,
                    text = it.content.text,
                    stars = it.content.rating,
                    isAnonymous = it.content.isAnonymous,
                    author = authorLabel(it.content, author),
                    createdOn = it.createdOn.toString(),
                    isEdited = it.isEdited,
                )
            },
            limits = limits(teacherId, now, hasReview = stored != null),
        )
    }

    private fun authorLabel(content: ReviewContent, author: String) =
        if (content.isAnonymous) ANONYMOUS_LABEL else author.ifBlank { STUDENT_LABEL }

    private fun refuse(refusal: ReviewRefusal): Nothing = throw ReviewRefusedException(refusal)

    private companion object {
        const val EDITS_PER_DAY = 3
        const val CREATES_PER_DAY = 5
        const val RECREATE_COOLDOWN = "recreate_cooldown"
        val DAY: java.time.Duration = java.time.Duration.ofHours(24)
        val COOLDOWN: java.time.Duration = java.time.Duration.ofHours(24)
    }
}

private const val CREATE_LIMIT = "create_limit"
private const val ANONYMOUS_LABEL = "Анонимно"
private const val STUDENT_LABEL = "Студент"
private const val UNAUTHORIZED = 401
private const val NOT_FOUND = 404
