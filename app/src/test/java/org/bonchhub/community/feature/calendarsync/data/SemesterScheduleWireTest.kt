package org.bonchhub.community.feature.calendarsync.data

import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SemesterScheduleWireTest {
    private val schedule = wirePayload(SemesterScheduleDto.serializer(), "semester_schedule.json").toDomain()

    @Test
    fun `only the weeks the server collected are known`() {
        assertEquals(setOf(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 30)), schedule.weeks.keys)
        assertFalse(LocalDate.of(2026, 12, 7) in schedule.weeks)
        assertEquals(LocalDate.of(2027, 1, 31), schedule.termEnd)
    }

    @Test
    fun `a day is dated by its place in the week`() {
        val week = schedule.weeks.getValue(LocalDate.of(2026, 11, 23))
        val first = week.first()
        assertEquals(LocalDate.of(2026, 11, 23), first.date)
        assertEquals(LocalTime.of(13, 0), first.startTime)
        assertEquals(LocalTime.of(14, 35), first.endTime)
        assertEquals(LessonType.LECTURE, first.type)
        assertEquals(LocalDate.of(2026, 11, 26), week.last().date)
        assertEquals(15, week.size)
    }

    @Test
    fun `a lesson has the id a fetched week gives it, so its note is found`() {
        val first = schedule.weeks.getValue(LocalDate.of(2026, 11, 23)).first()
        assertEquals(
            "56259|2026-11-23|3|Проектирование управляющих радиотехнических систем|Лекция|Горелов И.А.|533/2",
            first.id,
        )
    }

    @Test
    fun `Sunday is dropped and subgroup rows fold into one lesson`() {
        val folded = wireJson.decodeFromString(
            SemesterScheduleDto.serializer(),
            """
            {"group_id": 7, "term": {"key": "k", "title": "t", "starts_on": "2026-09-01", "ends_on": "2027-01-31"},
             "weeks": [{"week_start": "2026-11-23", "known": true, "days": [
               [{"pair_number": "1", "time_start": "09:00", "time_end": "10:35", "subject": "Физика", "teacher": "А", "room": "101", "type": "Лабораторная работа"},
                {"pair_number": "1", "time_start": "09:00", "time_end": "10:35", "subject": "Физика", "teacher": "Б", "room": "102", "type": "Лабораторная работа"}],
               [], [], [], [], [],
               [{"pair_number": "1", "time_start": "09:00", "time_end": "10:35", "subject": "Воскресник", "teacher": "", "room": "", "type": "Лекция"}]
             ]}]}
            """.trimIndent(),
        ).toDomain()

        val week = folded.weeks.getValue(LocalDate.of(2026, 11, 23))
        assertEquals(1, week.size)
        assertEquals(listOf("А", "Б"), week.single().teachers)
        assertTrue(week.none { it.subject == "Воскресник" })
    }
}
