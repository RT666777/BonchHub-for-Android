package org.bonchhub.community.feature.teachertags.data

import org.bonchhub.community.core.database.cache.CachedDocumentDao
import org.bonchhub.community.core.database.cache.CachedDocumentEntity
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.teachertags.domain.TeacherTag
import org.bonchhub.community.feature.teachertags.domain.TeacherTagCategory
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimits
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusal
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusedException
import org.bonchhub.community.feature.teachertags.domain.TeacherTagReportReason
import org.bonchhub.community.feature.teachertags.domain.TeacherTagSelection
import org.bonchhub.community.feature.teachertags.domain.TeacherTagVote
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class TeacherTagsRepositoryTest {
    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-09-24T09:00:00Z")
    }

    private val fixture = wirePayload(TeacherTagsDocument.serializer(), "teacher_tags_snapshot.json")

    @Test
    fun `a vote is sent as the whole set, with the votes this build does not draw`() = runTest {
        val remote = FakeRemote(fixture)
        val repository = repository(remote)
        repository.refresh(TEACHER, USER)

        repository.setVote(USER, TEACHER, "assignments.checks_homework", TeacherTagVote.AGREE)

        assertEquals(
            mapOf(
                "attendance.in_person" to TeacherTagVote.AGREE,
                "attendance.no_check" to TeacherTagVote.DISAGREE,
                "assignments.checks_homework" to TeacherTagVote.AGREE,
                "punctuality.on_time" to TeacherTagVote.AGREE,
                "custom.57" to TeacherTagVote.AGREE,
            ),
            remote.lastVotes,
        )
    }

    @Test
    fun `a refused vote goes back to what the server holds`() = runTest {
        val remote = FakeRemote(fixture, onWrite = {
            throw TeacherTagRefusedException(TeacherTagRefusal.LimitReached(TeacherTagLimitReached.Agree(6)))
        })
        val repository = repository(remote)
        repository.refresh(TEACHER, USER)
        val before = repository.peek(TEACHER, USER)

        try {
            repository.setVote(USER, TEACHER, "assignments.checks_homework", TeacherTagVote.AGREE)
            fail("the server refused")
        } catch (refused: TeacherTagRefusedException) {
            assertEquals(TeacherTagRefusal.LimitReached(TeacherTagLimitReached.Agree(6)), refused.refusal)
        }

        assertEquals(before, repository.peek(TEACHER, USER))
        assertEquals(2, remote.reads)
    }

    @Test
    fun `a reported tag is gone for the reporter whatever the answer says`() = runTest {
        val remote = FakeRemote(fixture)
        val repository = repository(remote)
        repository.refresh(TEACHER, USER)

        repository.report(USER, TEACHER, "custom.41", TeacherTagReportReason.OFFENSIVE)

        assertEquals("custom.41", remote.lastReport)
        assertNull(repository.peek(TEACHER, USER)?.entry("custom.41"))
    }

    @Test
    fun `the picker's choice is cached as the server answered it`() = runTest {
        val answered = fixture.copy(tags = fixture.tags.map { if (it.id == "attendance.roll_call") it.copy(agreeCount = 1, myVote = "agree") else it })
        val remote = FakeRemote(fixture, answer = answered)
        val repository = repository(remote)
        repository.refresh(TEACHER, USER)
        val selection = TeacherTagSelection(
            tags = listOf(
                tag("attendance.in_person"),
                tag("attendance.roll_call"),
                tag("attendance.no_check"),
            ),
            limits = TeacherTagLimits.Standard,
            authoredIds = emptySet(),
            initialSelection = setOf("attendance.in_person"),
            selection = setOf("attendance.in_person", "attendance.roll_call"),
        )

        repository.commitSelection(USER, TEACHER, selection)

        assertEquals(TeacherTagVote.AGREE, remote.lastVotes?.get("attendance.roll_call"))
        assertEquals(TeacherTagVote.AGREE, remote.lastVotes?.get("custom.57"))
        assertEquals(1, repository.peek(TEACHER, USER)?.entry("attendance.roll_call")?.agreeCount)
    }

    @Test
    fun `a signed-out read and a signed-in one are cached apart`() = runTest {
        val remote = FakeRemote(fixture)
        val repository = repository(remote)

        repository.refresh(TEACHER, viewer = null)

        assertNull(repository.peek(TEACHER, USER))
        assertEquals(listOf<String?>(null), remote.viewers)
    }

    private fun tag(id: String) = TeacherTag(id, id, TeacherTagCategory.ATTENDANCE, isPendingReview = false)

    private fun kotlinx.coroutines.test.TestScope.repository(remote: TeacherTagsRemoteDataSource) =
        TeacherTagsRepository(remote, DocumentCache(FakeDao(), clock, StandardTestDispatcher(testScheduler)))

    private class FakeRemote(
        private val document: TeacherTagsDocument,
        private val answer: TeacherTagsDocument = document,
        private val onWrite: () -> Unit = {},
    ) : TeacherTagsRemoteDataSource {
        var reads = 0
        val viewers = mutableListOf<String?>()
        var lastVotes: Map<String, TeacherTagVote>? = null
        var lastReport: String? = null

        override suspend fun snapshot(teacherId: Int, viewer: String?): TeacherTagsDocument {
            reads++
            viewers += viewer
            return document
        }

        override suspend fun replaceVotes(
            teacherId: Int,
            viewer: String,
            votes: Map<String, TeacherTagVote>,
            newCustomTitles: List<String>,
        ): TeacherTagsDocument {
            onWrite()
            lastVotes = votes
            return answer
        }

        override suspend fun report(
            teacherId: Int,
            viewer: String,
            tagId: String,
            reason: TeacherTagReportReason,
        ): TeacherTagsDocument {
            onWrite()
            lastReport = tagId
            return answer.without(tagId)
        }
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
    }
}
