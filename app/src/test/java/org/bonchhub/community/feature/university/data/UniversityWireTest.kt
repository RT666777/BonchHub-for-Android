package org.bonchhub.community.feature.university.data

import org.bonchhub.community.feature.university.domain.AutomarkRule
import org.bonchhub.community.feature.university.domain.SubjectSelection
import org.bonchhub.community.feature.university.domain.selectionFor
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversityWireTest {
    private val config = wirePayload(AutomarkStatusDto.serializer(), "automark_status.json").toDomain()

    @Test
    fun `a bare string is a rule for the whole subject`() {
        assertEquals(
            SubjectSelection.EveryLesson,
            config.rules.selectionFor("Основы российской государственности"),
        )
    }

    @Test
    fun `an object with a type is a rule for that kind of lesson only`() {
        assertEquals(
            setOf("Лекция", "Практическое занятие"),
            config.rules.selectionFor("Высшая математика").types,
        )
    }

    @Test
    fun `an explicit null type is the whole subject, not a kind called null`() {
        assertEquals(SubjectSelection.EveryLesson, config.rules.selectionFor("Физика"))
    }

    @Test
    fun `the switch is on for anything but zero`() {
        assertTrue(config.isEnabled)

        val off = wireJson.decodeFromString(
            AutomarkStatusDto.serializer(),
            """{"automark": 0, "subjects": []}""",
        ).toDomain()

        assertFalse(off.isEnabled)
        assertEquals(emptyList<AutomarkRule>(), off.rules)
    }

    @Test
    fun `a student the cabinet has no row for is switched off rather than broken`() {
        val missing = wireJson.decodeFromString(AutomarkStatusDto.serializer(), "{}").toDomain()

        assertFalse(missing.isEnabled)
        assertEquals(emptyList<AutomarkRule>(), missing.rules)
    }

    @Test
    fun `rules go out as objects, whichever shape they came in as`() {
        val encoded = wireJson.encodeToString(
            UpdateAutomarkSubjectsRequest.serializer(),
            UpdateAutomarkSubjectsRequest(
                userId = "00000000000000000000000000000001",
                subjects = listOf(
                    AutomarkRuleDto("Физика"),
                    AutomarkRuleDto("Высшая математика", "Лекция"),
                ),
            ),
        )

        assertEquals(
            """{"user_id":"00000000000000000000000000000001","subjects":""" +
                """[{"subject":"Физика"},{"subject":"Высшая математика","type":"Лекция"}]}""",
            encoded,
        )
    }

    @Test
    fun `the readers spell the student userId and the writers spell it user_id`() {
        val read = wireJson.encodeToString(
            AutomarkStatusRequest.serializer(),
            AutomarkStatusRequest("u1"),
        )
        val write = wireJson.encodeToString(
            UpdateAutomarkRequest.serializer(),
            UpdateAutomarkRequest(userId = "u1", automark = true),
        )

        assertEquals("""{"userId":"u1"}""", read)
        assertEquals("""{"user_id":"u1","automark":true}""", write)
    }

    @Test
    fun `the catalog arrives with the university's own wording for a kind of lesson`() {
        val catalog = wirePayload(
            CabinetSubjectsDto.serializer(),
            "attendance_subjects.json",
        ).toDomain()

        assertEquals(
            listOf("Лабораторная работа", "Лекция", "Практическое занятие"),
            catalog.first().types,
        )
    }

    @Test
    fun `a discipline the cached weeks have not shown carries no kinds rather than being dropped`() {
        val catalog = wirePayload(
            CabinetSubjectsDto.serializer(),
            "attendance_subjects.json",
        ).toDomain()

        val listed = catalog.single { it.name == "Основы российской государственности" }
        assertEquals(emptyList<String>(), listed.types)
    }

    @Test
    fun `an empty catalog is a catalog and not a failure`() {
        val empty = wireJson.decodeFromString(CabinetSubjectsDto.serializer(), "{}").toDomain()

        assertEquals(emptyList<Any>(), empty)
    }

    @Test
    fun `a course the cabinet has not published is absent rather than zero`() {
        val progress = wireJson.decodeFromString(
            StudyProgressDto.serializer(),
            """{"course": null, "semester": null}""",
        ).toDomain()

        assertEquals(null, progress.course)
        assertEquals(null, progress.semester)
    }
}
