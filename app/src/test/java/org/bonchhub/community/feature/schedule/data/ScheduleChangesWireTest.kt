package org.bonchhub.community.feature.schedule.data

import org.bonchhub.community.feature.schedule.data.remote.ScheduleChangeResponse
import org.bonchhub.community.feature.schedule.data.remote.ScheduleChangesDto
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeKind
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduleChangesWireTest {
    private val changes = ScheduleChangesDto(
        changes = wirePayload(
            ListSerializer(ScheduleChangeResponse.serializer()),
            "schedule_changes.json",
        ),
    ).toDomain()

    @Test
    fun `the day is the week's Monday plus a zero-based index`() {
        val tuesday = changes.single { it.kind == ScheduleChangeKind.REPLACED && it.pairNumber == "2" }

        assertEquals(LocalDate.of(2026, 3, 3), tuesday.date)
    }

    @Test
    fun `a departure and an arrival in one slot are one substitution`() {
        val replaced = changes.single { it.pairNumber == "2" && it.date == LocalDate.of(2026, 3, 3) }

        assertEquals(ScheduleChangeKind.REPLACED, replaced.kind)
        assertEquals("Иванов И.И.", replaced.before?.teacher)
        assertEquals("Петрова А.С.", replaced.after?.teacher)
        assertEquals(1, changes.count { it.date == LocalDate.of(2026, 3, 3) })
    }

    @Test
    fun `two departures from one slot stay two changes`() {
        val lab = changes.filter { it.date == LocalDate.of(2026, 2, 25) }

        assertEquals(2, lab.size)
        assertTrue(lab.all { it.kind == ScheduleChangeKind.REMOVED })
        assertEquals(setOf("Ковалёв Д.М.", "Зайцева М.В."), lab.mapNotNull { it.before?.teacher }.toSet())
    }

    @Test
    fun `a lone removal and a lone addition keep their own kind`() {
        val removed = changes.single { it.date == LocalDate.of(2026, 3, 5) }
        val added = changes.single { it.date == LocalDate.of(2026, 3, 6) }

        assertEquals(ScheduleChangeKind.REMOVED, removed.kind)
        assertNull(removed.after)
        assertEquals(ScheduleChangeKind.ADDED, added.kind)
        assertNull(added.before)
        assertEquals("Философия", added.subject)
    }

    @Test
    fun `modified is the same card as a reconstructed substitution`() {
        val modified = changes.single { it.date == LocalDate.of(2026, 2, 23) }

        assertEquals(ScheduleChangeKind.REPLACED, modified.kind)
        assertEquals(LessonType.LECTURE, modified.before?.type)
        assertEquals(LessonType.PRACTICE, modified.after?.type)
    }

    @Test
    fun `a change type this build does not know is shown rather than dropped`() {
        val unknown = changes.single { it.kind == ScheduleChangeKind.OTHER }

        assertEquals("Сети связи", unknown.subject)
        assertEquals("Лекция", unknown.before?.rawType)
        assertEquals("Зачет с оценкой", unknown.after?.rawType)
        assertEquals(LessonType.GRADED_CREDIT, unknown.after?.type)
    }

    @Test
    fun `a room is said the way the timetable says it`() {
        val replaced = changes.single { it.date == LocalDate.of(2026, 3, 3) }

        assertEquals("501/2", replaced.before?.room)
        assertEquals("305/2", replaced.after?.room)
    }

    @Test
    fun `a row with no week is kept, undated`() {
        val undated = changes.single { it.date == null }

        assertEquals("Консультация перед экзаменом", undated.subject)
    }

    @Test
    fun `the detection time is a Moscow wall clock`() {
        val detected = changes.single { it.date == LocalDate.of(2026, 3, 5) }.detectedAt

        assertNotNull(detected)
        assertEquals(
            LocalDateTime.of(2026, 3, 1, 14, 20, 33)
                .atZone(ZoneId.of("Europe/Moscow"))
                .toInstant(),
            detected,
        )
    }

    @Test
    fun `a week stated as the day the student was browsing still lands on the right day`() {
        val browsed = changes.single { it.subject == "Материаловедение" }

        assertEquals(LocalDate.of(2026, 3, 7), browsed.date)
    }

    @Test
    fun `the whole response survives a field this build does not declare`() {
        assertEquals(9, changes.size)
    }
}
