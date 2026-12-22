package org.bonchhub.community.feature.notifications.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.notifications.BonchNotificationChannel
import org.bonchhub.community.core.notifications.NotificationPreferences
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.notifications.ui.components.NotificationPermissionBanner
import org.bonchhub.community.feature.notifications.ui.components.QuietHoursSheet
import org.bonchhub.community.feature.notifications.ui.components.ReminderOffsetSheet
import org.bonchhub.community.feature.notifications.ui.components.WeekSummarySheet
import org.bonchhub.community.feature.notifications.ui.components.rememberNotificationPermission
import org.bonchhub.community.feature.notifications.ui.components.timeLabel
import org.bonchhub.community.feature.notifications.ui.components.weekdayLabel
import java.time.LocalTime

@Composable
fun NotificationsRoute(
    onBack: () -> Unit,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val networkMessage = stringResource(R.string.state_save_failed_network)
    val unknownMessage = stringResource(R.string.state_save_failed_unknown)

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is NotificationsEvent.SaveFailed -> snackbarHostState.showSnackbar(
                    when (event.error) {
                        LoadError.NETWORK -> networkMessage
                        else -> unknownMessage
                    },
                )
            }
        }
    }

    val permission = rememberNotificationPermission(
        onResult = viewModel::onPermissionResult,
        onReturnedFromSettings = viewModel::onScreenResumed,
    )

    NotificationsScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onFixPermission = permission::request,
        callbacks = remember(viewModel) { NotificationsCallbacks(viewModel) },
    )
}

@androidx.compose.runtime.Stable
class NotificationsCallbacks(private val viewModel: NotificationsViewModel) {
    val onAllEnabled: (Boolean) -> Unit = viewModel::onAllEnabledChanged
    val onLessonReminder: (Boolean) -> Unit = viewModel::onLessonReminderChanged
    val onLessonReminderMinutes: (Int) -> Unit = viewModel::onLessonReminderMinutesChanged
    val onScheduleChanges: (Boolean) -> Unit = viewModel::onScheduleChangesChanged
    val onCabinetMessages: (Boolean) -> Unit = viewModel::onCabinetMessagesChanged
    val onNewGrades: (Boolean) -> Unit = viewModel::onNewGradesChanged
    val onAttestations: (Boolean) -> Unit = viewModel::onAttestationsChanged
    val onGroupFiles: (Boolean) -> Unit = viewModel::onGroupFilesChanged
    val onElectives: (Boolean) -> Unit = viewModel::onElectivesChanged
    val onTeacherSurvey: (Boolean) -> Unit = viewModel::onTeacherSurveyChanged
    val onAutoAttendance: (Boolean) -> Unit = viewModel::onAutoAttendanceChanged
    val onMessengerMessages: (Boolean) -> Unit = viewModel::onMessengerMessagesChanged
    val onShowMessageText: (Boolean) -> Unit = viewModel::onShowMessageTextChanged
    val onReviewReplies: (Boolean) -> Unit = viewModel::onReviewRepliesChanged
    val onWallPosts: (Boolean) -> Unit = viewModel::onWallPostsChanged
    val onWallComments: (Boolean) -> Unit = viewModel::onWallCommentsChanged
    val onGroupAnnouncements: (Boolean) -> Unit = viewModel::onGroupAnnouncementsChanged
    val onGroupHomework: (Boolean) -> Unit = viewModel::onGroupHomeworkChanged
    val onDating: (Boolean) -> Unit = viewModel::onDatingChanged
    val onSocialFollows: (Boolean) -> Unit = viewModel::onSocialFollowsChanged
    val onSuggestionStatus: (Boolean) -> Unit = viewModel::onSuggestionStatusChanged
    val onDaySummary: (Boolean) -> Unit = viewModel::onDaySummaryChanged
    val onDaySummaryTime: (LocalTime) -> Unit = viewModel::onDaySummaryTimeChanged
    val onWeekSummary: (Boolean) -> Unit = viewModel::onWeekSummaryChanged
    val onWeekSummaryDay: (java.time.DayOfWeek) -> Unit = viewModel::onWeekSummaryDayChanged
    val onWeekSummaryTime: (LocalTime) -> Unit = viewModel::onWeekSummaryTimeChanged
    val onQuietHours: (Boolean) -> Unit = viewModel::onQuietHoursChanged
    val onQuietWindow: (LocalTime, LocalTime) -> Unit = viewModel::onQuietWindowChanged
}

@Composable
fun NotificationsScreen(
    uiState: NotificationsUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onFixPermission: () -> Unit,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    var editingOffset by rememberSaveable { mutableStateOf(false) }
    var editingQuietHours by rememberSaveable { mutableStateOf(false) }
    var editingWeekSummary by rememberSaveable { mutableStateOf(false) }
    var editingDayTime by rememberSaveable { mutableStateOf(false) }

    SectionPage(
        title = stringResource(R.string.profile_notifications),
        onBack = onBack,
        content = uiState.preferences,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        snackbarHostState = snackbarHostState,
        emptyIcon = BonchIcons.Notifications,
        emptyTitle = stringResource(R.string.notifications_empty_title),
        emptyBody = stringResource(R.string.notifications_empty_body),
        skeleton = { SectionSkeleton(rows = 5) },
    ) { preferences ->
        if (!uiState.isSystemPermissionGranted) {
            item(key = "permission") {
                NotificationPermissionBanner(
                    onFix = {
                        haptics.tick()
                        onFixPermission()
                    },
                )
            }
        }

        item(key = "master") {
            BonchListSection(footer = stringResource(R.string.notifications_master_footer)) {
                SwitchRow(
                    icon = BonchIcons.Notifications,
                    accent = accents.red,
                    title = stringResource(R.string.notifications_master),
                    subtitle = stringResource(R.string.notifications_master_subtitle),
                    checked = preferences.allEnabled,
                    shape = BonchListDefaults.RowShape,
                    onCheckedChange = {
                        haptics.toggle(it)
                        callbacks.onAllEnabled(it)
                    },
                )
            }
        }

        item(key = "details") {
            AnimatedVisibility(
                visible = preferences.allEnabled,
                enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
                exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
            ) {
                Column {
                    LessonsSection(
                        preferences = preferences,
                        callbacks = callbacks,
                        onOpenOffset = { editingOffset = true },
                    )
                    CabinetSection(preferences, callbacks)
                    MessagesSection(preferences, callbacks)
                    ReviewsSection(preferences, callbacks)
                    WallSection(preferences, callbacks)
                    FriendsSection(preferences, callbacks)
                    if (BonchNotificationChannel.DATING.isAvailable) DatingSection(preferences, callbacks)
                    GroupBoardSection(preferences, callbacks)
                    SummariesSection(
                        preferences = preferences,
                        callbacks = callbacks,
                        onOpenDayTime = { editingDayTime = true },
                        onOpenWeek = { editingWeekSummary = true },
                    )
                    QuietHoursSection(
                        preferences = preferences,
                        callbacks = callbacks,
                        onOpenWindow = { editingQuietHours = true },
                    )
                }
            }
        }

        if (!uiState.isRemoteAvailable) {
            item(key = "no-remote") {
                Text(
                    text = stringResource(R.string.notifications_remote_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
                )
            }
        }
    }

    if (editingOffset) {
        ReminderOffsetSheet(
            selected = uiState.preferences?.lessonReminderMinutes ?: 0,
            onSelect = callbacks.onLessonReminderMinutes,
            onDismiss = { editingOffset = false },
        )
    }
    if (editingDayTime) {
        org.bonchhub.community.feature.notifications.ui.components.TimeSheet(
            title = stringResource(R.string.notifications_day_summary_time),
            selected = uiState.preferences?.daySummaryTime ?: LocalTime.MIDNIGHT,
            onSelect = callbacks.onDaySummaryTime,
            onDismiss = { editingDayTime = false },
        )
    }
    if (editingWeekSummary) {
        WeekSummarySheet(
            day = uiState.preferences?.weekSummaryDay ?: java.time.DayOfWeek.SATURDAY,
            time = uiState.preferences?.weekSummaryTime ?: LocalTime.MIDNIGHT,
            onDaySelect = callbacks.onWeekSummaryDay,
            onTimeSelect = callbacks.onWeekSummaryTime,
            onDismiss = { editingWeekSummary = false },
        )
    }
    if (editingQuietHours) {
        QuietHoursSheet(
            start = uiState.preferences?.quietStart ?: LocalTime.MIDNIGHT,
            end = uiState.preferences?.quietEnd ?: LocalTime.MIDNIGHT,
            onConfirm = callbacks.onQuietWindow,
            onDismiss = { editingQuietHours = false },
        )
    }
}

@Composable
private fun LessonsSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
    onOpenOffset: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current
    val rows = if (preferences.lessonReminder) 3 else 2

    BonchListSection(
        header = stringResource(R.string.notifications_section_lessons),
        footer = stringResource(R.string.notifications_lessons_footer),
    ) {
        SwitchRow(
            icon = BonchIcons.NotificationsActive,
            accent = accents.orange,
            title = stringResource(R.string.notifications_lesson_reminder),
            subtitle = stringResource(R.string.notifications_lesson_reminder_subtitle),
            checked = preferences.lessonReminder,
            shape = BonchListDefaults.rowShape(index = 0, count = rows),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onLessonReminder(it)
            },
        )
        if (preferences.lessonReminder) {
            ValueRow(
                icon = BonchIcons.Schedule,
                accent = accents.orange,
                title = stringResource(R.string.notifications_lesson_reminder_offset),
                value = pluralStringResource(
                    R.plurals.notifications_minutes_before,
                    preferences.lessonReminderMinutes,
                    preferences.lessonReminderMinutes,
                ),
                shape = BonchListDefaults.rowShape(index = 1, count = rows),
                onClick = onOpenOffset,
            )
        }
        SwitchRow(
            icon = BonchIcons.History,
            accent = accents.blue,
            title = stringResource(R.string.notifications_schedule_changes),
            subtitle = stringResource(R.string.notifications_schedule_changes_subtitle),
            checked = preferences.scheduleChanges,
            shape = BonchListDefaults.rowShape(index = rows - 1, count = rows),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onScheduleChanges(it)
            },
        )
    }
}

@Composable
private fun CabinetSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    BonchListSection(
        header = stringResource(R.string.notifications_section_cabinet),
        footer = stringResource(R.string.notifications_cabinet_footer),
    ) {
        SwitchRow(
            icon = BonchIcons.Chat,
            accent = accents.green,
            title = stringResource(R.string.notifications_cabinet_messages),
            subtitle = stringResource(R.string.notifications_cabinet_messages_subtitle),
            checked = preferences.cabinetMessages,
            shape = BonchListDefaults.rowShape(index = 0, count = 7),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onCabinetMessages(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.Grade,
            accent = accents.purple,
            title = stringResource(R.string.notifications_new_grades),
            subtitle = stringResource(R.string.notifications_new_grades_subtitle),
            checked = preferences.newGrades,
            shape = BonchListDefaults.rowShape(index = 1, count = 7),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onNewGrades(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.FactCheck,
            accent = accents.indigo,
            title = stringResource(R.string.notifications_attestations),
            subtitle = stringResource(R.string.notifications_attestations_subtitle),
            checked = preferences.attestations,
            shape = BonchListDefaults.rowShape(index = 2, count = 7),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onAttestations(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.Folder,
            accent = accents.teal,
            title = stringResource(R.string.notifications_group_files),
            subtitle = stringResource(R.string.notifications_group_files_subtitle),
            checked = preferences.groupFiles,
            shape = BonchListDefaults.rowShape(index = 3, count = 7),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onGroupFiles(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.TouchApp,
            accent = accents.blue,
            title = stringResource(R.string.menu_electives),
            subtitle = stringResource(R.string.notifications_electives_subtitle),
            checked = preferences.electives,
            shape = BonchListDefaults.rowShape(index = 4, count = 7),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onElectives(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.HowToReg,
            accent = accents.orange,
            title = stringResource(R.string.menu_teacher_survey),
            subtitle = stringResource(R.string.notifications_teacher_survey_subtitle),
            checked = preferences.teacherSurvey,
            shape = BonchListDefaults.rowShape(index = 5, count = 7),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onTeacherSurvey(it)
            },
        )
        SwitchRow(
            icon = Icons.Default.CheckCircle,
            accent = accents.green,
            title = stringResource(R.string.notifications_auto_attendance),
            subtitle = stringResource(R.string.notifications_auto_attendance_subtitle),
            checked = preferences.autoAttendance,
            shape = BonchListDefaults.rowShape(index = 6, count = 7),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onAutoAttendance(it)
            },
        )
    }
}

@Composable
private fun MessagesSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    BonchListSection(
        header = stringResource(R.string.notifications_section_messages),
        footer = stringResource(R.string.notifications_messages_footer),
    ) {
        SwitchRow(
            icon = BonchIcons.Forum,
            accent = accents.cyan,
            title = stringResource(R.string.notifications_messenger),
            subtitle = stringResource(R.string.notifications_messenger_subtitle),
            checked = preferences.messengerMessages,
            shape = BonchListDefaults.rowShape(index = 0, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onMessengerMessages(it)
            },
        )
        SwitchRow(
            icon = if (preferences.showMessageText) BonchIcons.Visibility else BonchIcons.VisibilityOff,
            accent = accents.pink,
            title = stringResource(R.string.notifications_show_text),
            subtitle = stringResource(R.string.notifications_show_text_subtitle),
            checked = preferences.showMessageText,
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onShowMessageText(it)
            },
        )
    }
}

@Composable
private fun ReviewsSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    BonchListSection(header = stringResource(R.string.notifications_section_reviews)) {
        SwitchRow(
            icon = BonchIcons.People,
            accent = accents.orange,
            title = stringResource(R.string.notifications_review_replies),
            subtitle = stringResource(R.string.notifications_review_replies_subtitle),
            checked = preferences.reviewReplies,
            shape = BonchListDefaults.rowShape(index = 0, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onReviewReplies(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.Lightbulb,
            accent = accents.pink,
            title = stringResource(R.string.notifications_suggestion_status),
            subtitle = stringResource(R.string.notifications_suggestion_status_subtitle),
            checked = preferences.suggestionStatus,
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onSuggestionStatus(it)
            },
        )
    }
}

@Composable
private fun WallSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    BonchListSection(header = stringResource(R.string.notifications_section_wall)) {
        SwitchRow(
            icon = BonchIcons.Notes,
            accent = accents.blue,
            title = stringResource(R.string.notifications_wall_posts),
            subtitle = stringResource(R.string.notifications_wall_posts_subtitle),
            checked = preferences.wallPosts,
            shape = BonchListDefaults.rowShape(index = 0, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onWallPosts(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.Forum,
            accent = accents.green,
            title = stringResource(R.string.notifications_wall_comments),
            subtitle = stringResource(R.string.notifications_wall_comments_subtitle),
            checked = preferences.wallComments,
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onWallComments(it)
            },
        )
    }
}

@Composable
private fun FriendsSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    BonchListSection(header = stringResource(R.string.notifications_section_friends)) {
        SwitchRow(
            icon = BonchIcons.PersonAdd,
            accent = accents.green,
            title = stringResource(R.string.notifications_social_follows),
            subtitle = stringResource(R.string.notifications_social_follows_subtitle),
            checked = preferences.socialFollows,
            shape = BonchListDefaults.RowShape,
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onSocialFollows(it)
            },
        )
    }
}

@Composable
private fun DatingSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    BonchListSection(header = stringResource(R.string.notifications_section_dating)) {
        SwitchRow(
            icon = Icons.Filled.Favorite,
            accent = accents.pink,
            title = stringResource(R.string.notifications_dating),
            subtitle = stringResource(R.string.notifications_dating_subtitle),
            checked = preferences.dating,
            shape = BonchListDefaults.RowShape,
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onDating(it)
            },
        )
    }
}

@Composable
private fun GroupBoardSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current

    BonchListSection(header = stringResource(R.string.notifications_section_group)) {
        SwitchRow(
            icon = BonchIcons.Campaign,
            accent = accents.indigo,
            title = stringResource(R.string.notifications_group_announcements),
            subtitle = stringResource(R.string.notifications_group_announcements_subtitle),
            checked = preferences.groupAnnouncements,
            shape = BonchListDefaults.rowShape(index = 0, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onGroupAnnouncements(it)
            },
        )
        SwitchRow(
            icon = BonchIcons.MenuBook,
            accent = accents.blue,
            title = stringResource(R.string.notifications_group_homework),
            subtitle = stringResource(R.string.notifications_group_homework_subtitle),
            checked = preferences.groupHomework,
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onGroupHomework(it)
            },
        )
    }
}

@Composable
private fun SummariesSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
    onOpenDayTime: () -> Unit,
    onOpenWeek: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current
    val rows = 2 + (if (preferences.daySummary) 1 else 0) + (if (preferences.weekSummary) 1 else 0)
    var index = 0

    BonchListSection(
        header = stringResource(R.string.notifications_section_summaries),
        footer = stringResource(R.string.notifications_summaries_footer),
    ) {
        SwitchRow(
            icon = BonchIcons.Summarize,
            accent = accents.blue,
            title = stringResource(R.string.notifications_day_summary),
            subtitle = stringResource(R.string.notifications_day_summary_subtitle),
            checked = preferences.daySummary,
            shape = BonchListDefaults.rowShape(index = index++, count = rows),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onDaySummary(it)
            },
        )
        if (preferences.daySummary) {
            ValueRow(
                icon = BonchIcons.Schedule,
                accent = accents.blue,
                title = stringResource(R.string.notifications_day_summary_time),
                value = timeLabel(preferences.daySummaryTime),
                shape = BonchListDefaults.rowShape(index = index++, count = rows),
                onClick = onOpenDayTime,
            )
        }
        SwitchRow(
            icon = BonchIcons.MenuBook,
            accent = accents.indigo,
            title = stringResource(R.string.notifications_week_summary),
            subtitle = stringResource(R.string.notifications_week_summary_subtitle),
            checked = preferences.weekSummary,
            shape = BonchListDefaults.rowShape(index = index++, count = rows),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onWeekSummary(it)
            },
        )
        if (preferences.weekSummary) {
            ValueRow(
                icon = BonchIcons.Schedule,
                accent = accents.indigo,
                title = stringResource(R.string.notifications_week_summary_when),
                value = stringResource(
                    R.string.notifications_week_summary_value,
                    weekdayLabel(preferences.weekSummaryDay),
                    timeLabel(preferences.weekSummaryTime),
                ),
                shape = BonchListDefaults.rowShape(index = index, count = rows),
                onClick = onOpenWeek,
            )
        }
    }
}

@Composable
private fun QuietHoursSection(
    preferences: NotificationPreferences,
    callbacks: NotificationsCallbacks,
    onOpenWindow: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current
    val rows = if (preferences.quietHours) 2 else 1

    BonchListSection(
        header = stringResource(R.string.notifications_section_quiet),
        footer = stringResource(R.string.notifications_quiet_footer),
    ) {
        SwitchRow(
            icon = BonchIcons.Bedtime,
            accent = accents.purple,
            title = stringResource(R.string.notifications_quiet),
            subtitle = stringResource(R.string.notifications_quiet_subtitle),
            checked = preferences.quietHours,
            shape = BonchListDefaults.rowShape(index = 0, count = rows),
            onCheckedChange = {
                haptics.toggle(it)
                callbacks.onQuietHours(it)
            },
        )
        if (preferences.quietHours) {
            ValueRow(
                icon = BonchIcons.Schedule,
                accent = accents.purple,
                title = stringResource(R.string.notifications_quiet_window),
                value = stringResource(
                    R.string.notifications_quiet_window_value,
                    timeLabel(preferences.quietStart),
                    timeLabel(preferences.quietEnd),
                ),
                shape = BonchListDefaults.rowShape(index = 1, count = rows),
                onClick = onOpenWindow,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    subtitle: String,
    checked: Boolean,
    shape: Shape,
    onCheckedChange: (Boolean) -> Unit,
) {
    BonchSwitchRow(shape = shape, checked = checked, onCheckedChange = onCheckedChange) {
        BonchRowIcon(icon = icon, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = title, subtitle = subtitle, titleMaxLines = 1)
    }
}

@Composable
private fun ValueRow(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    value: String,
    shape: Shape,
    onClick: () -> Unit,
) {
    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(icon = icon, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = title, titleMaxLines = 1)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
