package org.bonchhub.community.feature.comparison.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.SkeletonBlock
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.comparison.domain.ComparedPair
import org.bonchhub.community.feature.comparison.domain.ComparisonDaySlots
import org.bonchhub.community.feature.comparison.domain.ComparisonHome
import org.bonchhub.community.feature.comparison.domain.ComparisonSection
import org.bonchhub.community.feature.comparison.domain.ComparisonSlot
import org.bonchhub.community.feature.comparison.domain.SlotEntry
import org.bonchhub.community.feature.comparison.domain.TimeSpan
import org.bonchhub.community.feature.comparison.domain.cleanSubjectName
import org.bonchhub.community.feature.comparison.ui.ComparisonUiState
import org.bonchhub.community.feature.comparison.ui.comparisonColors
import org.bonchhub.community.feature.comparison.ui.joinedNames
import org.bonchhub.community.feature.comparison.ui.rangeText
import org.bonchhub.community.feature.comparison.ui.teachersText
import org.bonchhub.community.feature.schedule.domain.LessonPhase
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import org.bonchhub.community.feature.schedule.ui.components.AttendanceChip
import org.bonchhub.community.feature.schedule.ui.components.LessonTypeChip
import org.bonchhub.community.feature.schedule.ui.components.TaskCountChip
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.schedule.ui.components.shortDuration
import org.bonchhub.community.feature.schedule.ui.components.spokenDuration
import org.bonchhub.community.feature.schedule.ui.formatTime
import org.bonchhub.community.feature.schedule.ui.isLessonReceded
import org.bonchhub.community.feature.semester.domain.CourseStanding
import org.bonchhub.community.feature.tasks.domain.LessonTaskBadge
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

private val BarWidth = 4.dp
private val BarSpacing = 12.dp

private val TilePadding = 8.dp
private val EntryPadding = 8.dp

private const val ScaleTrackAlpha = 0.25f

private const val RecededAlpha = 0.6f

@Immutable
data class OwnDayMarks(
    val nextLessonId: String?,
    val phases: Map<String, LessonPhase>,
    val notedLessonIds: Set<String>,
    val attendance: Map<String, LessonAttendanceBadge>,
    val standings: Map<String, CourseStanding>,
    val tasks: Map<String, LessonTaskBadge>,
)

fun LazyListScope.comparisonDayItems(
    date: LocalDate,
    slots: ComparisonDaySlots,
    lessons: List<Lesson>,
    ownGroupName: String,
    comparison: ComparisonUiState,
    now: LocalDateTime?,
    marks: OwnDayMarks,
    onLessonClick: (Lesson) -> Unit,
) {
    val byId = lessons.associateBy { it.id }
    val dayHasOngoing = lessons.any { marks.phases[it.id] is LessonPhase.Ongoing }

    if (slots.ownIsFree) {
        item(key = "comparison-own-free") {
            SlotTile(title = stringResource(R.string.comparison_all_day), status = null) {
                NoteLine(title = stringResource(R.string.comparison_no_pairs), subtitle = ownGroupName)
            }
        }
    }

    items(items = slots.sections, key = { it.key }) { section ->
        when (section) {
            is ComparisonSection.Slot -> SlotItem(
                slot = section.slot,
                byId = byId,
                ownGroupName = ownGroupName,
                comparison = comparison,
                marks = marks,
                dayHasOngoing = dayHasOngoing,
                onLessonClick = onLessonClick,
            )

            is ComparisonSection.Window -> CommonBreakBand(
                span = section.span,
                now = now?.takeIf { it.toLocalDate() == date },
            )

            is ComparisonSection.Home -> if (section.home.isEveryone) {
                TogetherHomeBand(home = section.home, names = homeGroups(section.home, ownGroupName, comparison).map { it.first })
            } else {
                HomeLine(groups = homeGroups(section.home, ownGroupName, comparison), at = section.home)
            }
        }
    }
}

@Composable
private fun homeGroups(home: ComparisonHome, ownGroupName: String, comparison: ComparisonUiState): List<Pair<String, Color>> =
    buildList {
        if (home.includesOwn) add(ownGroupName to MaterialTheme.colorScheme.primary)
        home.groupIds.forEach { id ->
            val group = comparison.group(id) ?: return@forEach
            add(group.name to comparisonColors(group.colorIndex).accent)
        }
    }

@Composable
private fun SlotItem(
    slot: ComparisonSlot,
    byId: Map<String, Lesson>,
    ownGroupName: String,
    comparison: ComparisonUiState,
    marks: OwnDayMarks,
    dayHasOngoing: Boolean,
    onLessonClick: (Lesson) -> Unit,
) {
    val ownLesson = slot.entries.firstNotNullOfOrNull { (it as? SlotEntry.Own)?.lessonId?.let(byId::get) }
    val time = slot.span?.rangeText() ?: ownLesson?.startTime?.formatTime().orEmpty()
    val title = when {
        slot.number.isEmpty() -> time
        time.isEmpty() -> stringResource(R.string.comparison_slot_number, slot.number)
        else -> stringResource(R.string.comparison_slot_title, slot.number, time)
    }

    SlotTile(title = title, status = ownLesson?.let { slotStatus(it, marks, dayHasOngoing) }) {
        slot.entries.forEach { entry ->
            when (entry) {
                is SlotEntry.Own -> byId[entry.lessonId]?.let { lesson ->
                    OwnLessonLine(
                        lesson = lesson,
                        slotSpan = slot.span,
                        marks = marks,
                        joint = entry.jointGroupIds.mapNotNull(comparison::group)
                            .map { it.name to comparisonColors(it.colorIndex).accent },
                        onClick = { onLessonClick(lesson) },
                    )
                }

                is SlotEntry.GroupPair -> comparison.group(entry.groupId)?.let { group ->
                    GroupPairLine(
                        pair = entry.pair,
                        groupName = group.name,
                        color = comparisonColors(group.colorIndex).accent,
                        slotSpan = slot.span,
                    )
                }

                is SlotEntry.Free -> NoteLine(
                    title = stringResource(R.string.comparison_no_pair),
                    subtitle = entry.groupId?.let { comparison.group(it)?.name } ?: ownGroupName,
                )

                is SlotEntry.NotYet -> NoteLine(
                    title = stringResource(R.string.comparison_pairs_from, entry.start.formatTime()),
                    subtitle = entry.groupId?.let { comparison.group(it)?.name } ?: ownGroupName,
                )

                is SlotEntry.Loading -> NoteLine(
                    title = stringResource(R.string.comparison_loading),
                    subtitle = comparison.group(entry.groupId)?.name.orEmpty(),
                    isPlaceholder = true,
                )

                is SlotEntry.Failed -> NoteLine(
                    title = stringResource(R.string.comparison_failed),
                    subtitle = comparison.group(entry.groupId)?.name.orEmpty(),
                )
            }
        }
    }
}

@Immutable
private data class SlotStatus(val text: String, val color: Color, val spoken: String? = null)

@Composable
private fun slotStatus(lesson: Lesson, marks: OwnDayMarks, dayHasOngoing: Boolean): SlotStatus? {
    val phase = marks.phases[lesson.id]
    val scheme = MaterialTheme.colorScheme
    return when {
        marks.attendance[lesson.id] == LessonAttendanceBadge.OPEN -> SlotStatus(
            stringResource(R.string.lesson_attendance_open_now),
            LocalAccentPalette.current.orange.accent,
        )
        phase is LessonPhase.Ongoing -> SlotStatus(
            text = stringResource(R.string.comparison_status_left, shortDuration(phase.minutesLeft)),
            color = lesson.type.colors().accent,
            spoken = stringResource(R.string.lesson_time_left_spoken, spokenDuration(phase.minutesLeft)),
        )
        lesson.id == marks.nextLessonId && phase != LessonPhase.Finished -> SlotStatus(
            stringResource(R.string.comparison_status_next),
            if (dayHasOngoing) scheme.onSurfaceVariant else scheme.primary,
        )
        else -> null
    }
}

@Composable
private fun SlotTile(
    title: String,
    status: SlotStatus?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(scheme.surfaceContainerLow)
            .padding(TilePadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = EntryPadding)
                .padding(top = 4.dp, bottom = 2.dp)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (status != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = status.text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = status.color,
                    maxLines = 1,
                    modifier = Modifier.semantics { status.spoken?.let { contentDescription = it } },
                )
            }
        }
        content()
    }
}

@Composable
private fun BarLine(
    bar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(EntryPadding),
    ) {
        Box(
            modifier = Modifier
                .width(BarWidth)
                .fillMaxHeight()
                .padding(vertical = 2.dp),
        ) { bar() }
        Spacer(Modifier.width(BarSpacing))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            content()
        }
    }
}

@Composable
private fun OwnLessonLine(
    lesson: Lesson,
    slotSpan: TimeSpan?,
    marks: OwnDayMarks,
    joint: List<Pair<String, Color>>,
    onClick: () -> Unit,
) {
    val phase = marks.phases[lesson.id]
    val attendance = marks.attendance[lesson.id]
    val accent = lesson.type.colors().accent
    val fill by animateFloatAsState(
        targetValue = (phase?.filledFraction ?: 1f).coerceIn(0f, 1f),
        animationSpec = BonchMotion.Effects,
        label = "comparison-own-fill",
    )
    val alpha by animateFloatAsState(
        targetValue = if (isLessonReceded(phase, attendance)) RecededAlpha else 1f,
        animationSpec = BonchMotion.Effects,
        label = "comparison-own-alpha",
    )
    val scheme = MaterialTheme.colorScheme

    val span = lesson.startTime?.let { start -> lesson.endTime?.let { TimeSpan(start, it) } }
    val subtitle = listOfNotNull(
        span?.takeIf { it != slotSpan && !it.isEmpty }?.rangeText(),
        teachersText(lesson.teachers).ifEmpty { null },
        formatRooms(lesson.rooms).ifEmpty { null },
    ).joinToString(" · ")

    BarLine(
        bar = {
            Column(modifier = Modifier.fillMaxSize().clip(CircleShape)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .drawBehind {
                            drawRect(accent.copy(alpha = ScaleTrackAlpha))
                            drawRect(accent, size = Size(size.width, size.height * fill))
                        },
                )
                joint.forEach { (_, color) ->
                    Box(Modifier.weight(1f).fillMaxWidth().background(color))
                }
            }
        },
        modifier = Modifier
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = lesson.cleanSubject,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (lesson.id in marks.notedLessonIds) {
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.primary))
            }
        }
        if (joint.isNotEmpty()) {
            Text(
                text = stringResource(R.string.comparison_together_with, joinedNames(joint.map { it.first })),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LessonTypeChip(lesson.type, standing = marks.standings[lesson.id])
            AttendanceChip(attendance)
            TaskCountChip(marks.tasks[lesson.id])
        }
    }
}

@Composable
private fun GroupPairLine(pair: ComparedPair, groupName: String, color: Color, slotSpan: TimeSpan?) {
    val subtitle = listOfNotNull(
        pair.span?.takeIf { it != slotSpan }?.rangeText(),
        groupName,
        pair.room.ifEmpty { null },
    ).joinToString(" · ")

    BarLine(
        bar = { Box(Modifier.fillMaxSize().clip(CircleShape).background(color)) },
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = cleanSubjectName(pair.subject),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoteLine(title: String, subtitle: String, isPlaceholder: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    BarLine(
        bar = { DottedBar(scheme.outline) },
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        if (isPlaceholder) {
            val alpha = rememberSkeletonAlpha()
            Box(Modifier.semantics { contentDescription = "$title, $subtitle" }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                    SkeletonBlock(width = 120.dp, height = 14.dp, alpha = alpha)
                    SkeletonBlock(width = 72.dp, height = 12.dp, alpha = alpha)
                }
            }
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun DottedBar(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val stroke = size.width.coerceAtMost(2.dp.toPx())
        drawLine(
            color = color,
            start = Offset(size.width / 2, stroke / 2),
            end = Offset(size.width / 2, (size.height - stroke / 2).coerceAtLeast(stroke / 2)),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())),
        )
    }
}

@Composable
private fun CommonBreakBand(span: TimeSpan, now: LocalDateTime?) {
    val current = now?.toLocalTime()
    val minutesLeft = current
        ?.takeIf { !it.isBefore(span.start) && it.isBefore(span.end) }
        ?.let { ((Duration.between(it, span.end).seconds + 59) / 60).toInt().coerceAtLeast(1) }
    val total = span.length.toMinutes().toInt()
    val detail = minutesLeft?.let { stringResource(R.string.comparison_status_left, shortDuration(it)) }
        ?: shortDuration(total)
    val spoken = minutesLeft?.let { stringResource(R.string.comparison_break_left_spoken, spokenDuration(it)) }
        ?: stringResource(
            R.string.comparison_break_spoken,
            span.start.formatTime(),
            span.end.formatTime(),
            spokenDuration(total),
        )

    SharedTimeBand(
        icon = BonchIcons.LocalCafe,
        heading = stringResource(R.string.comparison_break_header, span.rangeText()),
        title = stringResource(R.string.comparison_everyone_free),
        detail = detail,
        spoken = spoken,
    )
}

@Composable
private fun TogetherHomeBand(home: ComparisonHome, names: List<String>) {
    val heading = stringResource(R.string.comparison_day_end_header, home.at.formatTime())
    val title = stringResource(R.string.comparison_home_together)
    val detail = joinedNames(names)
    SharedTimeBand(
        icon = Icons.Default.Home,
        heading = heading,
        title = title,
        detail = detail,
        spoken = "$heading. $title. $detail",
    )
}

@Composable
private fun SharedTimeBand(icon: ImageVector, heading: String, title: String, detail: String, spoken: String) {
    val green = LocalAccentPalette.current.green
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(green.container)
            .padding(TilePadding)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = EntryPadding)
                .padding(top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = green.onContainer, modifier = Modifier.size(16.dp))
            Text(
                text = heading,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = green.onContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BarLine(bar = { Box(Modifier.fillMaxSize().clip(CircleShape).background(green.accent)) }) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = green.onContainer,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = green.onContainer.copy(alpha = 0.8f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeLine(groups: List<Pair<String, Color>>, at: ComparisonHome) {
    if (groups.isEmpty()) return
    val names = joinedNames(groups.map { it.first })
    val scheme = MaterialTheme.colorScheme

    BarLine(
        bar = { FadingBar(groups.map { it.second }) },
        modifier = Modifier
            .padding(horizontal = TilePadding)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = Icons.Default.Home,
                contentDescription = null,
                tint = if (groups.size == 1) groups.single().second else scheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.comparison_home_at, at.at.formatTime()),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = stringResource(
                if (groups.size > 1) R.string.comparison_home_many else R.string.comparison_home_one,
                names,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FadingBar(colors: List<Color>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)),
                    blendMode = BlendMode.DstOut,
                )
            }
            .clip(CircleShape),
    ) {
        colors.forEach { color -> Box(Modifier.weight(1f).fillMaxWidth().background(color)) }
    }
}
