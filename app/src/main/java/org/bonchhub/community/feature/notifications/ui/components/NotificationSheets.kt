package org.bonchhub.community.feature.notifications.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchCheckRow
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.notifications.NotificationPreferences
import org.bonchhub.community.core.ui.LocalHaptics
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val TIME_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun timeLabel(time: LocalTime): String = time.format(TIME_LABEL)

@Composable
fun weekdayLabel(day: DayOfWeek): String =
    day.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("ru-RU"))
        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru-RU")) }

@Composable
fun ReminderOffsetSheet(
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current

    BonchModalSheet(onDismissRequest = onDismiss) {
        SheetColumn(title = stringResource(R.string.notifications_lesson_reminder_offset)) {
            BonchListSection {
                val choices = NotificationPreferences.LESSON_REMINDER_CHOICES
                choices.forEachIndexed { index, minutes ->
                    BonchCheckRow(
                        shape = BonchListDefaults.rowShape(index = index, count = choices.size),
                        checked = minutes == selected,
                        onCheckedChange = { checked ->
                            if (checked) {
                                haptics.tick()
                                onSelect(minutes)
                                onDismiss()
                            }
                        },
                    ) {
                        BonchRowText(
                            title = pluralStringResource(
                                R.plurals.notifications_minutes_before,
                                minutes,
                                minutes,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeSheet(
    title: String,
    selected: LocalTime,
    onSelect: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = selected.hour,
        initialMinute = selected.minute,
        is24Hour = true,
    )

    BonchModalSheet(onDismissRequest = onDismiss) {
        SheetColumn(title = title) {
            TimePicker(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
            ConfirmRow(
                onCancel = onDismiss,
                onConfirm = {
                    onSelect(state.selection())
                    onDismiss()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekSummarySheet(
    day: DayOfWeek,
    time: LocalTime,
    onDaySelect: (DayOfWeek) -> Unit,
    onTimeSelect: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    var chosenDay by remember { mutableStateOf(day) }
    val state = rememberTimePickerState(
        initialHour = time.hour,
        initialMinute = time.minute,
        is24Hour = true,
    )

    BonchModalSheet(onDismissRequest = onDismiss) {
        SheetColumn(title = stringResource(R.string.notifications_week_summary_when)) {
            BonchListSection(footer = stringResource(R.string.notifications_week_summary_footer)) {
                val days = DayOfWeek.entries
                days.forEachIndexed { index, candidate ->
                    BonchCheckRow(
                        shape = BonchListDefaults.rowShape(index = index, count = days.size),
                        checked = candidate == chosenDay,
                        onCheckedChange = { checked ->
                            if (checked) {
                                haptics.tick()
                                chosenDay = candidate
                            }
                        },
                    ) {
                        BonchRowText(title = weekdayLabel(candidate))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            TimePicker(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
            ConfirmRow(
                onCancel = onDismiss,
                onConfirm = {
                    if (chosenDay != day) onDaySelect(chosenDay)
                    val chosenTime = state.selection()
                    if (chosenTime != time) onTimeSelect(chosenTime)
                    onDismiss()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuietHoursSheet(
    start: LocalTime,
    end: LocalTime,
    onConfirm: (LocalTime, LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    var editingEnd by remember { mutableStateOf(false) }
    val startState = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    val endState = rememberTimePickerState(end.hour, end.minute, is24Hour = true)

    BonchModalSheet(onDismissRequest = onDismiss) {
        SheetColumn(title = stringResource(R.string.notifications_quiet_window)) {
            Text(
                text = stringResource(
                    if (editingEnd) R.string.notifications_quiet_until else R.string.notifications_quiet_from,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            TimePicker(
                state = if (editingEnd) endState else startState,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(8.dp))
            if (editingEnd) {
                ConfirmRow(
                    onCancel = { editingEnd = false },
                    cancelLabel = stringResource(R.string.action_back),
                    onConfirm = {
                        onConfirm(startState.selection(), endState.selection())
                        onDismiss()
                    },
                )
            } else {
                ConfirmRow(
                    onCancel = onDismiss,
                    onConfirm = { editingEnd = true },
                    confirmLabel = stringResource(R.string.action_next),
                )
            }
        }
    }
}

@Composable
private fun SheetColumn(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun ColumnScope.ConfirmRow(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    cancelLabel: String = stringResource(R.string.action_cancel),
    confirmLabel: String = stringResource(R.string.action_save),
) {
    Row(
        modifier = Modifier.align(Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onCancel) { Text(cancelLabel) }
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = onConfirm) { Text(confirmLabel) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun TimePickerState.selection(): LocalTime = LocalTime.of(hour, minute)
