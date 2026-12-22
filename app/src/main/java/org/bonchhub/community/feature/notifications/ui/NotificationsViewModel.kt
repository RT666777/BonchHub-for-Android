package org.bonchhub.community.feature.notifications.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.notifications.BonchNotifier
import org.bonchhub.community.core.notifications.NotificationPreferences
import org.bonchhub.community.core.notifications.NotificationPreferencesRepository
import org.bonchhub.community.core.notifications.push.FirebaseInitializer
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.notifications.data.LessonReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject

@Immutable
data class NotificationsUiState(
    val preferences: NotificationPreferences? = null,
    val status: LoadStatus = LoadStatus(),
    val isSystemPermissionGranted: Boolean = true,
    val isRemoteAvailable: Boolean = true,
)

sealed interface NotificationsEvent {
    data class SaveFailed(val error: LoadError) : NotificationsEvent
}

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val repository: NotificationPreferencesRepository,
    private val accounts: AccountRepository,
    private val reminders: LessonReminderScheduler,
    private val notifier: BonchNotifier,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, repository.section)

    private val permissionGranted = MutableStateFlow(notifier.isPermitted)

    private val eventChannel = Channel<NotificationsEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<NotificationsEvent> = eventChannel.receiveAsFlow()

    val uiState: StateFlow<NotificationsUiState> = combine(
        section.content,
        section.status,
        permissionGranted.asStateFlow(),
    ) { preferences, status, granted ->
        NotificationsUiState(
            preferences = preferences,
            status = status,
            isSystemPermissionGranted = granted,
            isRemoteAvailable = FirebaseInitializer.isConfigured,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = NotificationsUiState(),
    )

    init {
        section.onOpened()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()

    fun onScreenResumed() {
        permissionGranted.value = notifier.isPermitted
        section.onOpened()
    }

    fun onPermissionResult(granted: Boolean) {
        permissionGranted.value = granted
    }

    fun onAllEnabledChanged(enabled: Boolean) = save { repository.setAllEnabled(it, enabled) }

    fun onLessonReminderChanged(enabled: Boolean) = save { repository.setLessonReminder(it, enabled) }

    fun onLessonReminderMinutesChanged(minutes: Int) =
        save { repository.setLessonReminderMinutes(it, minutes) }

    fun onScheduleChangesChanged(enabled: Boolean) = save { repository.setScheduleChanges(it, enabled) }

    fun onCabinetMessagesChanged(enabled: Boolean) = save { repository.setCabinetMessages(it, enabled) }

    fun onNewGradesChanged(enabled: Boolean) = save { repository.setNewGrades(it, enabled) }

    fun onAttestationsChanged(enabled: Boolean) = save { repository.setAttestations(it, enabled) }

    fun onGroupFilesChanged(enabled: Boolean) = save { repository.setGroupFiles(it, enabled) }

    fun onElectivesChanged(enabled: Boolean) = save { repository.setElectives(it, enabled) }

    fun onTeacherSurveyChanged(enabled: Boolean) = save { repository.setTeacherSurvey(it, enabled) }

    fun onAutoAttendanceChanged(enabled: Boolean) = save { repository.setAutoAttendance(it, enabled) }

    fun onMessengerMessagesChanged(enabled: Boolean) =
        save { repository.setMessengerMessages(it, enabled) }

    fun onShowMessageTextChanged(enabled: Boolean) = save { repository.setShowMessageText(it, enabled) }

    fun onReviewRepliesChanged(enabled: Boolean) = save { repository.setReviewReplies(it, enabled) }

    fun onWallPostsChanged(enabled: Boolean) = save { repository.setWallPosts(it, enabled) }
    fun onGroupAnnouncementsChanged(enabled: Boolean) = save { repository.setGroupAnnouncements(it, enabled) }
    fun onGroupHomeworkChanged(enabled: Boolean) = save { repository.setGroupHomework(it, enabled) }
    fun onDatingChanged(enabled: Boolean) = save { repository.setDating(it, enabled) }
    fun onSocialFollowsChanged(enabled: Boolean) = save { repository.setSocialFollows(it, enabled) }

    fun onWallCommentsChanged(enabled: Boolean) = save { repository.setWallComments(it, enabled) }

    fun onSuggestionStatusChanged(enabled: Boolean) =
        save { repository.setSuggestionStatus(it, enabled) }

    fun onDaySummaryChanged(enabled: Boolean) = save { repository.setDaySummary(it, enabled) }

    fun onDaySummaryTimeChanged(time: LocalTime) = save { repository.setDaySummaryTime(it, time) }

    fun onWeekSummaryChanged(enabled: Boolean) = save { repository.setWeekSummary(it, enabled) }

    fun onWeekSummaryDayChanged(day: DayOfWeek) = save { repository.setWeekSummaryDay(it, day) }

    fun onWeekSummaryTimeChanged(time: LocalTime) = save { repository.setWeekSummaryTime(it, time) }

    fun onQuietHoursChanged(enabled: Boolean) = save { repository.setQuietHours(it, enabled) }

    fun onQuietWindowChanged(start: LocalTime, end: LocalTime) =
        save { repository.setQuietWindow(it, start, end) }

    private fun save(block: suspend (userId: String) -> Unit) {
        viewModelScope.launch {
            val userId = accounts.account.first()?.userId ?: return@launch
            try {
                block(userId)
                reminders.reschedule()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                eventChannel.trySend(NotificationsEvent.SaveFailed(error.toLoadError()))
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
