package org.bonchhub.community.feature.semester.data

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.testing.FakeCachedDocumentDao
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SemesterProgressRepositoryTest {
    private val dispatcher = StandardTestDispatcher()
    private var now = Instant.parse("2026-10-07T09:00:00Z")
    private val clock = object : AppClock {
        override fun instant(): Instant = now
    }
    private val remote = HeldRemote()
    private val repository = SemesterProgressRepository(remote, DocumentCache(FakeCachedDocumentDao(), clock, dispatcher))

    @Test
    fun `callers arriving while a fetch is out wait for it instead of sending their own`() = runTest(dispatcher) {
        remote.hold = CompletableDeferred()
        launch { repository.refresh("55210") }
        launch { repository.refresh("55210") }
        launch { repository.refresh("55210") }
        runCurrent()
        remote.hold?.complete(Unit)
        runCurrent()

        assertEquals(1, remote.calls)
        assertEquals("55210", repository.peek("55210")?.groupId)
    }

    @Test
    fun `a fresh copy is left alone unless the student pulls`() = runTest(dispatcher) {
        repository.refresh("55210")
        now = now.plusSeconds(60 * 60)
        repository.refresh("55210")
        assertEquals(1, remote.calls)

        repository.refresh("55210", force = true)
        assertEquals(2, remote.calls)

        now = now.plusSeconds(7 * 60 * 60)
        repository.refresh("55210")
        assertEquals(3, remote.calls)
    }

    @Test
    fun `the term is named by the group it was asked for`() = runTest(dispatcher) {
        repository.refresh("iksis-11")
        assertEquals("iksis-11", repository.peek("iksis-11")?.groupId)
    }

    @Test
    fun `the demo's term follows the server's calendar`() {
        assertEquals("2026-autumn", mockTermFor(LocalDate.of(2026, 10, 7)).key)
        assertEquals("2025-autumn", mockTermFor(LocalDate.of(2026, 1, 20)).key)
        assertEquals("2026-autumn", mockTermFor(LocalDate.of(2026, 8, 15)).key)
        assertEquals("2026-spring", mockTermFor(LocalDate.of(2026, 3, 2)).key)
        assertEquals(LocalDate.of(2026, 6, 30), mockTermFor(LocalDate.of(2026, 3, 2)).endsOn)
    }

    private class HeldRemote : SemesterProgressRemoteDataSource {
        var calls = 0
        var hold: CompletableDeferred<Unit>? = null

        override suspend fun fetch(groupId: String): SemesterProgressDto {
            calls += 1
            hold?.await()
            return SemesterProgressDto(
                groupId = groupId.toIntOrNull() ?: 0,
                term = SemesterTermDto("2026-autumn", "Осенний семестр 2026/2027", "2026-09-01", "2027-01-31"),
                coverage = SemesterCoverageDto(weeksTotal = 23, weeksKnown = 23),
            )
        }
    }
}
