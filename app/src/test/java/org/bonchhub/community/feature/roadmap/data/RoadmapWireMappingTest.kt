package org.bonchhub.community.feature.roadmap.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.roadmap.domain.RoadmapStage
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic
import org.bonchhub.community.testing.FakeCachedDocumentDao
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.Headers.Companion.headersOf
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.Response
import java.time.Instant

class RoadmapWireMappingTest {
    private val api = FakeApi()
    private val remote = RetrofitRoadmapRemoteDataSource(api, wireJson)

    @Test
    fun `the captured document reads whole, in the order it is shown`() = runTest {
        val fetched = remote.fetch(etag = null) as RoadmapFetch.Updated
        val roadmap = fetched.document.toDomain()

        assertEquals("\"roadmap-1-2\"", fetched.etag)
        assertEquals(2, roadmap.revision)
        assertEquals(listOf("v1-9", "v1-8", "v1-7", "v1-6", "v1-5"), roadmap.milestones.map { it.id })

        val current = roadmap.milestones.first()
        assertEquals(RoadmapStage.IN_PROGRESS, current.stage)
        assertEquals(70, current.progressPercent)
        assertEquals("Когда нибудь", current.date)
        assertEquals("bonchhub://menu/tasks", current.items.first().link)
        assertEquals(RoadmapTopic.SCHEDULE, current.items.first().topic)

        val released = roadmap.milestones[1]
        assertEquals(RoadmapStage.RELEASED, released.stage)
        assertNull("progress is null outside the work in hand", released.progress)
        assertNull("an explicit null link is no link", released.items[1].link)
    }

    @Test
    fun `the ETag goes back to the server and a 304 is not a failure`() = runTest {
        api.notModified = true

        assertSame(RoadmapFetch.NotModified, remote.fetch(etag = "\"roadmap-1-2\""))
        assertEquals("\"roadmap-1-2\"", api.sentEtag)
    }

    @Test
    fun `a document that does not parse is refused before it can be cached`() = runTest {
        api.body = """{"revision": 3, "milestones": [{"title": "без id"}]}"""

        try {
            remote.fetch(etag = null)
            fail("a milestone without an id must not be read")
        } catch (_: SerializationException) {
        }
    }

    @Test
    fun `a stage or topic from a newer server is read as planned and other`() {
        val roadmap = wireJson.decodeFromString(
            RoadmapDocumentDto.serializer(),
            """{"revision": 4, "milestones": [{"id": "x", "title": "Х", "stage": "paused",
                "items": [{"id": "a", "symbol": "star", "topic": "games", "title": "А"}]}]}""",
        ).toDomain()

        assertEquals(RoadmapStage.PLANNED, roadmap.milestones.single().stage)
        assertEquals(RoadmapTopic.OTHER, roadmap.milestones.single().items.single().topic)
        assertEquals("", roadmap.milestones.single().items.single().details)
    }

    @Test
    fun `drafts are dropped even if the server ever sent them`() {
        val roadmap = wireJson.decodeFromString(
            RoadmapDocumentDto.serializer(),
            """{"revision": 4, "milestones": [
                {"id": "draft", "title": "Черновик", "stage": "planned", "hidden": true, "items": []},
                {"id": "v2", "title": "Версия 2", "stage": "planned", "items": [
                    {"id": "a", "symbol": "star", "title": "Видно"},
                    {"id": "b", "symbol": "star", "title": "Скрыто", "hidden": true}]}]}""",
        ).toDomain()

        assertEquals(listOf("v2"), roadmap.milestones.map { it.id })
        assertEquals(listOf("a"), roadmap.milestones.single().items.map { it.id })
    }

    @Test
    fun `a 304 keeps the cached document and asks with its ETag`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val clock = object : AppClock {
            override fun instant(): Instant = Instant.parse("2026-10-26T09:00:00Z")
        }
        val repository = RoadmapRepository(remote, DocumentCache(FakeCachedDocumentDao(), clock, dispatcher))
        val key = repository.sharedKey

        repository.section.refresh(key)
        assertNull("the first request has nothing to compare against", api.sentEtag)

        api.notModified = true
        repository.section.refresh(key)

        assertEquals("\"roadmap-1-2\"", api.sentEtag)
        assertEquals(2, repository.section.observe(key).first()?.revision)
        assertTrue(repository.section.isFresh(key))
    }

    private class FakeApi : RoadmapApi {
        var body: String = wireFixture("roadmap.json")
        var notModified = false
        var sentEtag: String? = null

        override suspend fun roadmap(etag: String?): Response<ResponseBody> {
            sentEtag = etag
            if (notModified) {
                val raw = okhttp3.Response.Builder()
                    .request(Request.Builder().url("https://example.invalid/roadmap").build())
                    .protocol(Protocol.HTTP_1_1)
                    .code(304)
                    .message("Not Modified")
                    .build()
                return Response.error("".toResponseBody(), raw)
            }
            return Response.success(body.toResponseBody(), headersOf("ETag", "\"roadmap-1-2\""))
        }
    }
}
