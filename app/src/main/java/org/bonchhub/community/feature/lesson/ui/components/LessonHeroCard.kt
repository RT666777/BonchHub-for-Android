package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.lesson.domain.LessonTiming
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.ui.components.LessonTypeChip
import org.bonchhub.community.feature.schedule.ui.formatFullDay
import org.bonchhub.community.feature.schedule.ui.formatTime

@Composable
fun LessonHeroCard(
    lesson: Lesson,
    timing: LessonTiming,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(BonchListDefaults.RowShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LessonTypeChip(lesson.type)
            if (lesson.pairNumber.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.lesson_pair_number, lesson.pairNumber),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = lesson.cleanSubject,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = lesson.timeRange() ?: stringResource(R.string.lesson_time_unknown),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false),
            )
            TimingBadge(timing, Modifier.padding(start = 10.dp))
        }

        Spacer(Modifier.height(2.dp))

        Text(
            text = lesson.date.formatFullDay().replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TimingBadge(timing: LessonTiming, modifier: Modifier = Modifier) {
    val accents = LocalAccentPalette.current
    when (timing) {
        LessonTiming.Running -> BonchBadge(
            text = stringResource(R.string.lesson_running_now),
            container = accents.green.container,
            content = accents.green.onContainer,
            modifier = modifier,
        )

        is LessonTiming.StartsIn -> BonchBadge(
            text = pluralStringResource(
                R.plurals.lesson_starts_in_minutes,
                timing.minutes.toInt(),
                timing.minutes.toInt(),
            ),
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )

        LessonTiming.Ended -> BonchBadge(
            text = stringResource(R.string.lesson_ended),
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )

        LessonTiming.Upcoming, LessonTiming.Unknown -> Unit
    }
}

private fun Lesson.timeRange(): String? {
    val start = startTime ?: return null
    val end = endTime ?: return start.formatTime()
    return "${start.formatTime()} — ${end.formatTime()}"
}
