package org.bonchhub.community.feature.studyplan.data

import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class StudyPlanWireMappingTest {
    private val plan = wirePayload(StudyPlanDto.serializer(), "study_plan.json").toDomain()

    @Test
    fun `a plan the server holds for the group is the group's`() {
        assertTrue(plan.isGroupWide)
    }

    @Test
    fun `a plan read from this student's own cabinet is not the group's`() {
        val personal = wireJson.decodeFromString(
            StudyPlanDto.serializer(),
            """{"group_id": null, "is_cached": false, "updated_at": null, "semesters": []}""",
        ).toDomain()

        assertFalse(personal.isGroupWide)
        assertNull(personal.updatedAt)
    }

    @Test
    fun `the timestamp is read as Moscow wall clock, not as UTC`() {
        assertEquals(Instant.parse("2026-08-13T18:16:04.481903Z"), plan.updatedAt)
    }

    @Test
    fun `a timestamp carrying an offset is believed over the assumption`() {
        val withOffset = wireJson.decodeFromString(
            StudyPlanDto.serializer(),
            """{"group_id": 1, "updated_at": "2026-08-13T21:16:04+05:00", "semesters": []}""",
        ).toDomain()

        assertEquals(Instant.parse("2026-08-13T16:16:04Z"), withOffset.updatedAt)
    }

    @Test
    fun `an unparseable timestamp is no timestamp rather than a broken plan`() {
        val malformed = wireJson.decodeFromString(
            StudyPlanDto.serializer(),
            """{"group_id": 1, "updated_at": "позавчера", "semesters": []}""",
        ).toDomain()

        assertNull(malformed.updatedAt)
    }

    @Test
    fun `the five booleans become badges in a fixed order`() {
        val subjects = plan.semesters[1].subjects

        assertEquals(
            listOf(ControlForm.EXAM, ControlForm.COURSE_PROJECT),
            subjects.first().controls,
        )
        assertEquals(
            listOf(ControlForm.CREDIT, ControlForm.COURSE_WORK),
            subjects[1].controls,
        )
    }

    @Test
    fun `a graded credit is not folded into a plain one`() {
        val history = plan.semesters.first().subjects.first()

        assertEquals(listOf(ControlForm.GRADED_CREDIT), history.controls)
    }

    @Test
    fun `a discipline with no form of assessment gets no badge instead of a guess`() {
        assertEquals(emptyList<ControlForm>(), plan.semesters.first().subjects[3].controls)
    }

    @Test
    fun `an absent hours figure is absent rather than zero`() {
        assertNull(plan.semesters.first().subjects[2].hoursAudit)
        assertEquals(72, plan.semesters.first().subjects[2].hoursTotal)
    }

    @Test
    fun `semesters are numbered through the degree, not within the course`() {
        assertEquals(listOf("1_1", "2_3"), plan.semesters.map { it.id })
        assertEquals(3, plan.semesters[1].semester)
    }
}
