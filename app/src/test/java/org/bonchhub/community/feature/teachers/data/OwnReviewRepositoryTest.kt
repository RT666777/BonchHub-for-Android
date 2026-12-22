package org.bonchhub.community.feature.teachers.data

import org.bonchhub.community.core.database.cache.CachedDocumentDao
import org.bonchhub.community.core.database.cache.CachedDocumentEntity
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.teachers.domain.ReviewContent
import org.bonchhub.community.feature.teachers.domain.ReviewRefusal
import org.bonchhub.community.feature.teachers.domain.ReviewRefusedException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.time.Instant

class OwnReviewRepositoryTest {
    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-09-19T09:00:00Z")
    }

    private val content = ReviewContent("Спокойно и по делу", 5, isAnonymous = false)

    @Test
    fun `a write is cached as the server answered it, even when the profile cannot be re-read`() = runTest {
        val own = FakeOwnReviews()
        val repository = repository(own, StandardTestDispatcher(testScheduler))

        repository.createReview(USER, TEACHER, content)

        val snapshot = repository.ownReview(TEACHER).peek(USER)
        assertEquals(REVIEW_ID, snapshot?.review?.id)
        assertEquals(2, snapshot?.limits?.editsLeft)
    }

    @Test
    fun `deleting what is already gone is not a failure`() = runTest {
        val own = FakeOwnReviews(onDelete = { throw ReviewRefusedException(ReviewRefusal.NotFound) })
        val repository = repository(own, StandardTestDispatcher(testScheduler))
        repository.createReview(USER, TEACHER, content)
        own.stored = false

        repository.deleteReview(USER, TEACHER, REVIEW_ID)

        assertNull(repository.ownReview(TEACHER).peek(USER)?.review)
    }

    @Test
    fun `a review written elsewhere is read back before the refusal is reported`() = runTest {
        val own = FakeOwnReviews(onCreate = { throw ReviewRefusedException(ReviewRefusal.AlreadyReviewed(REVIEW_ID)) })
        own.stored = true
        val repository = repository(own, StandardTestDispatcher(testScheduler))

        try {
            repository.createReview(USER, TEACHER, content)
            fail("the server refused")
        } catch (refused: ReviewRefusedException) {
            assertEquals(ReviewRefusal.AlreadyReviewed(REVIEW_ID), refused.refusal)
        }
        assertEquals(REVIEW_ID, repository.ownReview(TEACHER).peek(USER)?.review?.id)
    }

    @Test
    fun `a limit refusal leaves the cached snapshot alone`() = runTest {
        val own = FakeOwnReviews(onUpdate = { throw ReviewRefusedException(ReviewRefusal.EditLimit(3, null)) })
        val repository = repository(own, StandardTestDispatcher(testScheduler))
        repository.createReview(USER, TEACHER, content)
        val before = repository.ownReview(TEACHER).peek(USER)

        runCatching { repository.updateReview(USER, TEACHER, REVIEW_ID, content.copy(rating = 4)) }

        assertEquals(before, repository.ownReview(TEACHER).peek(USER))
        assertEquals(0, own.snapshots)
    }

    @Test
    fun `the text is sent as the server will store it`() = runTest {
        val own = FakeOwnReviews()
        val repository = repository(own, StandardTestDispatcher(testScheduler))

        repository.createReview(USER, TEACHER, content.copy(text = "  Спокойно и по делу \n"))

        assertEquals("Спокойно и по делу", own.lastContent?.text)
    }

    private fun repository(own: OwnReviewRemoteDataSource, dispatcher: kotlinx.coroutines.CoroutineDispatcher) =
        TeachersRepository(
            remote = UnreachableDirectory,
            ownReviews = own,
            cache = DocumentCache(FakeDao(), clock, dispatcher),
        )

    private inner class FakeOwnReviews(
        val onCreate: suspend () -> Unit = {},
        val onUpdate: suspend () -> Unit = {},
        val onDelete: suspend () -> Unit = {},
    ) : OwnReviewRemoteDataSource {
        var stored = false
        var snapshots = 0
        var lastContent: ReviewContent? = null

        private fun document() = OwnReviewDocument(
            teacherId = TEACHER,
            review = if (stored) {
                OwnReviewEntry(REVIEW_ID, TEACHER, "т", 5, isAnonymous = false, author = "А", createdOn = "2026-09-19")
            } else {
                null
            },
            limits = OwnReviewLimitsEntry(editsPerDay = 3, editsLeft = 2),
        )

        override suspend fun snapshot(teacherId: Int): OwnReviewDocument {
            snapshots++
            return document()
        }

        override suspend fun create(teacherId: Int, content: ReviewContent): OwnReviewDocument {
            onCreate()
            lastContent = content
            stored = true
            return document()
        }

        override suspend fun update(reviewId: Int, content: ReviewContent): OwnReviewDocument {
            onUpdate()
            lastContent = content
            return document()
        }

        override suspend fun delete(reviewId: Int): OwnReviewDocument {
            onDelete()
            stored = false
            return document()
        }
    }

    private object UnreachableDirectory : TeachersRemoteDataSource {
        override suspend fun fetchDirectory(): TeacherDirectoryDto = throw IOException("offline")
        override suspend fun fetchTeachersByName(shortName: String): TeacherDirectoryDto = throw IOException("offline")
        override suspend fun fetchDetails(teacherId: Int): TeacherDetailsDto = throw IOException("offline")
        override suspend fun fetchGroupTeachers(groupId: String): GroupTeachersDto = throw IOException("offline")
        override suspend fun fetchTeacherLessons(teacherId: Int): TeacherLessonsDto = throw IOException("offline")
    }

    private class FakeDao : CachedDocumentDao {
        private val rows = MutableStateFlow<Map<String, CachedDocumentEntity>>(emptyMap())
        override fun observe(key: String): Flow<CachedDocumentEntity?> = rows.map { it[key] }
        override suspend fun get(key: String) = rows.value[key]
        override suspend fun fetchedAt(key: String) = rows.value[key]?.fetchedAt
        override suspend fun upsert(document: CachedDocumentEntity) {
            rows.value = rows.value + (document.key to document)
        }
        override suspend fun delete(key: String) {
            rows.value = rows.value - key
        }
        override suspend fun deleteByPrefix(prefix: String) {
            rows.value = rows.value.filterKeys { !it.startsWith(prefix) }
        }
    }

    private companion object {
        const val USER = "u1"
        const val TEACHER = 1187
        const val REVIEW_ID = 4412
    }
}
