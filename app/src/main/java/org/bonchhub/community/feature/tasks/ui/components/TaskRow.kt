package org.bonchhub.community.feature.tasks.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.StrikethroughText
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.tasks.domain.TaskDueLabel
import org.bonchhub.community.feature.groupboard.ui.GroupBoardText
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskShared
import org.bonchhub.community.feature.tasks.ui.TaskRowModel
import org.bonchhub.community.feature.tasks.ui.TaskText

@Composable
fun TaskCheck(
    checked: Boolean,
    title: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalHaptics.current
    val fill by animateFloatAsState(if (checked) 1f else 0f, BonchMotion.Effects, label = "task-check-fill")
    val trace by animateFloatAsState(if (checked) 1f else 0f, BonchMotion.SlideScroll, label = "task-check-trace")
    val ring by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        BonchMotion.EffectsColor,
        label = "task-check-ring",
    )
    val fillColor = MaterialTheme.colorScheme.primary
    val mark = MaterialTheme.colorScheme.onPrimary
    val description = stringResource(if (checked) R.string.tasks_uncheck else R.string.tasks_check, title)
    val state = stringResource(R.string.tasks_completed_state)

    Box(
        modifier = modifier
            .size(48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = null,
                indication = ripple(bounded = false, radius = 20.dp),
                onValueChange = {
                    if (!checked) haptics.confirm() else haptics.tick()
                    onToggle()
                },
            )
            .semantics {
                contentDescription = description
                if (checked) stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        val path = remember { Path() }
        val measure = remember { PathMeasure() }
        val traced = remember { Path() }
        Canvas(Modifier.size(22.dp)) {
            val stroke = 2.dp.toPx()
            val radius = size.minDimension / 2
            drawCircle(ring, radius = radius - stroke / 2, style = Stroke(stroke))
            if (fill > 0f) drawCircle(fillColor, radius = radius * fill)
            if (trace > 0f) {
                path.reset()
                path.moveTo(size.width * 0.28f, size.height * 0.52f)
                path.lineTo(size.width * 0.44f, size.height * 0.67f)
                path.lineTo(size.width * 0.73f, size.height * 0.36f)
                measure.setPath(path, false)
                traced.reset()
                measure.getSegment(0f, measure.length * trace.coerceIn(0f, 1f), traced, true)
                drawPath(traced, mark, style = Stroke(stroke * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
fun TaskRowText(model: TaskRowModel, modifier: Modifier = Modifier, showsLesson: Boolean = true) {
    val resources = LocalContext.current.resources
    val scheme = MaterialTheme.colorScheme
    val muted = if (model.isCompleted) scheme.onSurfaceVariant.copy(alpha = CompletedAlpha) else scheme.onSurfaceVariant

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        StrikethroughText(
            text = model.title,
            struck = model.isCompleted,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            struckColor = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
        )

        val due = model.due
        val state = model.lesson?.takeUnless { model.isCompleted }?.let { TaskText.lessonState(resources, it) }
        val loneBell = due == null && model.hasReminder && !model.isCompleted
        val carries = model.carriesOver && !model.isCompleted
        val loneCarry = due == null && carries
        val notes = model.notes.takeIf { model.shared == null }
        if (due != null || state != null || notes != null || loneBell || loneCarry) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (loneBell) {
                    FactGlyph(BonchIcons.NotificationsActive, muted, stringResource(R.string.tasks_has_reminder))
                }
                if (loneCarry) {
                    if (loneBell) Spacer(Modifier.width(6.dp))
                    FactGlyph(BonchIcons.CarryOver, muted, stringResource(R.string.tasks_carries_over))
                }
                if (due != null) {
                    val color = dueColor(due.tone, model.isCompleted, muted)
                    if (model.hasReminder) {
                        FactGlyph(BonchIcons.NotificationsActive, color, stringResource(R.string.tasks_has_reminder))
                        Spacer(Modifier.width(3.dp))
                    }
                    Text(
                        text = TaskText.due(resources, due),
                        style = MaterialTheme.typography.bodyMedium,
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (carries) {
                        Spacer(Modifier.width(4.dp))
                        FactGlyph(BonchIcons.CarryOver, color, stringResource(R.string.tasks_carries_over))
                    }
                }
                if (state != null) {
                    if (due != null || loneBell || loneCarry) Spacer(Modifier.width(10.dp))
                    val warning = LocalAccentPalette.current.orange.accent
                    FactGlyph(Icons.Default.Warning, warning, null)
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = state,
                        style = MaterialTheme.typography.bodyMedium,
                        color = warning,
                        maxLines = 1,
                    )
                }
                if (model.notes != null && model.shared == null) {
                    if (due != null || state != null || loneBell || loneCarry) Spacer(Modifier.width(10.dp))
                    FactGlyph(BonchIcons.Notes, muted, stringResource(R.string.tasks_has_notes))
                }
            }
        }

        model.shared?.let { shared -> SharedLine(shared, model.isOwnPost, model.isCompleted, muted) }

        if (showsLesson) {
            model.lesson?.let { link ->
                LessonLine(link, model.lessonType ?: LessonType.OTHER, model.isCompleted, muted)
            }
        }
    }
}

@Composable
private fun SharedLine(shared: TaskShared, isOwnPost: Boolean, isCompleted: Boolean, muted: Color) {
    val resources = LocalContext.current.resources
    Row(verticalAlignment = Alignment.CenterVertically) {
        FactGlyph(BonchIcons.Group, if (isCompleted) muted else LocalAccentPalette.current.indigo.accent, null)
        Spacer(Modifier.width(4.dp))
        Text(
            text = GroupBoardText.sharedCaption(resources, shared, isMine = isOwnPost),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LessonLine(link: TaskLessonLink, type: LessonType, isCompleted: Boolean, muted: Color) {
    val resources = LocalContext.current.resources
    Row(verticalAlignment = Alignment.CenterVertically) {
        FactGlyph(Icons.Default.DateRange, if (isCompleted) muted else type.colors().accent, null)
        Spacer(Modifier.width(4.dp))
        Text(
            text = resources.getString(R.string.tasks_lesson_line, link.subject, TaskText.lessonTypeName(resources, type)),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FactGlyph(icon: ImageVector, tint: Color, description: String?) {
    Icon(
        imageVector = icon,
        contentDescription = description,
        tint = tint,
        modifier = Modifier.size(15.dp),
    )
}

@Composable
fun dueColor(tone: TaskDueLabel.Tone, isCompleted: Boolean, muted: Color): Color = when {
    isCompleted -> muted
    tone == TaskDueLabel.Tone.OVERDUE -> MaterialTheme.colorScheme.error
    tone == TaskDueLabel.Tone.SOON -> LocalAccentPalette.current.orange.accent
    else -> muted
}

@Composable
fun TaskRowContent(
    model: TaskRowModel,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    showsLesson: Boolean = true,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        TaskCheck(checked = model.isCompleted, title = model.title, onToggle = onToggle, modifier = Modifier.padding(start = 4.dp))
        TaskRowText(
            model = model,
            showsLesson = showsLesson,
            modifier = Modifier
                .weight(1f)
                .padding(top = 12.dp, bottom = 12.dp, end = 16.dp),
        )
    }
}

private const val CompletedAlpha = 0.7f
