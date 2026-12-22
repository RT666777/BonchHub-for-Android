package org.bonchhub.community.feature.calendarsync.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.calendarsync.data.CalendarEnableResult
import org.bonchhub.community.feature.calendarsync.data.CalendarSyncPhase
import org.bonchhub.community.feature.calendarsync.data.CalendarSyncService
import org.bonchhub.community.feature.calendarsync.data.DeviceCalendar
import org.bonchhub.community.feature.calendarsync.domain.lessonTimeRange
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class CalendarSample(
    val subject: String,
    val type: LessonType,
    val time: String,
    val room: String,
)

@Immutable
data class CalendarSyncUiState(
    val enabled: Boolean = false,
    val isEnabling: Boolean = false,
    val groupName: String? = null,
    val hasPermission: Boolean = true,
    val permissionRefused: Boolean = false,
    val phase: CalendarSyncPhase = CalendarSyncPhase.Idle,
    val calendarName: String? = null,
    val calendarColor: Int = CalendarSyncService.CALENDAR_COLOR,
    val hasSynced: Boolean = false,
    val eventCount: Int = 0,
    val reminderMinutes: Int? = null,
    val includesNotes: Boolean = true,
    val removedExternally: Boolean = false,
    val sample: CalendarSample? = null,
    val showsGoogleHint: Boolean = false,
    val today: LocalDate = LocalDate.MIN,
) {
    val needsPermission: Boolean get() = !hasPermission && (permissionRefused || enabled)
}

sealed interface CalendarSyncEvent {
    data object RequestPermission : CalendarSyncEvent
}

@HiltViewModel
class CalendarSyncViewModel @Inject constructor(
    private val sync: CalendarSyncService,
    private val device: DeviceCalendar,
    groups: UserPreferencesRepository,
    schedule: ScheduleRepository,
    private val clock: AppClock,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {
    private val local = MutableStateFlow(
        Local(hasPermission = device.hasPermission(), hasGoogleCalendar = device.hasGoogleCalendar()),
    )

    private val _events = Channel<CalendarSyncEvent>(Channel.BUFFERED)
    val events: Flow<CalendarSyncEvent> = _events.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val sample: Flow<CalendarSample?> = groups.selectedGroup.flatMapLatest { group ->
        if (group == null) return@flatMapLatest flowOf(null)
        val today = clock.today()
        schedule.observeLessons(group.id, today, today.plusDays(SAMPLE_DAYS)).map { lessons ->
            val now = clock.now()
            val next = lessons.firstOrNull { it.startsAt?.isAfter(now) == true } ?: lessons.firstOrNull()
            next?.let {
                CalendarSample(
                    subject = it.cleanSubject,
                    type = it.type,
                    time = lessonTimeRange(it),
                    room = formatRooms(it.rooms),
                )
            }
        }
    }

    val uiState: StateFlow<CalendarSyncUiState> = combine(
        sync.settings,
        sync.phase,
        sync.calendar,
        groups.selectedGroup,
        combine(local, sample, ::Pair),
    ) { settings, phase, calendar, group, (local, sample) ->
        CalendarSyncUiState(
            enabled = settings.enabled,
            isEnabling = local.isEnabling,
            groupName = group?.name,
            hasPermission = local.hasPermission,
            permissionRefused = local.permissionRefused,
            phase = phase,
            calendarName = calendar?.displayName,
            calendarColor = calendar?.color ?: CalendarSyncService.CALENDAR_COLOR,
            hasSynced = settings.lastSyncAt != null,
            eventCount = settings.eventCount,
            reminderMinutes = settings.reminderMinutes,
            includesNotes = settings.includesNotes,
            removedExternally = settings.removedExternally,
            sample = sample,
            showsGoogleHint = local.hasGoogleCalendar,
            today = clock.today(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), CalendarSyncUiState(today = clock.today()))

    fun onToggle(on: Boolean) {
        if (!on) return
        local.update { it.copy(isEnabling = true) }
        if (!device.hasPermission()) {
            _events.trySend(CalendarSyncEvent.RequestPermission)
            return
        }
        enable()
    }

    fun onPermissionResult(granted: Boolean) {
        local.update { it.copy(hasPermission = device.hasPermission(), permissionRefused = !granted) }
        if (granted) enable() else local.update { it.copy(isEnabling = false) }
    }

    fun onDisable(removeCalendar: Boolean) {
        applicationScope.launch { sync.disable(removeCalendar) }
    }

    fun onSyncNow() {
        applicationScope.launch { sync.syncNow() }
    }

    fun onReminderChanged(minutes: Int?) {
        applicationScope.launch { sync.setReminder(minutes) }
    }

    fun onIncludesNotesChanged(value: Boolean) {
        applicationScope.launch { sync.setIncludesNotes(value) }
    }

    fun onResumed() {
        val granted = device.hasPermission()
        local.update {
            it.copy(
                hasPermission = granted,
                permissionRefused = it.permissionRefused && !granted,
                hasGoogleCalendar = device.hasGoogleCalendar(),
            )
        }
        viewModelScope.launch { sync.refreshCalendarInfo() }
        sync.scheduleUpdate()
    }

    private fun enable() {
        applicationScope.launch {
            val result = sync.enable()
            local.update {
                it.copy(isEnabling = false, permissionRefused = result == CalendarEnableResult.NO_PERMISSION)
            }
        }
    }

    private data class Local(
        val hasPermission: Boolean,
        val hasGoogleCalendar: Boolean,
        val isEnabling: Boolean = false,
        val permissionRefused: Boolean = false,
    )

    private companion object {
        const val SAMPLE_DAYS = 14L
        const val STOP_TIMEOUT = 5_000L
    }
}
