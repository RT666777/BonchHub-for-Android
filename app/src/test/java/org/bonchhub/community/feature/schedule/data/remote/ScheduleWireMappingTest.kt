package org.bonchhub.community.feature.schedule.data.remote

import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.schedule.data.toEntities
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class ScheduleWireMappingTest {
    private val monday = LocalDate.of(2026, 9, 7)

    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-09-07T06:00:00Z")
    }

    private var assessmentCalls = 0

    private fun dataSource(
        week: String = wireFixture("schedule_week.json"),
        faculties: String = wireFixture("faculty_groups.json"),
        exams: String? = "[]",
        session: String? = "[]",
    ) = RetrofitScheduleRemoteDataSource(
        object : ScheduleApi {
            override suspend fun schedule(request: ScheduleWeekRequest) =
                wireJson.decodeFromString<List<ScheduleDayResponse>>(week)

            override suspend fun facultyGroups() =
                wireJson.decodeFromString<List<FacultyGroupsResponse>>(faculties)

            override suspend fun exams(request: AssessmentRequest): List<AssessmentResponse> {
                assessmentCalls++
                return wireJson.decodeFromString(exams ?: throw IOException("get_exams is down"))
            }

            override suspend fun session(request: AssessmentRequest): List<AssessmentResponse> {
                assessmentCalls++
                return wireJson.decodeFromString(session ?: throw IOException("get_session is down"))
            }
        },
        clock,
    )

    private fun withAssessments(
        exams: String? = wireFixture("assessment_exams.json"),
        session: String? = wireFixture("assessment_session.json"),
    ) = dataSource(exams = exams, session = session)

    @Test
    fun `a day is dated by counting from the monday that was asked for`() = runTest {
        val days = dataSource().fetchWeek("55210", monday)

        assertEquals("2026-09-07", days.first().date)
        assertEquals("2026-09-12", days.last().date)
    }

    @Test
    fun `sunday is dropped rather than stored`() = runTest {
        val days = dataSource().fetchWeek("55210", monday)

        assertEquals(6, days.size)
        assertTrue(days.none { it.pairs.any { pair -> pair.subject.contains("не должно") } })
    }

    @Test
    fun `an empty day survives as an empty day`() = runTest {
        val days = dataSource().fetchWeek("55210", monday)

        assertEquals(emptyList<PairDto>(), days[1].pairs)
    }

    @Test
    fun `both halves of a subgroup-split lab arrive`() = runTest {
        val monday = dataSource().fetchWeek("55210", monday).first()

        val labs = monday.pairs.filter { it.subject == "Программирование" }
        assertEquals(2, labs.size)
        assertEquals(listOf("501/2", "503/2"), labs.map { it.room })
    }

    @Test
    fun `a lesson published without a time slot keeps its subject`() = runTest {
        val wednesday = dataSource().fetchWeek("55210", monday)[2]

        val consultation = wednesday.pairs.single()
        assertEquals("", consultation.timeStart)
        assertTrue(consultation.subject.startsWith("Иностранный язык"))
    }

    @Test
    fun `a time written with a dot is the same time`() = runTest {
        val thursday = dataSource().fetchWeek("55210", monday)[3]

        assertEquals("16.30", thursday.pairs.first().timeStart)

        val lessons = thursday.toEntities("55210")
        assertEquals(LocalTime.of(16, 30), lessons.first().startTime)
        assertEquals(LocalTime.of(18, 5), lessons.first().endTime)
    }

    @Test
    fun `a pair the university numbers with letters keeps its hour`() = runTest {
        val thursday = dataSource().fetchWeek("55210", monday)[3]

        val sport = thursday.toEntities("55210").single { it.pairNumber == "ФЗ" }
        assertEquals(LocalTime.of(9, 0), sport.startTime)
        assertEquals(LocalTime.of(10, 30), sport.endTime)
    }

    @Test
    fun `a lesson published without a time slot maps to no time rather than to midnight`() = runTest {
        val wednesday = dataSource().fetchWeek("55210", monday)[2]

        val consultation = wednesday.toEntities("55210").single()
        assertNull(consultation.startTime)
        assertNull(consultation.endTime)
    }

    @Test
    fun `a lesson with no teacher is still a lesson`() = runTest {
        val first = dataSource().fetchWeek("55210", monday).first().pairs.first()

        assertEquals("", first.teacher)
        assertEquals("Спортивные площадки", first.room)
        assertEquals("Практические занятия", first.type)
    }

    @Test
    fun `a numeric group id becomes the string the rest of the app uses`() = runTest {
        val faculties = dataSource().fetchFaculties()

        assertEquals(listOf("ИКСС", "ИСиТ"), faculties.map { it.name })
        assertEquals("55210", faculties.first().groups.first().id)
        assertEquals("ИКПИ-15", faculties.first().groups.first().name)
    }

    @Test
    fun `a group id that is not a number is refused instead of being asked about`() = runTest {
        val failure = runCatching { dataSource().fetchWeek("не-число", monday) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun `a missing day number falls back to the position in the list`() = runTest {
        val withoutDayNumbers = """
            [
              {"pairs": [{"subject": "Первый"}]},
              {"pairs": [{"subject": "Второй"}]}
            ]
        """.trimIndent()

        val days = dataSource(week = withoutDayNumbers).fetchWeek("55210", monday)

        assertEquals("2026-09-07", days[0].date)
        assertEquals("2026-09-08", days[1].date)
    }

    @Test
    fun `an absent field arrives as empty rather than as a broken week`() = runTest {
        val sparse = """[{"day": 1, "pairs": [{"subject": "Только предмет"}]}]"""

        val pair = dataSource(week = sparse).fetchWeek("55210", monday).single().pairs.single()

        assertEquals("Только предмет", pair.subject)
        assertEquals("", pair.room)
        assertEquals("", pair.teacher)
        assertNull(pair.pairNumber.toIntOrNull())
    }

    @Test
    fun `a зачёт on a day the timetable leaves empty is on that day`() = runTest {
        val tuesday = withAssessments().fetchWeek("55210", monday)[1]

        assertEquals("2026-09-08", tuesday.date)
        assertEquals(
            listOf("Физика (спецглавы)", "Элективные дисциплины по физической культуре и спорту"),
            tuesday.pairs.map { it.subject },
        )
        val physics = tuesday.toEntities("55210").first()
        assertEquals("CREDIT", physics.type)
        assertEquals(LocalTime.of(14, 45), physics.startTime)
    }

    @Test
    fun `the timetable outranks the exams page for the same lesson in the same slot`() = runTest {
        val mondayDay = withAssessments().fetchWeek("55210", monday).first()

        val lectures = mondayDay.pairs.filter { it.subject.startsWith("Эргономика") }
        assertEquals(listOf("116/1"), lectures.map { it.room })
    }

    @Test
    fun `the exams page outranks the session page, and its own subgroup rows all arrive`() = runTest {
        val thursday = withAssessments().fetchWeek("55210", monday)[3]

        val electronics = thursday.pairs.filter { it.subject == "Электроника" }
        assertEquals(listOf("Хвойнов С.Д.", "Иванов И.И."), electronics.map { it.teacher })
        assertTrue(electronics.none { it.room.contains("д. 22") })
    }

    @Test
    fun `a session entry with no time keeps no time`() = runTest {
        val saturday = withAssessments().fetchWeek("55210", monday)[5]

        val consultation = saturday.toEntities("55210").single { it.subject.startsWith("Теория") }
        assertEquals("CONSULTATION", consultation.type)
        assertNull(consultation.startTime)
    }

    @Test
    fun `only the week asked for is filled, never its sunday and never an undated row`() = runTest {
        val days = withAssessments().fetchWeek("55210", monday)
        val subjects = days.flatMap { day -> day.pairs.map { it.subject } }

        assertEquals(6, days.size)
        assertTrue(subjects.none { it.contains("воскресенье") })
        assertTrue(subjects.none { it.contains("следующей недели") })
        assertTrue(subjects.none { it.contains("без даты") })
    }

    @Test
    fun `the week arrives without its зачёты when their pages fail, and never fails for them`() = runTest {
        val days = dataSource(exams = null, session = null).fetchWeek("55210", monday)

        assertEquals(6, days.size)
        assertEquals(dataSource().fetchWeek("55210", monday), days)
    }

    @Test
    fun `the term's lists are asked once for the three weeks on screen`() = runTest {
        val source = withAssessments()

        source.fetchWeek("55210", monday)
        source.fetchWeek("55210", monday.plusWeeks(1))
        source.fetchWeek("55210", monday.plusWeeks(2))

        assertEquals(2, assessmentCalls)
    }

    @Test
    fun `a failed list is asked again by the next week`() = runTest {
        val source = withAssessments(exams = null)

        source.fetchWeek("55210", monday)
        source.fetchWeek("55210", monday.plusWeeks(1))

        assertEquals(4, assessmentCalls)
    }
}
