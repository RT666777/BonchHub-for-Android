package org.bonchhub.community.feature.calendarsync.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.rememberSheetCloser
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.calendarsync.data.CalendarSyncFailure
import org.bonchhub.community.feature.calendarsync.data.CalendarSyncPhase
import org.bonchhub.community.feature.calendarsync.data.DeviceCalendar
import org.bonchhub.community.feature.calendarsync.domain.CALENDAR_REMINDER_CHOICES
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.schedule.ui.components.labelRes
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarSyncRoute(
    onBack: () -> Unit,
    viewModel: CalendarSyncViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        viewModel.onPermissionResult(result.isNotEmpty() && result.values.all { it })
    }
    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                CalendarSyncEvent.RequestPermission -> permissions.launch(DeviceCalendar.CALENDAR_PERMISSIONS)
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }

    CalendarSyncScreen(
        uiState = uiState,
        onBack = onBack,
        onToggle = viewModel::onToggle,
        onDisable = viewModel::onDisable,
        onSyncNow = viewModel::onSyncNow,
        onReminderChanged = viewModel::onReminderChanged,
        onIncludesNotesChanged = viewModel::onIncludesNotesChanged,
    )
}

@Composable
fun CalendarSyncScreen(
    uiState: CalendarSyncUiState,
    onBack: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDisable: (removeCalendar: Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onReminderChanged: (Int?) -> Unit,
    onIncludesNotesChanged: (Boolean) -> Unit,
) {
    val haptics = LocalHaptics.current
    val accents = LocalAccentPalette.current
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var confirmingDisable by rememberSaveable { mutableStateOf(false) }
    var choosingReminder by rememberSaveable { mutableStateOf(false) }

    DetailScaffold(title = stringResource(R.string.calendar_sync_title), onBack = onBack) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
            ) {
                item(key = "hero") {
                    CalendarSyncHero(
                        today = uiState.today,
                        isEnabled = uiState.enabled,
                        sample = uiState.sample,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                item(key = "toggle") {
                    BonchListSection(
                        modifier = Modifier.padding(top = 4.dp),
                        footer = when {
                            uiState.groupName == null -> stringResource(R.string.calendar_sync_needs_group)
                            uiState.removedExternally && !uiState.enabled ->
                                stringResource(R.string.calendar_sync_removed_externally)
                            else -> null
                        },
                    ) {
                        BonchSwitchRow(
                            shape = BonchListDefaults.RowShape,
                            checked = uiState.enabled || uiState.isEnabling,
                            enabled = uiState.groupName != null && !uiState.isEnabling,
                            onCheckedChange = { on ->
                                haptics.toggle(on)
                                if (on) onToggle(true) else confirmingDisable = true
                            },
                        ) {
                            BonchRowIcon(
                                icon = Icons.Default.DateRange,
                                container = accents.red.container,
                                tint = accents.red.onContainer,
                            )
                            Spacer(Modifier.width(14.dp))
                            BonchRowText(title = stringResource(R.string.calendar_sync_toggle), titleMaxLines = 1)
                        }
                    }
                }

                item(key = "permission") {
                    UnfoldingSection(visible = uiState.needsPermission) {
                        BonchListSection(footer = stringResource(R.string.calendar_sync_permission_footer)) {
                            NavigationRow(
                                icon = Icons.Default.Warning,
                                accent = accents.orange,
                                title = stringResource(R.string.calendar_sync_permission_action),
                                shape = BonchListDefaults.RowShape,
                                onClick = { context.openAppSettings() },
                            )
                        }
                    }
                }

                item(key = "details") {
                    UnfoldingSection(visible = uiState.enabled) {
                        Column {
                            CalendarSection(
                                uiState = uiState,
                                onOpenCalendar = {
                                    haptics.tick()
                                    context.openCalendarApp()
                                },
                                onSyncNow = {
                                    haptics.tick()
                                    onSyncNow()
                                },
                            )
                            EventsSection(
                                uiState = uiState,
                                onChooseReminder = { choosingReminder = true },
                                onIncludesNotesChanged = {
                                    haptics.toggle(it)
                                    onIncludesNotesChanged(it)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmingDisable) {
        BonchActionSheet(
            title = stringResource(R.string.calendar_sync_disable_title),
            actions = listOf(
                BonchAction(
                    icon = Icons.Default.Delete,
                    label = stringResource(R.string.calendar_sync_disable_remove),
                    isDestructive = true,
                    onClick = { onDisable(true) },
                ),
                BonchAction(
                    icon = Icons.Default.Check,
                    label = stringResource(R.string.calendar_sync_disable_keep),
                    onClick = { onDisable(false) },
                ),
            ),
            onDismiss = { confirmingDisable = false },
        )
    }

    if (choosingReminder) {
        ReminderSheet(
            selected = uiState.reminderMinutes,
            onSelect = {
                haptics.tick()
                onReminderChanged(it)
            },
            onDismiss = { choosingReminder = false },
        )
    }
}

@Composable
private fun CalendarSection(
    uiState: CalendarSyncUiState,
    onOpenCalendar: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val accents = LocalAccentPalette.current
    val failure = (uiState.phase as? CalendarSyncPhase.Failed)?.reason

    BonchListSection(
        header = stringResource(R.string.calendar_sync_section_calendar),
        footer = if (uiState.showsGoogleHint && failure == null) stringResource(R.string.calendar_sync_google_hint) else null,
    ) {
        BonchListRow(shape = BonchListDefaults.rowShape(index = 0, count = 3)) {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(uiState.calendarColor)),
                )
            }
            Spacer(Modifier.width(14.dp))
            BonchRowText(
                title = uiState.calendarName
                    ?: listOfNotNull(stringResource(R.string.calendar_sync_calendar_prefix), uiState.groupName)
                        .joinToString(" "),
                subtitle = stringResource(R.string.calendar_sync_source),
                titleMaxLines = 1,
            )
            Spacer(Modifier.width(12.dp))
            AnimatedContent(
                targetState = uiState.phase == CalendarSyncPhase.Syncing,
                transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                label = "calendar-status",
            ) { syncing ->
                when {
                    syncing -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    uiState.hasSynced -> Text(
                        text = pluralStringResource(R.plurals.calendar_sync_lessons, uiState.eventCount, uiState.eventCount),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    else -> Spacer(Modifier.size(20.dp))
                }
            }
        }
        NavigationRow(
            icon = BonchIcons.OpenInNew,
            accent = accents.red,
            title = stringResource(R.string.calendar_sync_open),
            shape = BonchListDefaults.rowShape(index = 1, count = 3),
            onClick = onOpenCalendar,
        )
        NavigationRow(
            icon = Icons.Default.Refresh,
            accent = accents.blue,
            title = stringResource(R.string.calendar_sync_now),
            shape = BonchListDefaults.rowShape(index = 2, count = 3),
            enabled = uiState.phase != CalendarSyncPhase.Syncing,
            chevron = false,
            onClick = onSyncNow,
        )
    }

    UnfoldingSection(visible = failure != null) {
        val reason = rememberLastFailure(failure)
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(reason.messageRes()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun EventsSection(
    uiState: CalendarSyncUiState,
    onChooseReminder: () -> Unit,
    onIncludesNotesChanged: (Boolean) -> Unit,
) {
    val accents = LocalAccentPalette.current

    BonchListSection(header = stringResource(R.string.calendar_sync_section_events)) {
        BonchListRow(shape = BonchListDefaults.rowShape(index = 0, count = 2), onClick = onChooseReminder) {
            BonchRowIcon(
                icon = BonchIcons.NotificationsActive,
                container = accents.orange.container,
                tint = accents.orange.onContainer,
            )
            Spacer(Modifier.width(14.dp))
            BonchRowText(title = stringResource(R.string.calendar_sync_reminder), titleMaxLines = 1)
            Spacer(Modifier.width(12.dp))
            Text(
                text = reminderLabel(uiState.reminderMinutes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BonchSwitchRow(
            shape = BonchListDefaults.rowShape(index = 1, count = 2),
            checked = uiState.includesNotes,
            onCheckedChange = onIncludesNotesChanged,
        ) {
            BonchRowIcon(icon = BonchIcons.Notes, container = accents.teal.container, tint = accents.teal.onContainer)
            Spacer(Modifier.width(14.dp))
            BonchRowText(title = stringResource(R.string.calendar_sync_notes), titleMaxLines = 1)
        }
    }
}

@Composable
private fun ReminderSheet(
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        val closer = rememberSheetCloser()
        BonchSheetColumn(title = stringResource(R.string.calendar_sync_reminder)) {
            BonchChoiceSection(
                options = CALENDAR_REMINDER_CHOICES,
                selected = selected,
                label = { reminderLabel(it) },
                onSelect = { minutes ->
                    onSelect(minutes)
                    closer.closeThen(onDismiss)
                },
            )
        }
    }
}

@Composable
private fun reminderLabel(minutes: Int?): String = when (minutes) {
    null -> stringResource(R.string.calendar_sync_reminder_none)
    MINUTES_IN_HOUR -> stringResource(R.string.calendar_sync_reminder_hour)
    else -> stringResource(R.string.calendar_sync_reminder_minutes, minutes)
}

private const val MINUTES_IN_HOUR = 60

@Composable
private fun CalendarSyncHero(
    today: LocalDate,
    isEnabled: Boolean,
    sample: CalendarSample?,
    modifier: Modifier = Modifier,
) {
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CalendarLeaf(today = today, isEnabled = isEnabled)
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.calendar_sync_hero_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.calendar_sync_hero_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            EventPreview(sample = sample)
        }
    }
}

@Composable
private fun CalendarLeaf(today: LocalDate, isEnabled: Boolean) {
    val ruLocale = remember { Locale.forLanguageTag("ru-RU") }
    val badge = if (isEnabled) LocalAccentPalette.current.green.accent else MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.padding(end = 8.dp, bottom = 8.dp)) {
        Column(
            modifier = Modifier
                .size(76.dp)
                .shadow(elevation = 6.dp, shape = RoundedCornerShape(20.dp))
                .background(Color.White, RoundedCornerShape(20.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = today.dayOfWeek.getDisplayName(TextStyle.SHORT, ruLocale).uppercase(ruLocale),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = LEAF_RED,
            )
            Text(
                text = today.dayOfMonth.toString(),
                fontSize = 36.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Light,
                color = Color.Black,
            )
        }
        AnimatedContent(
            targetState = isEnabled,
            transitionSpec = {
                (scaleIn(BonchMotion.Effects, initialScale = 0.6f) + fadeIn(BonchMotion.Effects))
                    .togetherWith(scaleOut(BonchMotion.Effects, targetScale = 0.6f) + fadeOut(BonchMotion.Effects))
            },
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp),
            label = "calendar-badge",
        ) { enabled ->
            Box(
                modifier = Modifier.size(30.dp).background(Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Default.CheckCircle else Icons.Default.AddCircle,
                    contentDescription = null,
                    tint = badge,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun EventPreview(sample: CalendarSample?) {
    val type = sample?.type ?: LessonType.LECTURE
    val color = type.colors().accent
    val subject = sample?.subject ?: stringResource(R.string.calendar_sync_sample_subject)
    val title = if (type == LessonType.OTHER) {
        subject
    } else {
        "$subject · ${stringResource(type.labelRes).lowercase()}"
    }
    val detail = sample?.let { listOf(it.time, it.room).filter(String::isNotBlank).joinToString(" · ") }
        ?: stringResource(R.string.calendar_sync_sample_detail)
    val description = stringResource(R.string.calendar_sync_sample_description, title, detail)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(vertical = 10.dp, horizontal = 10.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NavigationRow(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    shape: Shape,
    onClick: () -> Unit,
    enabled: Boolean = true,
    chevron: Boolean = true,
) {
    BonchListRow(shape = shape, onClick = onClick.takeIf { enabled }) {
        BonchRowIcon(icon = icon, container = accent.container, tint = accent.onContainer, enabled = enabled)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = title,
            titleColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            titleMaxLines = 1,
        )
        if (chevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UnfoldingSection(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
    ) {
        content()
    }
}

@Composable
private fun rememberLastFailure(failure: CalendarSyncFailure?): CalendarSyncFailure {
    var last by remember { mutableStateOf(failure ?: CalendarSyncFailure.WRITE_FAILED) }
    if (failure != null) last = failure
    return last
}

private fun CalendarSyncFailure.messageRes(): Int = when (this) {
    CalendarSyncFailure.NO_PERMISSION -> R.string.calendar_sync_failed_permission
    CalendarSyncFailure.NO_GROUP -> R.string.calendar_sync_failed_group
    CalendarSyncFailure.CREATE_FAILED -> R.string.calendar_sync_failed_create
    CalendarSyncFailure.WRITE_FAILED -> R.string.calendar_sync_failed_write
}

private val LEAF_RED = Color(0xFFE53935)

private fun Context.openCalendarApp() {
    val now = System.currentTimeMillis()
    val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(now.toString()).build()
    try {
        startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.calendar_sync_no_app, Toast.LENGTH_SHORT).show()
    }
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
