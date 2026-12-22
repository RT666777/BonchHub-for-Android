package org.bonchhub.community.feature.semester.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.ui.formatDateWithWeekday
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.core.ui.formatShortWeekday
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.schedule.ui.formatTime
import org.bonchhub.community.feature.semester.domain.CourseRow
import org.bonchhub.community.feature.semester.domain.LessonRecord
import org.bonchhub.community.feature.semester.domain.SubjectCourse
import org.bonchhub.community.feature.semester.domain.UnplacedJournalDay
import org.bonchhub.community.feature.semester.domain.lessonsOn
import org.bonchhub.community.feature.semester.ui.components.CourseProgressRow
import org.bonchhub.community.feature.semester.ui.components.CourseRecordSummaryTiles
import org.bonchhub.community.feature.semester.ui.components.DayMarksBadge
import org.bonchhub.community.feature.semester.ui.components.LessonGrades
import org.bonchhub.community.feature.semester.ui.components.LessonPresenceMark
import org.bonchhub.community.feature.semester.ui.components.counted
import org.bonchhub.community.feature.semester.ui.components.pluralTitleRes
import org.bonchhub.community.feature.semester.ui.components.recordProvenance
import org.bonchhub.community.feature.semester.ui.components.spoken
import java.time.LocalDateTime

@Composable
fun SubjectCourseRoute(
    onBack: () -> Unit,
    viewModel: SubjectCourseViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }

    SubjectCourseScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )
}

@Composable
fun SubjectCourseScreen(
    uiState: SubjectCourseUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
) {
    SectionPage(
        title = stringResource(R.string.subject_course_title),
        onBack = onBack,
        content = uiState.course,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.FormatListNumbered,
        emptyTitle = stringResource(
            if (uiState.source.hasGroup == false) {
                R.string.semester_progress_no_group_title
            } else {
                R.string.subject_course_missing_title
            },
        ),
        emptyBody = stringResource(
            if (uiState.source.hasGroup == false) {
                R.string.semester_progress_no_group_body
            } else {
                R.string.subject_course_missing_body
            },
        ),
    ) { course ->
        val record = uiState.source.record?.takeIf { it.isShownFor(course) }

        item(key = "title") {
            Text(
                text = course.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                    .semantics { heading() },
            )
        }

        if (record != null) {
            item(key = "summary") {
                CourseRecordSummaryTiles(
                    summary = remember(record, course, uiState.now) { record.summary(course, uiState.now) },
                    showsAttendance = record.hasAttendanceData,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }

        course.rows.forEach { row ->
            item(key = row.kind.name) {
                RowSection(
                    course = course,
                    row = row,
                    now = uiState.now,
                    records = record?.lessons(course, row),
                )
            }
        }

        val unplaced = record?.unplacedDays(course).orEmpty()
        if (unplaced.isNotEmpty()) {
            item(key = "unplaced") {
                BonchListSection(
                    header = stringResource(R.string.semester_record_unplaced_header),
                    footer = stringResource(R.string.semester_record_unplaced_footer),
                ) {
                    unplaced.forEachIndexed { index, day ->
                        UnplacedRow(day, BonchListDefaults.rowShape(index, unplaced.size))
                    }
                }
            }
        }

        item(key = "provenance") {
            val counted = uiState.source.progress?.term?.title?.let { term ->
                stringResource(R.string.subject_course_provenance_term, term.lowercase())
            } ?: stringResource(R.string.subject_course_provenance)
            BonchSectionFooter(
                text = record?.let { "$counted ${recordProvenance(it)}" } ?: counted,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun RowSection(course: SubjectCourse, row: CourseRow, now: LocalDateTime, records: List<LessonRecord>?) {
    val next = row.next(after = now)
    val count = row.occurrences.size + 1

    BonchListSection(
        header = stringResource(row.kind.pluralTitleRes),
        footer = rowFooter(row, now),
    ) {
        BonchListRow(shape = BonchListDefaults.rowShape(0, count)) {
            CourseProgressRow(row = row, now = now, records = records)
        }
        row.occurrences.forEachIndexed { index, occurrence ->
            val day = occurrence.toLocalDate()
            val lessonRecord = records?.get(index)
            val dayMarks = lessonRecord?.sharedDayMarks.orEmpty()
                .takeIf { row.occurrences.first { it.toLocalDate() == day } == occurrence }
                .orEmpty()
            OccurrenceRow(
                number = index + 1,
                occurrence = occurrence,
                isPassed = !occurrence.isAfter(now),
                isNext = occurrence == next,
                row = row,
                record = lessonRecord,
                dayMarks = dayMarks,
                lessonsThatDay = if (dayMarks.isEmpty()) 0 else course.lessonsOn(day),
                shape = BonchListDefaults.rowShape(index + 1, count),
            )
        }
    }
}

@Composable
private fun OccurrenceRow(
    number: Int,
    occurrence: LocalDateTime,
    isPassed: Boolean,
    isNext: Boolean,
    row: CourseRow,
    record: LessonRecord?,
    dayMarks: List<String>,
    lessonsThatDay: Int,
    shape: Shape,
) {
    val accent = row.kind.lessonType.colors().accent
    val scheme = MaterialTheme.colorScheme
    val date = occurrence.toLocalDate()
    val day = "${formatShortWeekday(date)}, ${formatDayMonth(date)}"
    val time = occurrence.toLocalTime().formatTime()
    val nextLabel = stringResource(R.string.subject_course_next)
    val caption = when {
        dayMarks.isEmpty() -> null
        lessonsThatDay == 2 -> stringResource(R.string.semester_record_day_marks_two)
        else -> pluralStringResource(R.plurals.semester_record_day_marks, lessonsThatDay, lessonsThatDay)
    }
    val recordSpoken = record?.spoken(includesDayMarks = dayMarks.isNotEmpty()).orEmpty()
    val spoken = buildString {
        append("$number. $day, $time")
        if (isPassed) append(", ").append(stringResource(R.string.subject_course_passed_spoken))
        if (isNext) append(", ").append(nextLabel)
        if (recordSpoken.isNotEmpty()) append(", ").append(recordSpoken)
    }

    BonchListRow(
        shape = shape,
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
    ) {
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            color = if (isPassed) scheme.onSurfaceVariant else accent,
            modifier = Modifier.widthIn(min = 24.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = day,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isPassed) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 1,
            )
            if (isNext) {
                Text(
                    text = nextLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                )
            } else if (caption != null) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (record != null && record.grades.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            LessonGrades(record.grades)
        }
        if (dayMarks.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            DayMarksBadge(dayMarks)
        }
        if (record != null) {
            Spacer(Modifier.width(4.dp))
            LessonPresenceMark(record.presence)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = time,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun UnplacedRow(day: UnplacedJournalDay, shape: Shape) {
    val title = formatDateWithWeekday(day.day)
    BonchListRow(
        shape = shape,
        modifier = Modifier.clearAndSetSemantics { contentDescription = "$title, ${day.marks.joinToString(", ")}" },
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        LessonGrades(day.marks)
    }
}

@Composable
private fun rowFooter(row: CourseRow, now: LocalDateTime): String? {
    val remaining = row.remainingCount(now)
    val last = row.last?.toLocalDate() ?: return null
    return if (remaining > 0) {
        stringResource(R.string.subject_course_row_remaining, row.kind.counted(remaining), formatDayMonth(last))
    } else {
        stringResource(R.string.subject_course_row_finished, formatDayMonth(last))
    }
}
