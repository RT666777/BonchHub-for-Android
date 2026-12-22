package org.bonchhub.community.feature.schedule.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.time.parseLessonTime
import org.bonchhub.community.core.ui.formatDayHeading
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.core.ui.formatShortWeekday
import org.bonchhub.community.feature.schedule.domain.model.ChangedLesson
import org.bonchhub.community.feature.schedule.domain.model.LessonField
import org.bonchhub.community.feature.schedule.domain.model.LessonFieldDiff
import org.bonchhub.community.feature.schedule.domain.model.LessonSlot
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChange
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeDay
import org.bonchhub.community.feature.schedule.domain.model.ScheduleChangeKind
import java.time.Instant
import java.time.LocalDate

private const val META_SEPARATOR = " · "

private const val DIFF_ARROW = "  →  "

private val KindIconSize = 16.dp

private val SlotIconSize = 14.dp

private val NewDotSize = 8.dp

@Composable
fun ScheduleChangesRoute(
    onBack: () -> Unit,
    viewModel: ScheduleChangesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ScheduleChangesScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )
}

@Composable
fun ScheduleChangesScreen(
    uiState: ScheduleChangesUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
) {
    val sections = uiState.days?.map { day ->
        ChangeDaySection(heading = dayHeading(day.date, uiState.today), day = day)
    }

    SectionPage(
        title = stringResource(R.string.schedule_changes_title),
        onBack = onBack,
        content = sections,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        isEmpty = { it.isEmpty() },
        emptyIcon = if (uiState.hasGroup) Icons.Default.CheckCircle else BonchIcons.People,
        emptyTitle = stringResource(
            if (uiState.hasGroup) {
                R.string.schedule_changes_empty_title
            } else {
                R.string.schedule_changes_no_group_title
            },
        ),
        emptyBody = stringResource(
            if (uiState.hasGroup) {
                R.string.schedule_changes_empty_body
            } else {
                R.string.schedule_changes_no_group_body
            },
        ),
    ) { days ->
        days.forEach { section ->
            bonchListSection(
                items = section.day.changes,
                sectionKey = section.key,
                key = ScheduleChange::id,
                header = section.heading,
            ) { change, shape ->
                ScheduleChangeCard(
                    change = change,
                    shape = shape,
                    isNew = change.isNewSince(uiState.newSince),
                )
            }
        }

        item(key = "note", contentType = "note") {
            BonchSectionFooter(
                text = stringResource(R.string.schedule_changes_note),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Immutable
private data class ChangeDaySection(val heading: String, val day: ScheduleChangeDay) {
    val key: String get() = day.date?.toString() ?: "undated"
}

@Composable
private fun ScheduleChangeCard(
    change: ScheduleChange,
    shape: Shape,
    isNew: Boolean,
) {
    BonchListRow(shape = shape) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KindLine(change = change, isNew = isNew)
            SubjectLine(change = change)
            SlotLine(change = change)
            ChangeDetails(change = change)
        }
    }
}

@Composable
private fun KindLine(change: ScheduleChange, isNew: Boolean) {
    val accent = change.kind.accent()
    val newLabel = stringResource(R.string.schedule_changes_new)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = change.kind.icon(),
            contentDescription = null,
            tint = accent.accent,
            modifier = Modifier.size(KindIconSize),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(change.kindLabelRes()),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = accent.accent,
        )
        if (isNew) {
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(NewDotSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .semantics { contentDescription = newLabel },
            )
        }
    }
}

@Composable
private fun SubjectLine(change: ScheduleChange) {
    val subjectDiff = change.diffs.firstOrNull { it.field == LessonField.SUBJECT }

    if (subjectDiff != null) {
        Text(
            text = diffText(before = subjectDiff.before, after = subjectDiff.after),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }

    val isGone = change.kind == ScheduleChangeKind.REMOVED
    Text(
        text = change.subject.ifBlank { stringResource(R.string.schedule_changes_unknown_subject) },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        textDecoration = if (isGone) TextDecoration.LineThrough else null,
        color = if (isGone) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SlotLine(change: ScheduleChange) {
    val origin = change.origin
    val crossesDays = origin != null && origin.date != change.date

    if (origin != null) {
        Text(
            text = diffText(
                before = slotLabel(origin, withDay = crossesDays),
                after = slotLabel(change.slot, withDay = crossesDays),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }

    val label = slotLabel(change.slot, withDay = false)
    if (label.isEmpty()) return

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = BonchIcons.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SlotIconSize),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChangeDetails(change: ScheduleChange) {
    val fields = change.diffs.filterNot { it.field == LessonField.SUBJECT }

    if (fields.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fields.forEach { DiffRow(diff = it) }
        }
        return
    }

    LessonLine(
        lesson = change.after ?: change.before,
        isGone = change.kind == ScheduleChangeKind.REMOVED,
    )
}

@Composable
private fun LessonLine(lesson: ChangedLesson?, isGone: Boolean) {
    if (lesson == null) return
    val details = buildList {
        if (lesson.teacher.isNotBlank()) add(lesson.teacher)
        if (lesson.room.isNotBlank()) add(stringResource(R.string.schedule_changes_room, lesson.room))
        if (lesson.rawType.isNotBlank()) add(lesson.rawType)
    }
    if (details.isEmpty()) return

    Text(
        text = details.joinToString(META_SEPARATOR),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textDecoration = if (isGone) TextDecoration.LineThrough else null,
    )
}

@Composable
private fun DiffRow(diff: LessonFieldDiff) {
    Column {
        Text(
            text = stringResource(diff.field.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline,
        )
        Text(
            text = diffText(before = diff.before, after = diff.after),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun diffText(before: String, after: String): AnnotatedString {
    val missing = stringResource(R.string.schedule_changes_field_missing)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val emphasis = MaterialTheme.colorScheme.onSurface

    return remember(before, after, missing, muted, emphasis) {
        buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = muted,
                    textDecoration = if (before.isNotBlank()) TextDecoration.LineThrough else null,
                ),
            ) {
                append(before.ifBlank { missing })
            }
            withStyle(SpanStyle(color = muted)) { append(DIFF_ARROW) }
            withStyle(SpanStyle(color = emphasis, fontWeight = FontWeight.Medium)) {
                append(after.ifBlank { missing })
            }
        }
    }
}

@Composable
private fun slotLabel(slot: LessonSlot, withDay: Boolean): String = buildList {
    if (withDay && slot.date != null) add(formatShortWeekday(slot.date))
    if (slot.pairNumber.isNotBlank()) {
        add(stringResource(R.string.schedule_changes_pair, slot.pairNumber))
    }
    slotTime(slot.timeStart)?.let(::add)
}.joinToString(META_SEPARATOR)

private fun slotTime(raw: String): String? {
    val text = raw.trim().ifEmpty { return null }
    return parseLessonTime(text)?.formatTime() ?: text
}

@Composable
private fun dayHeading(date: LocalDate?, today: LocalDate): String {
    if (date == null) return stringResource(R.string.schedule_changes_day_undated)

    return when (date) {
        today -> stringResource(R.string.schedule_changes_day_today, formatDayMonth(date))
        today.plusDays(1) -> stringResource(R.string.schedule_changes_day_tomorrow, formatDayMonth(date))
        today.minusDays(1) -> stringResource(R.string.schedule_changes_day_yesterday, formatDayMonth(date))
        else -> formatDayHeading(date)
    }
}

private fun ScheduleChange.isNewSince(instant: Instant?): Boolean =
    instant != null && detectedAt?.isAfter(instant) == true

@Composable
private fun ScheduleChangeKind.accent(): AccentColors {
    val palette = LocalAccentPalette.current
    return when (this) {
        ScheduleChangeKind.ADDED -> palette.green
        ScheduleChangeKind.REMOVED -> palette.red
        ScheduleChangeKind.REPLACED -> palette.orange
        ScheduleChangeKind.MOVED -> palette.blue
        ScheduleChangeKind.OTHER -> palette.purple
    }
}

@Composable
private fun ScheduleChangeKind.icon(): ImageVector = when (this) {
    ScheduleChangeKind.ADDED -> Icons.Default.Add
    ScheduleChangeKind.REMOVED -> BonchIcons.Remove
    ScheduleChangeKind.REPLACED -> BonchIcons.SwapHoriz
    ScheduleChangeKind.MOVED -> BonchIcons.Schedule
    ScheduleChangeKind.OTHER -> Icons.Default.Info
}

private fun ScheduleChange.kindLabelRes(): Int = when (kind) {
    ScheduleChangeKind.ADDED -> R.string.schedule_changes_kind_added
    ScheduleChangeKind.REMOVED -> R.string.schedule_changes_kind_removed
    ScheduleChangeKind.MOVED -> R.string.schedule_changes_kind_moved
    ScheduleChangeKind.REPLACED -> if (subjectChanged) {
        R.string.schedule_changes_kind_replaced
    } else {
        R.string.schedule_changes_kind_changed
    }
    ScheduleChangeKind.OTHER -> R.string.schedule_changes_kind_changed
}

private val LessonField.labelRes: Int
    get() = when (this) {
        LessonField.SUBJECT -> R.string.schedule_changes_field_subject
        LessonField.TEACHER -> R.string.schedule_changes_field_teacher
        LessonField.ROOM -> R.string.schedule_changes_field_room
        LessonField.TYPE -> R.string.schedule_changes_field_type
    }

@Composable
fun scheduleChangesBadgeDescription(count: Int): String =
    pluralStringResource(R.plurals.schedule_changes_badge, count, count)
