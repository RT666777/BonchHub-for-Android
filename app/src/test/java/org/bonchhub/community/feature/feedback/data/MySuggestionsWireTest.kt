package org.bonchhub.community.feature.feedback.data

import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.feedback.domain.SuggestionStatus
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class MySuggestionsWireTest {
    private val suggestions = wireJson
        .decodeFromString(ListSerializer(MySuggestionDto.serializer()), wireFixture("my_suggestions.json"))
        .toDomain()

    @Test
    fun `a refused suggestion keeps the ground it covered`() {
        val refused = suggestions.first()

        assertEquals(SuggestionStatus.REJECTED, refused.status)
        assertEquals(SuggestionStatus.ACCEPTED.pipelineIndex, refused.reachedPipelineIndex)
    }

    @Test
    fun `the reason an administrator typed is what the student is shown`() {
        val events = suggestions.first().events

        assertEquals(3, events.size)
        assertTrue(events.last().comment!!.startsWith("Виджет не может"))
        assertNull(events.first().comment)
    }

    @Test
    fun `a screen recording comes with its length, and an older answer without videos has none`() {
        val video = suggestions.first().videos.single()

        assertEquals(305L, video.id)
        assertEquals(14_200L, video.durationMs)
        assertTrue(suggestions[1].videos.isEmpty())
    }

    @Test
    fun `timestamps are read as the Moscow wall clock the server writes`() {
        val expected = LocalDateTime.of(2026, 3, 2, 9, 14, 51).atZone(UniversityZone).toInstant()

        assertEquals(expected, suggestions.first().createdAt)
    }

    @Test
    fun `a stage this build does not know is shown rather than dropped`() {
        val unknown = suggestions[1]

        assertNull(unknown.status)
        assertEquals("escalated", unknown.rawStatus)
        assertEquals(0, unknown.reachedPipelineIndex)
    }

    @Test
    fun `attachments arrive as server paths rather than as addresses`() {
        assertEquals(listOf("media/suggest_improvments/7c1f0a93b2e64d18.jpg"), suggestions[0].imagePaths)
        assertEquals(emptyList<String>(), suggestions[1].imagePaths)
    }
}
