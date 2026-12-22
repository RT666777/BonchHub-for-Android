package org.bonchhub.community.feature.schedule.ui

import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.feature.semester.data.SemesterCoverageDto
import org.bonchhub.community.feature.semester.data.SemesterProgressDto
import org.bonchhub.community.feature.semester.data.SemesterProgressRemoteDataSource
import org.bonchhub.community.feature.semester.data.SemesterProgressRepository
import org.bonchhub.community.feature.semester.data.SemesterTermDto
import org.bonchhub.community.testing.FakeCachedDocumentDao
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.lesson.domain.AttendanceRegister
import org.bonchhub.community.feature.lesson.domain.AttendanceRegistry
import org.bonchhub.community.feature.schedule.domain.GroupSync
import org.bonchhub.community.feature.schedule.domain.ObserveStudyWeekUseCase
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.SelectGroupUseCase
import org.bonchhub.community.feature.schedule.domain.model.Faculty
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.bonchhub.community.feature.tasks.domain.TaskBadgeSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleRefreshTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = MutableClock(Instant.parse("2026-02-11T09:00:00Z"))
    private val repository = RecordingRepository(clock)
    private val registry = RecordingRegistry()
    private val semesterRemote = CountingSemesterRemote()

    private val currentWeek: LocalDate = LocalDate.of(2026, 2, 9)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the three weeks around today are fetched once the group is known`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        collectState(viewModel)
        runCurrent()

        assertEquals(
            listOf(currentWeek, currentWeek.minusWeeks(1), currentWeek.plusWeeks(1)),
            repository.refreshedWeeks,
        )
    }

    @Test
    fun `resuming does not fetch a week that was fetched moments ago`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        collectState(viewModel)
        runCurrent()
        repository.refreshedWeeks.clear()

        clock.advanceMinutes(5)
        viewModel.onScreenResumed()
        runCurrent()

        assertTrue(
            "a week fetched five minutes ago must not be fetched again on resume",
            repository.refreshedWeeks.isEmpty(),
        )
    }

    @Test
    fun `resuming fetches a week again once it has gone stale`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        collectState(viewModel)
        runCurrent()
        repository.refreshedWeeks.clear()

        clock.advanceMinutes(20)
        viewModel.onScreenResumed()
        runCurrent()

        assertEquals(
            listOf(currentWeek, currentWeek.minusWeeks(1), currentWeek.plusWeeks(1)),
            repository.refreshedWeeks,
        )
    }

    @Test
    fun `a refresh the app started never shows the refresh indicator`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val states = collectState(viewModel)
        runCurrent()

        clock.advanceMinutes(20)
        viewModel.onScreenResumed()
        runCurrent()

        assertFalse(
            "a background refresh must be invisible",
            states.any { it.isRefreshing },
        )
    }

    @Test
    fun `pulling to refresh shows the indicator even for a week that is still fresh`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            val states = collectState(viewModel)
            runCurrent()
            repository.refreshedWeeks.clear()

            repository.holdNextFetch = true
            viewModel.onRefresh()
            runCurrent()

            assertEquals(listOf(currentWeek), repository.refreshedWeeks)
            assertTrue("a pull the student made has to show itself", states.last().isRefreshing)

            repository.releaseHeldFetch()
            runCurrent()
            assertFalse(states.last().isRefreshing)
        }

    @Test
    fun `the cabinet is scraped only for the day that is actually today`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        collectState(viewModel)
        runCurrent()

        assertEquals(
            "today's card is the only one an open button can belong to",
            listOf(true),
            registry.refreshes.map { it.includeOpenButton },
        )

        registry.refreshes.clear()
        viewModel.onDateSelected(currentWeek.plusWeeks(1))
        runCurrent()

        assertEquals(
            listOf(RecordingRegistry.Refresh(currentWeek.plusWeeks(1), includeOpenButton = false, force = false)),
            registry.refreshes,
        )
    }

    @Test
    fun `pulling the list down asks the register again however fresh it is`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        collectState(viewModel)
        runCurrent()
        registry.refreshes.clear()

        viewModel.onRefresh()
        runCurrent()

        assertEquals(
            "a pull is the student asking out loud, and both freshness windows give way to it",
            listOf(RecordingRegistry.Refresh(currentWeek, includeOpenButton = true, force = true)),
            registry.refreshes,
        )
    }

    @Test
    fun `a tick landing on top of a check in flight is dropped rather than queued`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            collectState(viewModel)
            runCurrent()
            registry.refreshes.clear()

            registry.holdNextRefresh = true
            viewModel.onAttendanceTick()
            runCurrent()
            viewModel.onAttendanceTick()
            runCurrent()

            assertEquals(
                "one question, one login to the cabinet",
                1,
                registry.refreshes.size,
            )

            registry.releaseHeldRefresh()
            runCurrent()
            viewModel.onAttendanceTick()
            runCurrent()
            assertEquals(2, registry.refreshes.size)
        }

    @Test
    fun `a week already recorded in the database renders as ready, not as loading`() =
        runTest(dispatcher) {
            repository.seedWeek(currentWeek, clock.instant())

            val viewModel = createViewModel()
            val states = collectState(viewModel)
            runCurrent()

            val monday = states.last().contentFor(currentWeek)
            assertEquals(DayLoadStatus.READY, monday.status)
        }

    private fun TestScope.createViewModel(): ScheduleViewModel {
        val preferences = UserPreferencesRepository(FakeDataStore())
        launch { preferences.selectGroup(GROUP) }
        runCurrent()
        return ScheduleViewModel(
            repository = repository,
            observeStudyWeek = ObserveStudyWeekUseCase(repository),
            userPreferences = preferences,
            selectGroup = SelectGroupUseCase(preferences, GroupSync {}),
            attendance = registry,
            semesterProgress = SemesterProgressRepository(
                remote = semesterRemote,
                cache = DocumentCache(FakeCachedDocumentDao(), clock, dispatcher),
            ),
            taskBadges = TaskBadgeSource { flowOf(null) },
            clock = clock,
        )
    }

    private fun TestScope.collectState(viewModel: ScheduleViewModel): List<ScheduleUiState> {
        val states = mutableListOf<ScheduleUiState>()
        backgroundScope.launch { viewModel.uiState.collect { states += it } }
        return states
    }

    private companion object {
        val GROUP = StudyGroup(id = "ikt-11", name = "ИКТ-11")
    }
}

private class MutableClock(private var value: Instant) : AppClock {
    override fun instant(): Instant = value

    fun advanceMinutes(minutes: Long) {
        value = value.plusSeconds(minutes * 60)
    }
}

private class RecordingRepository(private val clock: AppClock) : ScheduleRepository {
    val refreshedWeeks = mutableListOf<LocalDate>()

    var holdNextFetch = false

    private var pending: CompletableDeferred<Unit>? = null
    private val lessons = MutableStateFlow(emptyMap<LocalDate, List<Lesson>>())
    private val freshness = MutableStateFlow(emptyMap<LocalDate, Instant>())

    fun seedWeek(weekStart: LocalDate, fetchedAt: Instant) {
        lessons.value += weekStart to listOf(lessonOn(weekStart))
        freshness.value += weekStart to fetchedAt
    }

    fun releaseHeldFetch() {
        pending?.complete(Unit)
        pending = null
    }

    override fun observeLessons(
        groupId: String,
        from: LocalDate,
        to: LocalDate,
    ): Flow<List<Lesson>> = lessons.map { byWeek ->
        byWeek.values.flatten().filter { it.date >= from && it.date <= to }
    }

    override fun observeWeekFreshness(groupId: String): Flow<Map<LocalDate, Instant>> = freshness

    override suspend fun refreshWeek(groupId: String, weekStart: LocalDate) {
        refreshedWeeks += weekStart
        if (holdNextFetch) {
            holdNextFetch = false
            CompletableDeferred<Unit>().also { pending = it }.await()
        }
        lessons.value += weekStart to listOf(lessonOn(weekStart))
        freshness.value += weekStart to clock.instant()
    }

    override fun observeLesson(lessonId: String): Flow<Lesson?> = lessons.map { byWeek ->
        byWeek.values.flatten().firstOrNull { it.id == lessonId }
    }

    override fun observeNote(lessonId: String): Flow<String?> = MutableStateFlow(null)

    override suspend fun saveNote(lessonId: String, text: String) = Unit

    override fun observeNotes(): Flow<Map<String, String>> = flowOf(emptyMap())

    override fun observeNotedLessons(
        groupId: String,
        from: LocalDate,
        to: LocalDate,
    ): Flow<Set<String>> = MutableStateFlow(emptySet())

    override fun observeFaculties(): Flow<List<Faculty>> = MutableStateFlow(emptyList())

    override suspend fun refreshFaculties() = Unit

    private fun lessonOn(date: LocalDate) = Lesson(
        id = "lesson-$date",
        date = date,
        pairNumber = "1",
        startTime = LocalTime.of(9, 0),
        endTime = LocalTime.of(10, 35),
        subject = "Физика",
        type = LessonType.LECTURE,
        teachers = listOf("Иванов И. И."),
        rooms = listOf("101"),
    )
}

private class FakeDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences = transform(state.value).also { state.value = it }
}

private class RecordingRegistry : AttendanceRegistry {
    val refreshes = mutableListOf<Refresh>()

    override fun observe(weeks: List<LocalDate>): Flow<AttendanceRegister> =
        flowOf(AttendanceRegister.SignedOut)

    var holdNextRefresh = false
    private var held: CompletableDeferred<Unit>? = null

    override suspend fun refresh(weekStart: LocalDate, includeOpenButton: Boolean, force: Boolean) {
        refreshes += Refresh(weekStart, includeOpenButton, force)
        if (holdNextRefresh) {
            holdNextRefresh = false
            CompletableDeferred<Unit>().also { held = it }.await()
        }
    }

    fun releaseHeldRefresh() {
        held?.complete(Unit)
        held = null
    }

    data class Refresh(
        val weekStart: LocalDate,
        val includeOpenButton: Boolean,
        val force: Boolean,
    )
}

private class CountingSemesterRemote : SemesterProgressRemoteDataSource {
    var calls = 0

    override suspend fun fetch(groupId: String): SemesterProgressDto {
        calls += 1
        return SemesterProgressDto(
            groupId = 0,
            term = SemesterTermDto("2026-spring", "Весенний семестр 2025/2026", "2026-02-01", "2026-06-30"),
            coverage = SemesterCoverageDto(weeksTotal = 22, weeksKnown = 22),
        )
    }
}
