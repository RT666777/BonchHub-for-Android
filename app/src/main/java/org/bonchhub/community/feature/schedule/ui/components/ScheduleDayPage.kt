package org.bonchhub.community.feature.schedule.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SkeletonBlock
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.feature.comparison.domain.ComparisonDaySlots
import org.bonchhub.community.feature.comparison.ui.ComparisonUiState
import org.bonchhub.community.feature.comparison.ui.components.OwnDayMarks
import org.bonchhub.community.feature.comparison.ui.components.comparisonDayItems
import org.bonchhub.community.feature.schedule.domain.LessonPhase
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.ui.DayContent
import org.bonchhub.community.feature.schedule.ui.DayLoadStatus
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import org.bonchhub.community.feature.schedule.ui.lessonEmphasis
import org.bonchhub.community.feature.semester.domain.CourseStanding
import org.bonchhub.community.feature.tasks.domain.LessonTaskBadge
import java.time.LocalDateTime

@Composable
fun ScheduleDayPage(
    content: DayContent,
    nextLessonId: String?,
    lessonPhases: Map<String, LessonPhase>,
    notedLessonIds: Set<String>,
    attendanceBadges: Map<String, LessonAttendanceBadge>,
    courseStandings: Map<String, CourseStanding>,
    onLessonClick: (Lesson) -> Unit,
    onRetry: () -> Unit,
    taskBadges: Map<String, LessonTaskBadge> = emptyMap(),
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    comparisonSlots: ComparisonDaySlots? = null,
    comparison: ComparisonUiState = ComparisonUiState(),
    now: LocalDateTime? = null,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            comparisonSlots != null && (
                content.lessons.isNotEmpty() ||
                    (content.status == DayLoadStatus.READY && comparisonSlots.sections.isNotEmpty())
                ) -> comparisonDayItems(
                date = content.date,
                slots = comparisonSlots,
                lessons = content.lessons,
                ownGroupName = comparison.ownGroup?.name.orEmpty(),
                comparison = comparison,
                now = now,
                marks = OwnDayMarks(
                    nextLessonId = nextLessonId,
                    phases = lessonPhases,
                    notedLessonIds = notedLessonIds,
                    attendance = attendanceBadges,
                    standings = courseStandings,
                    tasks = taskBadges,
                ),
                onLessonClick = onLessonClick,
            )

            content.lessons.isNotEmpty() -> {
                val dayHasOngoing = content.lessons.any { lessonPhases[it.id] is LessonPhase.Ongoing }
                items(
                    items = content.lessons,
                    key = { it.id },
                ) { lesson ->
                    val attendance = attendanceBadges[lesson.id]
                    val phase = lessonPhases[lesson.id]
                    LessonCard(
                        lesson = lesson,
                        emphasis = lessonEmphasis(
                            isNext = lesson.id == nextLessonId,
                            attendance = attendance,
                            phase = phase,
                            dayHasOngoing = dayHasOngoing,
                        ),
                        phase = phase,
                        hasNote = lesson.id in notedLessonIds,
                        attendance = attendance,
                        courseStanding = courseStandings[lesson.id],
                        taskBadge = taskBadges[lesson.id],
                        onClick = { onLessonClick(lesson) },
                    )
                }
            }

            content.status == DayLoadStatus.LOADING -> items(SKELETON_COUNT) {
                SkeletonCard()
            }

            content.status == DayLoadStatus.FAILED -> item {
                Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                    FailedWeekState(onRetry = onRetry)
                }
            }

            else -> item {
                Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyDayState(
                        dayIndex = content.date.dayOfWeek.value - 1,
                        isEmptyForEveryone = comparisonSlots?.isEmptyForEveryone == true,
                    )
                }
            }
        }
    }
}

private const val SKELETON_COUNT = 4

@Composable
private fun SkeletonCard() {
    val alpha = rememberSkeletonAlpha()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
    ) {
        SkeletonBlock(width = 44.dp, height = 20.dp, alpha = alpha)
        Spacer(Modifier.width(16.dp))
        Column {
            SkeletonBlock(width = 64.dp, height = 14.dp, alpha = alpha)
            Spacer(Modifier.height(8.dp))
            SkeletonBlock(width = 200.dp, height = 18.dp, alpha = alpha)
            Spacer(Modifier.height(10.dp))
            SkeletonBlock(width = 130.dp, height = 12.dp, alpha = alpha)
        }
    }
}

@Composable
private fun EmptyDayState(dayIndex: Int, isEmptyForEveryone: Boolean) {
    val messages = stringArrayResource(R.array.schedule_empty_day)
    MessageState(
        icon = Icons.Default.CheckCircle,
        title = messages.getOrElse(dayIndex) { messages.first() },
        body = stringResource(
            if (isEmptyForEveryone) R.string.comparison_empty_everyone else R.string.schedule_empty_day_hint,
        ),
        tint = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun FailedWeekState(onRetry: () -> Unit) {
    MessageState(
        icon = Icons.Default.Warning,
        title = stringResource(R.string.schedule_error_unknown),
        body = stringResource(R.string.schedule_error_network),
        tint = MaterialTheme.colorScheme.error,
        action = {
            Button(onClick = onRetry) {
                Text(stringResource(R.string.schedule_retry))
            }
        },
    )
}
