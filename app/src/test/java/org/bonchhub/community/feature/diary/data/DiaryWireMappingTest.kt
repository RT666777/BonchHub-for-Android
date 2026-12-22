package org.bonchhub.community.feature.diary.data

import org.bonchhub.community.testing.unusedLkCabinet
import org.bonchhub.community.testing.serverOnlyLkAccess
import org.bonchhub.community.feature.diary.domain.MarkKind
import org.bonchhub.community.feature.diary.domain.buildDiarySubjects
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DiaryWireMappingTest {
    private suspend fun subjects(payload: String = wireFixture("journal.json")) =
        buildDiarySubjects(
            current = RetrofitDiaryRemoteDataSource(
                object : DiaryApi {
                    override suspend fun journal(request: JournalRequest) =
                        wireJson.decodeFromString(JournalResponse.serializer(), payload)
                },
                access = serverOnlyLkAccess(),
                cabinet = unusedLkCabinet(),
            ).fetchJournal("u1").toDomain(),
            previous = null,
        )

    @Test
    fun `the envelope is dropped and the marks kept`() = runTest {
        val subjects = subjects()

        assertEquals(listOf("Высшая математика", "Программирование"), subjects.map { it.name })
    }

    @Test
    fun `the user id goes out under the name this endpoint alone uses`() = runTest {
        var sent: JournalRequest? = null
        RetrofitDiaryRemoteDataSource(
            object : DiaryApi {
                override suspend fun journal(request: JournalRequest): JournalResponse {
                    sent = request
                    return JournalResponse()
                }
            },
            access = serverOnlyLkAccess(),
            cabinet = unusedLkCabinet(),
        ).fetchJournal("u1")

        assertEquals("u1", sent?.userId)
        assertEquals(
            """{"userId":"u1"}""",
            wireJson.encodeToString(JournalRequest.serializer(), JournalRequest("u1")),
        )
    }

    @Test
    fun `a row with an unreadable date is dropped, not the term with it`() = runTest {
        val programming = subjects().first { it.name == "Программирование" }

        assertEquals(3, programming.badges.size)
        assertEquals(LocalDate.of(2026, 3, 3), programming.badges.first().date)
    }

    @Test
    fun `two absences in one cell count as two`() = runTest {
        val programming = subjects().first { it.name == "Программирование" }
        val высшая = subjects().first { it.name == "Высшая математика" }

        assertEquals(2, programming.absences)
        assertEquals(1, высшая.absences)
    }

    @Test
    fun `a cell of nothing but absences is coloured as one`() = runTest {
        val double = subjects().first { it.name == "Программирование" }.badges
            .single { it.mark == "нн" }

        assertEquals(MarkKind.ABSENCE, double.kind)
    }

    @Test
    fun `two fives in one cell are two fives and not a fifty-five`() = runTest {
        val programming = subjects().first { it.name == "Программирование" }

        assertEquals(listOf("3", "55", "нн"), programming.badges.map { it.mark })
        assertEquals(4.333, programming.averageGrade!!, 0.001)
    }

    @Test
    fun `a subject with only absences has no average rather than a zero`() = runTest {
        val onlyAbsences = subjects(
            """{"status": "success", "data": [
                 {"date": "2026-03-02", "subject": "Физика", "mark": "н"}
               ]}""",
        ).single()

        assertNull(onlyAbsences.averageGrade)
        assertEquals(1, onlyAbsences.absences)
    }

    @Test
    fun `an empty journal is an empty journal and not a failure`() = runTest {
        assertEquals(emptyList<Any>(), subjects("""{"status": "success", "data": []}"""))
    }
}
