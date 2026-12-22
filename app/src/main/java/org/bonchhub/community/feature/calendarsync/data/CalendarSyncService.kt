package org.bonchhub.community.feature.calendarsync.data

import android.content.Context
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import org.bonchhub.community.R
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.designsystem.theme.LightLessonPalette
import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.calendarsync.domain.CALENDAR_HORIZON_WEEKS
import org.bonchhub.community.feature.calendarsync.domain.CalendarEventContext
import org.bonchhub.community.feature.calendarsync.domain.CalendarEventWords
import org.bonchhub.community.feature.calendarsync.domain.calendarTitle
import org.bonchhub.community.feature.calendarsync.domain.calendarWeekLessons
import org.bonchhub.community.feature.calendarsync.domain.calendarWeeks
import org.bonchhub.community.feature.calendarsync.domain.planCalendar
import org.bonchhub.community.feature.calendarsync.domain.reconcileCalendar
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

enum class CalendarSyncFailure { NO_PERMISSION, NO_GROUP, CREATE_FAILED, WRITE_FAILED }

sealed interface CalendarSyncPhase {
    data object Idle : CalendarSyncPhase
    data object Syncing : CalendarSyncPhase
    data class Failed(val reason: CalendarSyncFailure) : CalendarSyncPhase
}

enum class CalendarEnableResult { ENABLED, NO_PERMISSION, NO_GROUP }

@Singleton
class CalendarSyncService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsStore: CalendarSyncSettingsStore,
    private val device: DeviceCalendar,
    private val schedule: ScheduleRepository,
    private val groups: UserPreferencesRepository,
    private val semester: SemesterScheduleRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    val settings = settingsStore.settings

    private val _phase = MutableStateFlow<CalendarSyncPhase>(CalendarSyncPhase.Idle)
    val phase: StateFlow<CalendarSyncPhase> = _phase.asStateFlow()

    private val _calendar = MutableStateFlow<DeviceCalendarInfo?>(null)

    val calendar: StateFlow<DeviceCalendarInfo?> = _calendar.asStateFlow()

    private val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val mutex = Mutex()
    private val started = AtomicBoolean(false)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch { requests.debounce(DEBOUNCE_MILLIS).collect { runCatching { sync() } } }
        scope.launch {
            settings.map { Triple(it.enabled, it.reminderMinutes, it.includesNotes) }
                .distinctUntilChanged()
                .flatMapLatest { (enabled) -> if (enabled) inputs() else emptyFlow() }
                .collect { requests.tryEmit(Unit) }
        }
        scope.launch { refreshCalendarInfo() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun inputs() = groups.selectedGroup.distinctUntilChanged().flatMapLatest { group ->
        if (group == null) {
            flowOf(Unit)
        } else {
            combine(schedule.observeWeekFreshness(group.id), schedule.observeNotes()) { _, _ -> }
        }
    }

    fun scheduleUpdate() {
        requests.tryEmit(Unit)
    }

    suspend fun syncNow() = sync()

    suspend fun enable(): CalendarEnableResult {
        if (!device.hasPermission()) return CalendarEnableResult.NO_PERMISSION
        if (groups.selectedGroup.first() == null) return CalendarEnableResult.NO_GROUP
        withContext(ioDispatcher) {
            settingsStore.current().calendarId?.let { id ->
                if (device.calendar(id) == null) settingsStore.forgetCalendar()
            }
        }
        settingsStore.setEnabled(true)
        sync()
        return CalendarEnableResult.ENABLED
    }

    suspend fun disable(removeCalendar: Boolean) {
        mutex.withLock {
            settingsStore.setEnabled(false)
            _phase.value = CalendarSyncPhase.Idle
            if (!removeCalendar) return@withLock
            withContext(ioDispatcher) {
                runCatching {
                    val ids = listOfNotNull(settingsStore.current().calendarId, device.findOwn()?.id).distinct()
                    ids.forEach(device::delete)
                    device.removeAccount()
                }.onFailure { Log.w(TAG, "Календарь не удалился", it) }
            }
            settingsStore.forgetCalendar()
            _calendar.value = null
        }
    }

    suspend fun setReminder(minutes: Int?) = settingsStore.setReminder(minutes)

    suspend fun setIncludesNotes(value: Boolean) = settingsStore.setIncludesNotes(value)

    suspend fun refreshCalendarInfo() {
        _calendar.value = withContext(ioDispatcher) {
            val id = settingsStore.current().calendarId ?: return@withContext null
            if (!device.hasPermission()) return@withContext null
            runCatching { device.calendar(id) }.getOrNull()
        }
    }

    private suspend fun sync() = mutex.withLock {
        val current = settingsStore.current()
        if (!current.enabled) return@withLock
        if (!device.hasPermission()) {
            _phase.value = CalendarSyncPhase.Failed(CalendarSyncFailure.NO_PERMISSION)
            return@withLock
        }
        val group = groups.selectedGroup.first()
        if (group == null) {
            _phase.value = CalendarSyncPhase.Failed(CalendarSyncFailure.NO_GROUP)
            return@withLock
        }

        _phase.value = CalendarSyncPhase.Syncing
        try {
            withContext(ioDispatcher) { reconcile(group) }
            if (_phase.value == CalendarSyncPhase.Syncing) _phase.value = CalendarSyncPhase.Idle
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Сверка не удалась", failure)
            _phase.value = CalendarSyncPhase.Failed(CalendarSyncFailure.WRITE_FAILED)
        }
        refreshCalendarInfo()
    }

    private suspend fun reconcile(group: StudyGroup) {
        val title = calendarTitle(group.name, context.getString(R.string.calendar_sync_calendar_prefix))
        val calendarId = resolveCalendar(title) ?: return
        val current = settingsStore.current()
        val groupChanged = current.syncedGroupId != null && current.syncedGroupId != group.id

        val firstMonday = clock.today().startOfStudyWeek()
        val snapshot = semester.peek(group.id)
        val snapshotAt = semester.fetchedAt(group.id)
        refreshSnapshotIfStale(group.id)

        val weeks = calendarWeeks(firstMonday, snapshot?.termEnd)
        val lessons = schedule.observeLessons(group.id, firstMonday, weeks.last().plusDays(LAST_STUDY_DAY_OFFSET))
            .first()
            .groupBy { it.date.startOfStudyWeek() }
        val fetched = schedule.observeWeekFreshness(group.id).first()
        val inputs = weeks.map { monday ->
            monday to calendarWeekLessons(
                room = if (monday in fetched) lessons[monday].orEmpty() else null,
                roomFetchedAt = fetched[monday],
                snapshot = snapshot?.weeks?.get(monday),
                snapshotFetchedAt = snapshotAt,
            )
        }

        val plan = planCalendar(
            weeks = inputs,
            context = CalendarEventContext(
                groupName = group.name,
                reminderMinutes = current.reminderMinutes,
                notes = if (current.includesNotes) schedule.observeNotes().first() else emptyMap(),
                words = words(),
                colorOf = ::lessonColor,
                linkOf = { date -> "${PushLinks.SCHEME}://schedule?${PushLinks.KEY_DATE}=$date" },
            ),
        )

        val rangeStart = firstMonday.atStartOfDay(UniversityZone).toInstant()
        val rangeEnd = firstMonday.plusWeeks(CALENDAR_HORIZON_WEEKS + 1L).atStartOfDay(UniversityZone).toInstant()
        val existing = device.events(calendarId, rangeStart, rangeEnd)
        val changes = reconcileCalendar(existing, plan, firstMonday, groupChanged)
        if (!changes.isEmpty) device.apply(calendarId, changes)
        settingsStore.markSynced(group.id, clock.instant(), plan.events.size)
    }

    private suspend fun resolveCalendar(title: String): Long? {
        device.ensureAccount()
        val stored = settingsStore.current().calendarId
        if (stored != null) {
            val info = device.calendar(stored)
            if (info != null) {
                if (info.displayName != title) device.rename(stored, title)
                return stored
            }
            settingsStore.markRemovedExternally()
            _phase.value = CalendarSyncPhase.Idle
            _calendar.value = null
            return null
        }

        device.findOwn()?.let { left ->
            if (left.displayName != title) device.rename(left.id, title)
            settingsStore.adoptCalendar(left.id, groupId = "")
            return left.id
        }
        val created = runCatching { device.create(title, CALENDAR_COLOR) }
            .onFailure { Log.w(TAG, "Календарь не создался", it) }
            .getOrNull()
        if (created == null) {
            _phase.value = CalendarSyncPhase.Failed(CalendarSyncFailure.CREATE_FAILED)
            return null
        }
        settingsStore.adoptCalendar(created, groupId = null)
        return created
    }

    private suspend fun refreshSnapshotIfStale(groupId: String) {
        if (semester.isFresh(groupId)) return
        scope.launch {
            val stored = runCatching { semester.refresh(groupId) }.getOrDefault(false)
            if (stored) requests.tryEmit(Unit)
        }
    }

    private fun words() = CalendarEventWords(
        kinds = mapOf(
            LessonType.LECTURE to R.string.lesson_type_lecture,
            LessonType.PRACTICE to R.string.lesson_type_practice,
            LessonType.LAB to R.string.lesson_type_lab,
            LessonType.EXAM to R.string.lesson_type_exam,
            LessonType.CREDIT to R.string.lesson_type_credit,
            LessonType.GRADED_CREDIT to R.string.lesson_type_graded_credit,
            LessonType.CONSULTATION to R.string.lesson_type_consultation,
        ).mapValues { (_, res) -> context.getString(res).lowercase() },
        pairNumber = context.getString(R.string.calendar_sync_event_pair),
        teacher = context.getString(R.string.calendar_sync_event_teacher),
        teachers = context.getString(R.string.calendar_sync_event_teachers),
        group = context.getString(R.string.calendar_sync_event_group),
        note = context.getString(R.string.calendar_sync_event_note),
        footer = context.getString(R.string.calendar_sync_event_footer),
    )

    companion object {
        private const val TAG = "CalendarSync"
        private const val DEBOUNCE_MILLIS = 800L

        private const val LAST_STUDY_DAY_OFFSET = 5L

        const val CALENDAR_COLOR: Int = 0xFF0B57D0.toInt()

        fun lessonColor(type: LessonType): Int = with(LightLessonPalette) {
            when (type) {
                LessonType.LECTURE -> lecture
                LessonType.PRACTICE -> practice
                LessonType.LAB -> lab
                LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT -> exam
                LessonType.CONSULTATION -> consultation
                LessonType.OTHER -> other
            }.accent.toArgb()
        }
    }
}
