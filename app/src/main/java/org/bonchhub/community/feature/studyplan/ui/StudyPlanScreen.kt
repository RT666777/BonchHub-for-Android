package org.bonchhub.community.feature.studyplan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.ControlFormBadge
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.accent
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatUpdatedAt
import org.bonchhub.community.feature.studyplan.domain.StudyPlanControlFilter
import org.bonchhub.community.feature.studyplan.domain.StudyPlanCourseFilter
import org.bonchhub.community.feature.studyplan.domain.StudyPlanProgress
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSemesterStage
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSubject
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSummary

private const val WideSummaryMaxFontScale = 1.15f

@Composable
fun StudyPlanRoute(
    onBack: () -> Unit,
    viewModel: StudyPlanViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StudyPlanScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onCourseSelected = viewModel::onCourseSelected,
        onControlFilterSelected = viewModel::onControlFilterSelected,
        onQueryChanged = viewModel::onQueryChanged,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyPlanScreen(
    uiState: StudyPlanUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onCourseSelected: (StudyPlanCourseFilter) -> Unit,
    onControlFilterSelected: (StudyPlanControlFilter) -> Unit,
    onQueryChanged: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val searchState = rememberTextFieldState()
    SearchQueryEffect(searchState, onQueryChanged)
    var showsControlFilter by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHaptics.current
    val plan = uiState.plan

    DetailScaffold(
        title = stringResource(R.string.menu_study_plan),
        onBack = onBack,
        actions = {
            if (plan != null && plan.semesters.isNotEmpty()) {
                ControlFilterAction(
                    isActive = uiState.canResetControl,
                    onClick = { showsControlFilter = true },
                )
            }
        },
    ) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (plan != null && plan.semesters.isNotEmpty()) {
                    BonchSearchField(
                        state = searchState,
                        placeholder = stringResource(R.string.study_plan_search),
                    )
                    if (uiState.courses.size > 1 && uiState.courseFilter != null) {
                        CourseSwitch(
                            courses = uiState.courses,
                            selected = uiState.courseFilter,
                            onSelected = { filter ->
                                haptics.tick()
                                onCourseSelected(filter)
                            },
                        )
                    }
                }

                val settled = rememberSettled()

                PullToRefreshBox(
                    isRefreshing = uiState.status.isRefreshing,
                    onRefresh = {
                        haptics.threshold()
                        onRefresh()
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    when {
                        plan == null && uiState.status.hasFailed -> FullPage {
                            uiState.status.error?.let { ErrorState(error = it, onRetry = onRetry) }
                        }

                        plan == null && uiState.status.isLoading -> SectionSkeleton()

                        plan == null && !settled -> Box(Modifier.fillMaxSize())

                        plan == null || plan.semesters.isEmpty() -> FullPage {
                            MessageState(
                                icon = BonchIcons.School,
                                title = stringResource(R.string.study_plan_empty_title),
                                body = stringResource(R.string.study_plan_empty_body),
                            )
                        }

                        uiState.courseFilter == null -> Box(Modifier.fillMaxSize())

                        else -> PlanList(
                            uiState = uiState,
                            listState = listState,
                            onWidenCourse = { onCourseSelected(StudyPlanCourseFilter.All) },
                            onResetControl = { onControlFilterSelected(StudyPlanControlFilter.ANY) },
                        )
                    }
                }
            }
        }
    }

    if (showsControlFilter) {
        BonchModalSheet(onDismissRequest = { showsControlFilter = false }) {
            BonchSheetColumn(title = stringResource(R.string.study_plan_control_filter)) {
                BonchChoiceSection(
                    options = StudyPlanControlFilter.entries,
                    selected = uiState.controlFilter,
                    label = { stringResource(it.labelRes) },
                    onSelect = { filter ->
                        haptics.tick()
                        onControlFilterSelected(filter)
                        showsControlFilter = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ControlFilterAction(isActive: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        BadgedBox(badge = { if (isActive) Badge() }) {
            Icon(
                imageVector = BonchIcons.FilterList,
                contentDescription = stringResource(R.string.study_plan_control_filter),
            )
        }
    }
}

@Composable
private fun CourseSwitch(
    courses: List<Int>,
    selected: StudyPlanCourseFilter,
    onSelected: (StudyPlanCourseFilter) -> Unit,
) {
    val options = listOf<StudyPlanCourseFilter>(StudyPlanCourseFilter.All) +
        courses.map(StudyPlanCourseFilter::Course)
    val spelledOut = courses.size <= SPELLED_OUT_COURSES

    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { if (option != selected) onSelected(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) {
                Text(
                    text = when (option) {
                        StudyPlanCourseFilter.All -> stringResource(R.string.study_plan_course_all)
                        is StudyPlanCourseFilter.Course -> if (spelledOut) {
                            stringResource(R.string.study_plan_course, option.course)
                        } else {
                            option.course.toString()
                        }
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

private const val SPELLED_OUT_COURSES = 3

@Composable
private fun PlanList(
    uiState: StudyPlanUiState,
    listState: LazyListState,
    onWidenCourse: () -> Unit,
    onResetControl: () -> Unit,
) {
    val updatedAt = uiState.updatedAt
    val isGroupWide = uiState.plan?.isGroupWide == true
    val withinCourse = uiState.courseFilter is StudyPlanCourseFilter.Course

    LazyColumn(
        state = listState,
        modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
    ) {
        uiState.summary?.let { summary ->
            item(key = "summary") {
                BonchListSection(header = summaryTitle(uiState)) {
                    SummaryTile(summary = summary, progress = uiState.progress)
                }
            }
        }

        if (uiState.semesters.isEmpty()) {
            item(key = "nothing-found") {
                NothingFound(
                    query = uiState.query.trim(),
                    canWidenCourse = uiState.canWidenCourse,
                    canResetControl = uiState.canResetControl,
                    onWidenCourse = onWidenCourse,
                    onResetControl = onResetControl,
                )
            }
        }

        uiState.semesters.forEach { row ->
            item(key = row.semester.id) {
                val semester = row.semester
                BonchListSection(
                    items = semester.subjects,
                    header = if (withinCourse) {
                        stringResource(R.string.study_plan_course_semester, semester.semester)
                    } else {
                        stringResource(R.string.academic_semester_title, semester.course, semester.semester)
                    },
                    headerTrailing = row.stage?.let { stageLabel(it) },
                    footer = loadLine(row.load),
                ) { subject, shape ->
                    SubjectRow(subject = subject, shape = shape)
                }
            }
        }

        if (updatedAt != null) {
            item(key = "freshness") {
                BonchSectionFooter(
                    text = stringResource(
                        if (isGroupWide) R.string.study_plan_updated_group else R.string.study_plan_updated,
                        formatUpdatedAt(updatedAt),
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun summaryTitle(uiState: StudyPlanUiState): String {
    val scope = when (val course = uiState.courseFilter) {
        is StudyPlanCourseFilter.Course -> stringResource(R.string.study_plan_course, course.course)
        else -> stringResource(R.string.study_plan_summary_all)
    }
    return if (uiState.controlFilter == StudyPlanControlFilter.ANY) {
        scope
    } else {
        stringResource(R.string.study_plan_summary_scoped, scope, stringResource(uiState.controlFilter.labelRes))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryTile(summary: StudyPlanSummary, progress: StudyPlanProgress?) {
    val wide = LocalDensity.current.fontScale <= WideSummaryMaxFontScale
    val metrics = listOf(
        Metric(
            summary.disciplineCount,
            pluralStringResource(R.plurals.study_plan_metric_disciplines, summary.disciplineCount),
            MaterialTheme.colorScheme.onSurface,
        ),
        Metric(
            summary.examCount,
            pluralStringResource(R.plurals.study_plan_metric_exams, summary.examCount),
            ControlForm.EXAM.accent().accent,
        ),
        Metric(
            summary.creditCount,
            pluralStringResource(R.plurals.study_plan_metric_credits, summary.creditCount),
            ControlForm.CREDIT.accent().accent,
        ),
        Metric(
            summary.courseworkCount,
            pluralStringResource(R.plurals.study_plan_metric_courseworks, summary.courseworkCount),
            ControlForm.COURSE_PROJECT.accent().accent,
        ),
    )

    BonchListRow(
        shape = BonchListDefaults.RowShape,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = if (wide) metrics.size else 2,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                metrics.forEach { metric -> MetricView(metric, Modifier.weight(1f)) }
            }
            progress?.let { ProgressBar(it) }
        }
    }
}

private data class Metric(val value: Int, val label: String, val color: Color)

@Composable
private fun MetricView(metric: Metric, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = "${metric.value} ${metric.label}" },
    ) {
        Text(
            text = metric.value.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = if (metric.value == 0) MaterialTheme.colorScheme.onSurfaceVariant else metric.color,
        )
        Text(
            text = metric.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProgressBar(progress: StudyPlanProgress) {
    val title = when {
        progress.isFinished -> stringResource(R.string.study_plan_progress_finished)
        progress.isAhead -> stringResource(R.string.study_plan_progress_ahead)
        progress.includesCurrent ->
            stringResource(R.string.study_plan_progress_current, progress.passed + 1, progress.total)
        else -> stringResource(R.string.study_plan_progress_passed, progress.passed, progress.total)
    }
    val percent = stringResource(R.string.study_plan_progress_percent, progress.percent)
    val finished = LocalAccentPalette.current.green.accent

    Column(
        modifier = Modifier.clearAndSetSemantics { contentDescription = "$title, $percent" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = percent,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { progress.fraction.toFloat() },
            modifier = Modifier.fillMaxWidth(),
            color = if (progress.isFinished) finished else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectRow(subject: StudyPlanSubject, shape: Shape) {
    BonchListRow(shape = shape) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                subject.hoursTotal?.let { hours ->
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.study_plan_hours_total, hours),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
            }
            val audit = subject.hoursAudit?.takeIf { it > 0 }
            if (subject.controls.isNotEmpty() || audit != null) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    subject.controls.forEach { control -> ControlFormBadge(control) }
                    audit?.let { hours ->
                        Text(
                            text = stringResource(R.string.study_plan_hours_audit, hours),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NothingFound(
    query: String,
    canWidenCourse: Boolean,
    canResetControl: Boolean,
    onWidenCourse: () -> Unit,
    onResetControl: () -> Unit,
) {
    MessageState(
        icon = BonchIcons.School,
        title = stringResource(R.string.study_plan_nothing_found),
        body = if (query.isEmpty()) {
            stringResource(R.string.study_plan_nothing_found_control)
        } else {
            stringResource(R.string.study_plan_nothing_found_query, query)
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
        action = if (canWidenCourse || canResetControl) {
            {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canWidenCourse) {
                        OutlinedButton(onClick = onWidenCourse) {
                            Text(stringResource(R.string.study_plan_widen_course))
                        }
                    }
                    if (canResetControl) {
                        OutlinedButton(onClick = onResetControl) {
                            Text(stringResource(R.string.study_plan_reset_control))
                        }
                    }
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun FullPage(content: @Composable () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
private fun stageLabel(stage: StudyPlanSemesterStage): String? = when (stage) {
    StudyPlanSemesterStage.CURRENT -> stringResource(R.string.study_plan_stage_current)
    StudyPlanSemesterStage.PAST -> stringResource(R.string.study_plan_stage_past)
    StudyPlanSemesterStage.UPCOMING -> null
}

@Composable
private fun loadLine(load: StudyPlanSummary): String? = buildList {
    if (load.examCount > 0) add(pluralStringResource(R.plurals.study_plan_load_exams, load.examCount, load.examCount))
    if (load.creditCount > 0) add(pluralStringResource(R.plurals.study_plan_load_credits, load.creditCount, load.creditCount))
    if (load.courseworkCount > 0) {
        add(pluralStringResource(R.plurals.study_plan_load_courseworks, load.courseworkCount, load.courseworkCount))
    }
    if (load.hoursTotal > 0) add(stringResource(R.string.study_plan_load_hours, load.hoursTotal))
}.joinToString(" · ").takeIf { it.isNotEmpty() }

private val StudyPlanControlFilter.labelRes: Int
    get() = when (this) {
        StudyPlanControlFilter.ANY -> R.string.study_plan_control_any
        StudyPlanControlFilter.EXAM -> R.string.study_plan_control_exam
        StudyPlanControlFilter.CREDIT -> R.string.study_plan_control_credit
        StudyPlanControlFilter.COURSEWORK -> R.string.study_plan_control_coursework
    }
