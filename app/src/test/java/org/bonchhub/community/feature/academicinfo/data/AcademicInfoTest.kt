package org.bonchhub.community.feature.academicinfo.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.academicinfo.domain.AcademicEntry
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.academicinfo.domain.academicValuesOf
import org.bonchhub.community.testing.FakeCachedDocumentDao
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AcademicInfoTest {
    private val captured = wirePayload(AcademicInfoDto.serializer(), "academic_info.json")
    private val info = captured.toDomain()

    @Test
    fun `values are trimmed and keys this build cannot name are dropped`() {
        assertEquals(
            mapOf(
                AcademicField.GROUP to "ИКПИ-21",
                AcademicField.COURSE to "3",
                AcademicField.FACULTY to "Инфокоммуникационных сетей и систем",
            ),
            info.values,
        )
    }

    @Test
    fun `a blank or null value is no value`() {
        assertEquals(
            mapOf(AcademicField.COURSE to "2"),
            academicValuesOf(mapOf("group" to "   ", "faculty" to null, "course" to "2")),
        )
    }

    @Test
    fun `what others see is switched on and known, in display order`() {
        assertEquals(setOf(AcademicField.GROUP, AcademicField.COURSE), info.visibleFields)
        assertEquals(
            listOf(AcademicEntry(AcademicField.GROUP, "ИКПИ-21"), AcademicEntry(AcademicField.COURSE, "3")),
            info.publicEntries,
        )
    }

    @Test
    fun `a field switched on that the cabinet does not have shows nothing and reads as off`() {
        val noGroup = AcademicInfoDto(values = mapOf("course" to "1"), visible = listOf("group", "course")).toDomain()

        assertEquals(listOf(AcademicEntry(AcademicField.COURSE, "1")), noGroup.publicEntries)
        assertFalse(noGroup.isVisible(AcademicField.GROUP))
        assertTrue(noGroup.isVisible(AcademicField.COURSE))
    }

    @Test
    fun `the cabinet's time is read, and its absence means never read yet`() {
        assertEquals(Instant.parse("2026-09-01T10:00:00Z"), info.syncedAt)
        assertNull(wireJson.decodeFromString(AcademicInfoDto.serializer(), "{}").toDomain().syncedAt)
    }

    @Test
    fun `the write is the whole set in display order, never a difference`() {
        val body = wireJson.encodeToString(
            UpdateAcademicVisibilityRequest.serializer(),
            UpdateAcademicVisibilityRequest(setOf(AcademicField.FACULTY, AcademicField.GROUP).toWire()),
        )
        assertEquals("""{"visible":["group","faculty"]}""", body)
    }

    @Test
    fun `switching a field on sends the whole set and keeps what a newer client switched on`() = runTest(dispatcher) {
        repository.section.refresh(USER)

        repository.setVisible(USER, AcademicField.FACULTY, visible = true)

        assertEquals(listOf("group", "course", "faculty", "specialty"), remote.sent.single())
        assertEquals(
            setOf(AcademicField.GROUP, AcademicField.COURSE, AcademicField.FACULTY),
            repository.section.observe(USER).first()?.visibleFields,
        )
    }

    @Test
    fun `switching a field off removes it alone`() = runTest(dispatcher) {
        repository.section.refresh(USER)

        repository.setVisible(USER, AcademicField.GROUP, visible = false)

        assertEquals(listOf("course", "specialty"), remote.sent.single())
    }

    @Test
    fun `a field the cabinet does not have cannot be switched on`() = runTest(dispatcher) {
        remote.document = AcademicInfoDto(values = mapOf("course" to "1"), visible = emptyList())
        repository.section.refresh(USER)

        repository.setVisible(USER, AcademicField.GROUP, visible = true)

        assertTrue(remote.sent.isEmpty())
        assertFalse(repository.section.observe(USER).first()!!.isVisible(AcademicField.GROUP))
    }

    @Test
    fun `a refused switch goes back to what the server holds`() = runTest(dispatcher) {
        repository.section.refresh(USER)
        remote.refuse = true

        try {
            repository.setVisible(USER, AcademicField.FACULTY, visible = true)
            fail("the refusal should reach the page")
        } catch (_: IOException) {
        }

        assertEquals(
            setOf(AcademicField.GROUP, AcademicField.COURSE),
            repository.section.observe(USER).first()?.visibleFields,
        )
    }

    private val dispatcher = StandardTestDispatcher()
    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-10-13T09:00:00Z")
    }
    private val remote = FakeRemote(captured)
    private val repository = AcademicInfoRepository(remote, DocumentCache(FakeCachedDocumentDao(), clock, dispatcher))

    private class FakeRemote(var document: AcademicInfoDto) : AcademicInfoRemoteDataSource {
        val sent = mutableListOf<List<String>>()
        var refuse = false

        override suspend fun fetch(): AcademicInfoDto = document

        override suspend fun setVisible(visible: List<String>): AcademicInfoDto {
            sent += visible
            if (refuse) throw IOException("offline")
            document = document.copy(visible = visible)
            return document
        }
    }

    private companion object {
        const val USER = "u1"
    }
}
