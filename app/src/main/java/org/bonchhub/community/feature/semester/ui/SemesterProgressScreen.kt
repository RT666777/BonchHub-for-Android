package org.bonchhub.community.feature.semester.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.feature.semester.domain.SemesterProgress
import org.bonchhub.community.feature.semester.domain.SemesterRecord
import org.bonchhub.community.feature.semester.domain.SubjectCourse
import org.bonchhub.community.feature.semester.ui.components.CourseProgressRow
import org.bonchhub.community.feature.semester.ui.components.CourseRecordPills
import org.bonchhub.community.feature.semester.ui.components.recordProvenance
import java.time.LocalDateTime

@Composable
fun SemesterProgressRoute(
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    viewModel: SemesterProgressViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }

    SemesterProgressScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenCourse = onOpenCourse,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onOrderSelected = viewModel::onOrderSelected,
    )
}

@Composable
fun SemesterProgressScreen(
    uiState: SemesterProgressUiState,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOrderSelected: (Boolean) -> Unit,
) {
    var showsOrder by rememberSaveable { mutableStateOf(false) }
    val progress = uiState.source.progress
    val record = uiState.source.record
    val footerText = progress?.let { footer(it, record) }

    SectionPage(
        title = stringResource(R.string.semester_progress_title),
        onBack = onBack,
        content = progress,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.FormatListNumbered,
        emptyTitle = stringResource(
            if (uiState.source.hasGroup == false) {
                R.string.semester_progress_no_group_title
            } else {
                R.string.semester_progress_empty_title
            },
        ),
        emptyBody = stringResource(
            if (uiState.source.hasGroup == false) {
                R.string.semester_progress_no_group_body
            } else {
                R.string.semester_progress_empty_body
            },
        ),
        isEmpty = SemesterProgress::isEmpty,
        actions = {
            if (progress != null && !progress.isEmpty) {
                IconButton(onClick = { showsOrder = true }) {
                    Icon(
                        imageVector = BonchIcons.Sort,
                        contentDescription = stringResource(R.string.semester_progress_order),
                    )
                }
            }
        },
    ) { content ->
        bonchListSection(
            items = uiState.courses,
            sectionKey = "courses",
            key = { it.key },
            header = content.term?.title,
            footer = footerText,
        ) { course, shape ->
            CourseTile(
                course = course,
                now = uiState.now,
                showsTotal = content.coverage.isComplete,
                record = record,
                shape = shape,
                onClick = { onOpenCourse(course.key) },
            )
        }
    }

    if (showsOrder) {
        val haptics = LocalHaptics.current
        BonchModalSheet(onDismissRequest = { showsOrder = false }) {
            BonchSheetColumn(title = stringResource(R.string.semester_progress_order)) {
                BonchChoiceSection(
                    options = listOf(true, false),
                    selected = uiState.byDeadline,
                    label = { byDeadline ->
                        stringResource(
                            if (byDeadline) {
                                R.string.semester_progress_order_deadline
                            } else {
                                R.string.semester_progress_order_title
                            },
                        )
                    },
                    onSelect = { byDeadline ->
                        haptics.tick()
                        onOrderSelected(byDeadline)
                        showsOrder = false
                    },
                )
            }
        }
    }
}

@Composable
private fun CourseTile(
    course: SubjectCourse,
    now: LocalDateTime,
    showsTotal: Boolean,
    record: SemesterRecord?,
    shape: Shape,
    onClick: () -> Unit,
) {
    val summary = remember(record, course, now) {
        record?.takeIf { it.hasData(course) }?.summary(course, now)
    }
    val shown = record?.takeIf { it.isShownFor(course) }

    BonchListRow(shape = shape, onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column {
                Text(
                    text = course.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = deadline(course, now),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (summary != null && (summary.absences > 0 || summary.average != null)) {
                        Spacer(Modifier.width(8.dp))
                        CourseRecordPills(summary)
                    }
                }
            }
            course.rows.forEach { row ->
                CourseProgressRow(
                    row = row,
                    now = now,
                    showsTotal = showsTotal,
                    records = shown?.lessons(course, row),
                )
            }
        }
    }
}

@Composable
private fun deadline(course: SubjectCourse, now: LocalDateTime): String {
    val remaining = course.remainingCount(now)
    val last = course.lastOccurrence?.toLocalDate()
    return when {
        remaining > 0 && last != null -> stringResource(
            R.string.semester_course_ahead_until,
            pluralStringResource(R.plurals.semester_course_ahead, remaining, remaining),
            formatDayMonth(last),
        )
        remaining > 0 -> pluralStringResource(R.plurals.semester_course_ahead, remaining, remaining)
        last != null -> stringResource(R.string.semester_course_finished_on, formatDayMonth(last))
        else -> stringResource(R.string.semester_course_finished)
    }
}

@Composable
private fun footer(progress: SemesterProgress, record: SemesterRecord?): String {
    val counted = counting(progress)
    return if (record == null) counted else "$counted\n\n${recordProvenance(record)}"
}

@Composable
private fun counting(progress: SemesterProgress): String {
    val coverage = progress.coverage
    return if (coverage.isComplete) {
        stringResource(R.string.semester_progress_footer_complete)
    } else {
        stringResource(
            R.string.semester_progress_footer_partial,
            pluralStringResource(R.plurals.semester_weeks_known, coverage.weeksKnown, coverage.weeksKnown),
            coverage.weeksTotal,
        )
    }
}
