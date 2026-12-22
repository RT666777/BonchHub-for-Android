package org.bonchhub.community.feature.teachers.data

import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.teachers.domain.singleTeacherOrNull
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class TeachersWireMappingTest {
    private val clock = object : AppClock {
        override fun instant(): Instant = Instant.parse("2026-09-07T06:00:00Z")
    }

    private fun source(
        directory: String = wireFixture("teachers_summary.json"),
        details: String = wireFixture("teacher_details.json"),
        schedule: String = wireFixture("teacher_schedule.json"),
        groupTeachers: String = wireFixture("group_teachers.json"),
        byName: String = wireFixture("teachers_by_name.json"),
        onSchedule: (TeacherScheduleRequest) -> Unit = {},
    ) = RetrofitTeachersRemoteDataSource(
        api = object : TeachersApi {
            override suspend fun directory() =
                wireJson.decodeFromString<List<TeacherSummaryResponse>>(directory)

            override suspend fun teachersByName(request: TeacherSearchRequest) =
                wireJson.decodeFromString<List<TeacherResponse>>(byName)

            override suspend fun details(request: TeacherDetailsRequest) =
                wireJson.decodeFromString<TeacherResponse>(details)

            override suspend fun schedule(request: TeacherScheduleRequest) =
                wireJson.decodeFromString<List<TeacherScheduleDayResponse>>(schedule)
                    .also { onSchedule(request) }

            override suspend fun groupTeachers(request: GroupTeachersRequest) =
                wireJson.decodeFromString<GroupTeachersResponse>(groupTeachers)
        },
        clock = clock,
    )

    @Test
    fun `a name the timetable printed is asked about by name and answered with people`() = runTest {
        val found = source().fetchTeachersByName("Алексеев А.Б.").toDomain()

        assertEquals(listOf(1187, 1244), found.map { it.id })
        assertEquals(4.6, found.first().rating, 0.001)
        assertEquals(listOf("Высшая математика", "Дискретная математика"), found.first().subjects)
    }

    @Test
    fun `two people written the same way resolve to neither of them`() = runTest {
        val found = source().fetchTeachersByName("Алексеев А.Б.").toDomain()

        assertNull(singleTeacherOrNull(found))
        assertEquals(1187, singleTeacherOrNull(found.take(1))?.id)
        assertNull(singleTeacherOrNull(emptyList()))
    }

    @Test
    fun `the subjects a teacher takes are split out of one joined column`() = runTest {
        val profile = source().fetchDetails(1187).toDomain().profile

        assertEquals(listOf("Высшая математика", "Дискретная математика"), profile.subjects)
    }

    @Test
    fun `a directory row carries what a row draws and nothing else`() = runTest {
        val teacher = source().fetchDirectory().toDomain().first()

        assertEquals("Алексеев Алексей Борисович", teacher.fullName)
        assertEquals("Кафедра высшей математики", teacher.department)
        assertEquals(17, teacher.reviewCount)
        assertEquals(emptyList<String>(), teacher.subjects)
        assertNull(teacher.about)
    }

    @Test
    fun `a directory row carries the primary photo, and none is not a blank one`() = runTest {
        val teachers = source().fetchDirectory().toDomain()

        assertEquals("https://sut.ru/teachers/1187.jpg", teachers[0].avatarUrl)
        assertNull(teachers[1].avatarUrl)
    }

    @Test
    fun `a profile prefers the primary photo over the gallery`() = runTest {
        val profile = source().fetchDetails(1187).toDomain().profile

        assertEquals("https://sut.ru/teachers/1187.jpg", profile.avatarUrl)
    }

    @Test
    fun `a record with no primary photo falls back to the first of the gallery`() = runTest {
        val found = source(
            byName = """[{"id": 1, "full_name": "Т", "photo": null,
                "photos": ["https://sut.ru/a.jpg", "https://sut.ru/b.jpg"]}]""",
        ).fetchTeachersByName("Т").toDomain()

        assertEquals("https://sut.ru/a.jpg", found.single().avatarUrl)
    }

    @Test
    fun `a teacher with nothing filled in is still a teacher`() = runTest {
        val unrated = source().fetchDirectory().toDomain()[1]

        assertEquals("Синицына Анна Андреевна", unrated.fullName)
        assertEquals("", unrated.department)
    }

    @Test
    fun `a null rating is unrated rather than a zero`() = runTest {
        val unrated = source().fetchDirectory().toDomain()[1]

        assertTrue(unrated.isUnrated)
        assertEquals(0, unrated.reviewCount)
    }

    @Test
    fun `a review dated with a timestamp keeps its day`() = runTest {
        val reviews = source().fetchDetails(1187).toDomain().reviews

        assertEquals(LocalDate.of(2026, 8, 13), reviews.first().date)
        assertEquals("Марина Гусева", reviews.first().authorName)
    }

    @Test
    fun `an anonymous review arrives already anonymous`() = runTest {
        val anonymous = source().fetchDetails(1187).toDomain().reviews[1]

        assertEquals("Анонимно", anonymous.authorName)
    }

    @Test
    fun `a review with no date is dropped rather than dated today`() = runTest {
        val reviews = source().fetchDetails(1187).toDomain().reviews

        assertEquals(2, reviews.size)
    }

    @Test
    fun `a star count outside the scale is clamped before it is drawn`() = runTest {
        val nineStars = wireJson.decodeFromString(
            TeacherDetailsDto.serializer(),
            """{"teacher": {"id": 1, "full_name": "Т"},
                "reviews": [{"id": 1, "author": "А", "stars": 9, "date": "2026-08-13", "text": "x"}]}""",
        ).toDomain()

        assertEquals(5, nineStars.reviews.single().rating)
    }

    @Test
    fun `a stream published once per group is one pair with several groups`() = runTest {
        val lessons = source().fetchTeacherLessons(1187).toDomain()

        assertEquals(4, lessons.size)
        val lecture = lessons.first()
        assertEquals(LocalDate.of(2026, 9, 7), lecture.date)
        assertEquals(LocalTime.of(10, 45), lecture.startTime)
        assertEquals(LessonType.LECTURE, lecture.type)
        assertEquals(listOf("ИКПИ-2", "ИКПИ-15"), lecture.groups.map { it.name })
    }

    @Test
    fun `the same group twice on one pair is a duplicate rather than a second group`() = runTest {
        val lecture = source().fetchTeacherLessons(1187).toDomain().first()

        assertEquals(2, lecture.groups.size)
        assertEquals(listOf(55212, 55210), lecture.groups.map { it.id })
    }

    @Test
    fun `a stream written in two spellings is still one pair`() = runTest {
        val lessons = source().fetchTeacherLessons(1187).toDomain()

        assertEquals(1, lessons.count { it.startTime == LocalTime.of(10, 45) })
        assertEquals("Высшая математика", lessons.first().subject)
    }

    @Test
    fun `subgroups in two rooms are one pair with a room each`() = runTest {
        val lab = source().fetchTeacherLessons(1187).toDomain()[2]

        assertEquals(LessonType.LAB, lab.type)
        assertTrue(lab.hasSplitRooms)
        assertEquals(listOf("310/2", "308/2"), lab.groups.map { it.room })
    }

    @Test
    fun `a lesson published without a group or a time keeps its subject`() = runTest {
        val lessons = source().fetchTeacherLessons(1187).toDomain()

        assertEquals("", lessons[1].groups.single().name)
        val consultation = lessons.last()
        assertEquals("Консультация перед экзаменом", consultation.subject)
        assertNull(consultation.startTime)
        assertEquals("", consultation.pairNumber)
    }

    @Test
    fun `the timetable is asked for from today onwards`() = runTest {
        var sent: TeacherScheduleRequest? = null
        source(onSchedule = { sent = it }).fetchTeacherLessons(1187)

        assertEquals(1187, sent?.teacherId)
        assertEquals("2026-09-07", sent?.date)
    }

    @Test
    fun `a numeric group id becomes the string the rest of the app uses`() = runTest {
        val links = source().fetchGroupTeachers("55210")

        assertEquals("55210", links.groupId)
        assertEquals(listOf(1187, 902), links.toDomain().map { it.teacherId })
        assertEquals(24, links.toDomain().first().lessonCount)
    }

    @Test
    fun `a group id that is not a number is refused instead of being asked about`() = runTest {
        val failure = runCatching { source().fetchGroupTeachers("не-число") }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun `an edited review says so and an untouched one does not`() = runTest {
        val reviews = source().fetchDetails(1187).toDomain().reviews

        assertTrue(reviews[0].isEdited)
        assertTrue(!reviews[1].isEdited)
    }

    @Test
    fun `the summary paragraph arrives with the details, trimmed and dated`() = runTest {
        val summary = source().fetchDetails(1187).toDomain().summary!!

        assertEquals(
            "Объясняет спокойно и по делу, на консультациях отвечает. Спрашивает строго, но по программе.",
            summary.text,
        )
        assertEquals(12, summary.reviewsCount)
        assertEquals(7, summary.tagsCount)
        assertEquals(Instant.parse("2026-11-28T21:30:00Z"), summary.generatedAt)
    }

    @Test
    fun `a teacher with no paragraph, and a server from before them, have no summary`() = runTest {
        val absent = source(details = """{"id": 1, "full_name": "Т"}""").fetchDetails(1).toDomain()
        val explicit = source(details = """{"id": 1, "full_name": "Т", "ai_summary": null}""")
            .fetchDetails(1).toDomain()

        assertNull(absent.summary)
        assertNull(explicit.summary)
    }

    @Test
    fun `a paragraph of whitespace is no paragraph`() = runTest {
        val details = source(
            details = """{"id": 1, "full_name": "Т",
                "ai_summary": {"text": " \n ", "reviews_count": 9, "tags_count": 0}}""",
        ).fetchDetails(1).toDomain()

        assertNull(details.summary)
    }

    @Test
    fun `a stamp that cannot be read costs the date and nothing else`() = runTest {
        val summary = source(
            details = """{"id": 1, "full_name": "Т",
                "ai_summary": {"text": "Коротко.", "reviews_count": 5, "tags_count": 0,
                "generated_at": "вчера"}}""",
        ).fetchDetails(1).toDomain().summary!!

        assertEquals("Коротко.", summary.text)
        assertNull(summary.generatedAt)
    }

    @Test
    fun `a profile cached before the paragraphs existed still opens`() {
        val cached = wireJson.decodeFromString(
            TeacherDetailsDto.serializer(),
            """{"teacher": {"id": 1, "full_name": "Т"}, "reviews": []}""",
        ).toDomain()

        assertNull(cached.summary)
    }
}
