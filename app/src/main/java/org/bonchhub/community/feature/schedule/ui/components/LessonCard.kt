package org.bonchhub.community.feature.schedule.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.schedule.domain.LessonPhase
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import org.bonchhub.community.feature.schedule.ui.LessonEmphasis
import org.bonchhub.community.feature.schedule.ui.isLessonReceded
import org.bonchhub.community.feature.schedule.ui.formatTime
import org.bonchhub.community.feature.semester.domain.CourseStanding
import org.bonchhub.community.feature.tasks.domain.LessonTaskBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.ui.rememberClockWidth
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.ui.semantics.clearAndSetSemantics

private val TimeRailWidth = 44.dp

private val AccentBarWidth = 3.dp

private val NoteDotSize = 6.dp

private val AttendanceGlyphSize = 12.dp

@Composable
fun LessonCard(
    lesson: Lesson,
    emphasis: LessonEmphasis,
    phase: LessonPhase?,
    hasNote: Boolean,
    attendance: LessonAttendanceBadge?,
    courseStanding: CourseStanding?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    taskBadge: LessonTaskBadge? = null,
) {
    val accents = LocalAccentPalette.current
    val scheme = MaterialTheme.colorScheme
    val typeAccent = lesson.type.colors().accent

    val containerColor by animateColorAsState(
        targetValue = when (emphasis) {
            LessonEmphasis.OPEN -> scheme.surfaceContainerLow.tintedWith(accents.orange.accent)
            LessonEmphasis.ONGOING -> scheme.surfaceContainerLow.tintedWith(typeAccent)
            LessonEmphasis.NEXT -> scheme.surfaceContainerLow.tintedWith(scheme.primary)
            LessonEmphasis.NEXT_QUIET, LessonEmphasis.NONE -> scheme.surfaceContainerLow
        },
        animationSpec = BonchMotion.EffectsColor,
        label = "lesson-card-container",
    )

    val contentColor = scheme.onSurface
    val mutedColor = scheme.onSurfaceVariant

    val alpha by animateFloatAsState(
        targetValue = if (isLessonReceded(phase, attendance)) RecededAlpha else 1f,
        animationSpec = BonchMotion.Effects,
        label = "lesson-card-alpha",
    )

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Row(
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            TimeRail(
                lesson = lesson,
                filledFraction = phase?.filledFraction ?: 1f,
                contentColor = contentColor,
                mutedColor = mutedColor,
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                StatusLine(
                    emphasis = emphasis,
                    minutesLeft = (phase as? LessonPhase.Ongoing)?.minutesLeft,
                    typeAccent = typeAccent,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = lesson.cleanSubject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (hasNote) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(NoteDotSize)
                                .clip(CircleShape)
                                .background(scheme.primary),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DetailLine(
                            icon = Icons.Default.Person,
                            text = lesson.teachers.takeIf { it.isNotEmpty() }?.joinToString(", ")
                                ?: stringResource(R.string.lesson_teacher_unknown),
                            color = mutedColor,
                        )
                        DetailLine(
                            icon = Icons.Default.Place,
                            text = formatRooms(lesson.rooms).ifEmpty {
                                stringResource(R.string.lesson_room_unknown)
                            },
                            color = mutedColor,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TaskCountChip(taskBadge)
                            LessonTypeChip(lesson.type, standing = courseStanding)
                        }
                        AttendanceChip(attendance)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(emphasis: LessonEmphasis, minutesLeft: Int?, typeAccent: Color) {
    val accents = LocalAccentPalette.current
    val scheme = MaterialTheme.colorScheme

    val headline = when (emphasis) {
        LessonEmphasis.OPEN -> Headline(
            text = stringResource(R.string.lesson_attendance_open_now),
            color = accents.orange.accent,
            trailing = minutesLeft?.let { " · " + shortDuration(it) },
            spoken = minutesLeft?.let {
                stringResource(R.string.lesson_attendance_open_time_left_spoken, spokenDuration(it))
            },
        )
        LessonEmphasis.ONGOING -> minutesLeft?.let {
            Headline(
                text = stringResource(R.string.lesson_time_left, shortDuration(it)),
                color = typeAccent,
                spoken = stringResource(R.string.lesson_time_left_spoken, spokenDuration(it)),
            )
        }
        LessonEmphasis.NEXT -> Headline(stringResource(R.string.lesson_next), scheme.primary)
        LessonEmphasis.NEXT_QUIET -> Headline(stringResource(R.string.lesson_next), scheme.onSurfaceVariant)
        LessonEmphasis.NONE -> null
    }
    var lastHeadline by remember { mutableStateOf(headline) }
    if (headline != null) lastHeadline = headline

    AnimatedVisibility(
        visible = headline != null,
        enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
    ) {
        lastHeadline?.let { line ->
            val mutedColor = scheme.onSurfaceVariant
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = line.color)) { append(line.text) }
                    line.trailing?.let { withStyle(SpanStyle(color = mutedColor)) { append(it) } }
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .semantics { line.spoken?.let { contentDescription = it } },
            )
        }
    }
}

@Immutable
private data class Headline(
    val text: String,
    val color: Color,
    val trailing: String? = null,
    val spoken: String? = null,
)

@Composable
internal fun shortDuration(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> stringResource(R.string.lesson_duration_minutes_short, rest)
        rest == 0 -> stringResource(R.string.lesson_duration_hours_short, hours)
        else -> stringResource(R.string.lesson_duration_hours_minutes_short, hours, rest)
    }
}

@Composable
internal fun spokenDuration(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    val hoursText = pluralStringResource(R.plurals.lesson_duration_hours_spoken, hours, hours)
    val minutesText = pluralStringResource(R.plurals.lesson_duration_minutes_spoken, rest, rest)
    return when {
        hours == 0 -> minutesText
        rest == 0 -> hoursText
        else -> "$hoursText $minutesText"
    }
}

@Composable
internal fun AttendanceChip(attendance: LessonAttendanceBadge?) {
    val accents = LocalAccentPalette.current
    val mark = when (attendance) {
        LessonAttendanceBadge.MARKED -> R.string.lesson_attendance_marked_short to accents.green
        LessonAttendanceBadge.MARKED_AUTOMATICALLY ->
            R.string.lesson_attendance_automatic_short to accents.teal
        LessonAttendanceBadge.OPEN, null -> null
    }
    var lastMark by remember { mutableStateOf(attendance) }
    if (mark != null) lastMark = attendance

    AnimatedVisibility(
        visible = mark != null,
        enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
    ) {
        val (label, family) = when (lastMark) {
            LessonAttendanceBadge.MARKED_AUTOMATICALLY ->
                R.string.lesson_attendance_automatic_short to accents.teal
            else -> R.string.lesson_attendance_marked_short to accents.green
        }
        LessonMetaChip(
            text = stringResource(label),
            container = family.container,
            content = family.onContainer,
            leading = {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(AttendanceGlyphSize),
                    tint = family.onContainer,
                )
            },
        )
    }
}

@Composable
internal fun TaskCountChip(badge: LessonTaskBadge?) {
    var last by remember { mutableStateOf(badge) }
    if (badge != null) last = badge
    AnimatedVisibility(
        visible = badge != null,
        enter = fadeIn(BonchMotion.Effects) + expandHorizontally(BonchMotion.Expand),
        exit = fadeOut(BonchMotion.Effects) + shrinkHorizontally(BonchMotion.Expand),
    ) {
        val shown = last ?: return@AnimatedVisibility
        val scheme = MaterialTheme.colorScheme
        val container = if (shown.hasOverdue) scheme.error else scheme.surfaceContainerHighest
        val content = if (shown.hasOverdue) scheme.onError else scheme.onSurfaceVariant
        val count = pluralStringResource(R.plurals.lesson_tasks_badge_spoken, shown.open, shown.open)
        val withShared = if (shown.hasShared) count + ", " + stringResource(R.string.lesson_card_shared_tasks) else count
        val spoken = if (shown.hasOverdue) stringResource(R.string.lesson_tasks_badge_overdue_spoken, withShared) else withShared
        LessonMetaChip(
            text = shown.open.toString(),
            container = container,
            content = content,
            modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
            leading = {
                Icon(
                    imageVector = BonchIcons.Checklist,
                    contentDescription = null,
                    modifier = Modifier.size(AttendanceGlyphSize),
                    tint = content,
                )
            },
            trailing = if (shown.hasShared) {
                {
                    Icon(
                        imageVector = BonchIcons.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(AttendanceGlyphSize),
                        tint = content,
                    )
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun TimeRail(lesson: Lesson, filledFraction: Float, contentColor: Color, mutedColor: Color) {
    val accent = lesson.type.colors().accent
    val fill by animateFloatAsState(
        targetValue = filledFraction.coerceIn(0f, 1f),
        animationSpec = BonchMotion.Effects,
        label = "lesson-rail-fill",
    )

    val startStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)

    Column(
        modifier = Modifier
            .width(rememberClockWidth(startStyle, minimum = TimeRailWidth))
            .fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = lesson.startTime?.formatTime() ?: "№${lesson.pairNumber}",
            style = startStyle,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .width(AccentBarWidth)
                .padding(vertical = 4.dp)
                .clip(CircleShape)
                .drawBehind {
                    drawRect(accent.copy(alpha = RailTrackAlpha))
                    drawRect(accent, size = Size(size.width, size.height * fill))
                },
        )

        if (lesson.endTime != null) {
            Text(
                text = lesson.endTime.formatTime(),
                style = MaterialTheme.typography.labelMedium,
                color = mutedColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun DetailLine(
    icon: ImageVector,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = color,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun Color.tintedWith(tint: Color): Color = tint.copy(alpha = LiftedTintAlpha).compositeOver(this)

private const val LiftedTintAlpha = 0.14f

private const val RailTrackAlpha = 0.25f

private const val RecededAlpha = 0.6f

private const val MINUTES_PER_HOUR = 60
