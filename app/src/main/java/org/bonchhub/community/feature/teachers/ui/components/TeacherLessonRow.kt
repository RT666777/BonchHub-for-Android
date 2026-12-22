package org.bonchhub.community.feature.teachers.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.ui.rememberClockWidth
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.schedule.ui.components.labelRes
import org.bonchhub.community.feature.schedule.ui.formatTime
import org.bonchhub.community.feature.teachers.domain.TeacherLesson

private val TimeColumnWidth = 46.dp

private val AccentBarWidth = 3.dp

@Composable
internal fun TeacherLessonRow(
    lesson: TeacherLesson,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BonchListRow(
        shape = shape,
        onClick = onClick,
        modifier = modifier.height(IntrinsicSize.Min),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        TimeColumn(lesson)

        Spacer(Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(AccentBarWidth)
                .clip(CircleShape)
                .background(lesson.type.colors().accent),
        )

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = lesson.cleanSubject,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = lessonSummary(lesson),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(8.dp))

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun lessonSummary(lesson: TeacherLesson) = buildAnnotatedString {
    append(stringResource(lesson.type.labelRes))

    formatRooms(lesson.rooms).takeIf { it.isNotEmpty() }?.let {
        append(SEPARATOR)
        append(it)
    }

    when {
        lesson.groups.size > 1 -> {
            append(SEPARATOR)
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                append(
                    pluralStringResource(
                        R.plurals.groups,
                        lesson.groups.size,
                        lesson.groups.size,
                    ),
                )
            }
        }

        else -> lesson.groups.firstOrNull()?.name?.takeIf { it.isNotEmpty() }?.let {
            append(SEPARATOR)
            append(it)
        }
    }
}

@Composable
private fun TimeColumn(lesson: TeacherLesson) {
    val startStyle = MaterialTheme.typography.labelLarge.copy(
        fontFeatureSettings = TabularFigures,
        fontWeight = FontWeight.SemiBold,
    )
    Column(
        modifier = Modifier.width(rememberClockWidth(startStyle, minimum = TimeColumnWidth)),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = lesson.startTime?.formatTime()
                ?: lesson.pairNumber.takeIf { it.isNotEmpty() }?.let { "№$it" }
                ?: "",
            style = startStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        lesson.endTime?.let {
            Text(
                text = it.formatTime(),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TabularFigures),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private const val SEPARATOR = "  ·  "

private const val TabularFigures = "tnum"
