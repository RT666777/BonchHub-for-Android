package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.semester.domain.CourseStanding
import org.bonchhub.community.feature.semester.domain.TotalConfidence
import org.bonchhub.community.feature.semester.ui.components.CourseProgressScale
import org.bonchhub.community.feature.semester.ui.components.counted
import org.bonchhub.community.feature.semester.ui.components.spokenText
import org.bonchhub.community.feature.semester.ui.components.title

@Immutable
data class LessonCourse(
    val lessonId: String,
    val subjectKey: String,
    val standing: CourseStanding,
    val passed: Int,
)

@Composable
fun CourseSection(
    course: LessonCourse,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val standing = course.standing
    val accent = standing.kind.lessonType.colors().accent
    val title = standing.title()
    val footnote = footnote(standing)
    val spoken = "${standing.spokenText()}. $footnote"
    val openLabel = stringResource(R.string.lesson_course_open)

    BonchListSection(modifier = modifier, header = stringResource(R.string.lesson_course_header)) {
        BonchListRow(
            shape = BonchListDefaults.RowShape,
            onClick = onOpen,
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = spoken
                onClick(label = openLabel) {
                    onOpen()
                    true
                }
            },
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                CourseProgressScale(
                    total = if (standing.isTotalKnown) standing.total else maxOf(standing.total, standing.ordinal),
                    passed = course.passed,
                    highlight = standing.ordinal,
                    color = accent,
                    height = 8.dp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = footnote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun footnote(standing: CourseStanding): String = when (standing.confidence) {
    TotalConfidence.PARTIAL_SEMESTER -> stringResource(R.string.lesson_course_partial)
    TotalConfidence.ADDED_LATER -> stringResource(R.string.lesson_course_added_later)
    TotalConfidence.EXACT -> {
        val last = standing.last?.toLocalDate()
        when {
            standing.remaining <= 0 -> stringResource(R.string.lesson_course_last)
            last != null -> stringResource(
                R.string.lesson_course_remaining_until,
                stringResource(R.string.lesson_course_remaining, standing.kind.counted(standing.remaining)),
                formatDayMonth(last),
            )
            else -> stringResource(R.string.lesson_course_remaining, standing.kind.counted(standing.remaining))
        }
    }
}
