package org.bonchhub.community.feature.schedule.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.MaxContentWidth
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SkeletonBlock
import org.bonchhub.community.core.designsystem.component.rememberSkeletonAlpha
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.comparison.domain.ComparisonDaySummary
import org.bonchhub.community.feature.comparison.domain.TimeSpan
import org.bonchhub.community.feature.comparison.ui.components.DottedBar
import org.bonchhub.community.feature.schedule.domain.AgendaEntry
import org.bonchhub.community.feature.schedule.domain.LessonPhase
import org.bonchhub.community.feature.schedule.domain.agendaEntries
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.subjectShortName
import org.bonchhub.community.feature.schedule.ui.DayContent
import org.bonchhub.community.feature.schedule.ui.DayLoadStatus
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import org.bonchhub.community.feature.schedule.ui.WeekBoardDensity
import org.bonchhub.community.feature.schedule.ui.WeekBoardMetrics
import org.bonchhub.community.feature.schedule.ui.formatTime
import org.bonchhub.community.feature.schedule.ui.naturalRowHeight
import org.bonchhub.community.feature.schedule.ui.planWeekBoard
import org.bonchhub.community.feature.schedule.ui.weekBoardRowLines
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

private val CardPadding = 10.dp
private val HeaderSpacing = 6.dp
private val CardSpacing = 10.dp
private val HorizontalInset = 12.dp
private val VerticalInset = 12.dp
private val TypeBarWidth = 3.dp
private val NoteDotSize = 5.dp

private val HeaderLine = 20.sp
private val DetailedLine = 38.sp
private val CompactLine = 24.sp

private const val FinishedAlpha = 0.45f

private const val HighlightAlpha = 0.14f

private val ThreeColumnMinWidth = 840.dp

private val ShortBoardThreeColumnMinWidth = 720.dp

private val WideBoardMaxWidth = 1080.dp

private val WeekSwipeThreshold = 48.dp

private val RussianLocale: Locale = Locale.forLanguageTag("ru-RU")

@Composable
fun ScheduleWeekBoard(
    days: List<DayContent>,
    today: LocalDate,
    nextLessonId: String?,
    lessonPhases: Map<String, LessonPhase>,
    notedLessonIds: Set<String>,
    attendanceBadges: Map<String, LessonAttendanceBadge>,
    onOpenDay: (LocalDate) -> Unit,
    onLessonClick: (Lesson) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    comparison: Map<LocalDate, ComparisonDaySummary> = emptyMap(),
) {
    val agenda = remember(days) { days.map { it.date to agendaEntries(it.lessons) } }
    val status = days.firstOrNull()?.status ?: DayLoadStatus.LOADING
    val isEmpty = agenda.all { (_, entries) -> entries.isEmpty() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .weekSwipe(onPreviousWeek = onPreviousWeek, onNextWeek = onNextWeek),
    ) {
        val viewport = maxHeight
        val scroll = rememberScrollState()
        val short = maxWidth >= ShortBoardThreeColumnMinWidth && maxWidth > maxHeight
        val columns = if (maxWidth >= ThreeColumnMinWidth || short) 3 else 2

        when {
            isEmpty && status == DayLoadStatus.FAILED -> FullHeight(viewport, scroll) {
                MessageState(
                    icon = Icons.Default.Warning,
                    title = stringResource(R.string.schedule_error_unknown),
                    body = stringResource(R.string.schedule_error_network),
                    tint = MaterialTheme.colorScheme.error,
                    action = {
                        Button(onClick = onRetry) { Text(stringResource(R.string.schedule_retry)) }
                    },
                )
            }

            isEmpty && status == DayLoadStatus.READY -> FullHeight(viewport, scroll) {
                MessageState(
                    icon = Icons.Default.CheckCircle,
                    title = stringResource(R.string.schedule_week_empty),
                    body = stringResource(R.string.schedule_empty_day_hint),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            else -> Board(
                agenda = agenda,
                columns = columns,
                isLoading = isEmpty,
                viewport = viewport,
                scroll = scroll,
                today = today,
                nextLessonId = nextLessonId,
                lessonPhases = lessonPhases,
                notedLessonIds = notedLessonIds,
                attendanceBadges = attendanceBadges,
                onOpenDay = onOpenDay,
                onLessonClick = onLessonClick,
                comparison = comparison,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = if (columns == 3) WideBoardMaxWidth else MaxContentWidth),
            )
        }
    }
}

@Composable
private fun FullHeight(
    viewport: Dp,
    scroll: ScrollState,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .heightIn(min = viewport),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun Board(
    agenda: List<Pair<LocalDate, List<AgendaEntry>>>,
    columns: Int,
    isLoading: Boolean,
    viewport: Dp,
    scroll: ScrollState,
    today: LocalDate,
    nextLessonId: String?,
    lessonPhases: Map<String, LessonPhase>,
    notedLessonIds: Set<String>,
    attendanceBadges: Map<String, LessonAttendanceBadge>,
    onOpenDay: (LocalDate) -> Unit,
    onLessonClick: (Lesson) -> Unit,
    comparison: Map<LocalDate, ComparisonDaySummary>,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val metrics = with(density) {
        WeekBoardMetrics(
            header = HeaderLine.toDp().value,
            detailedLine = DetailedLine.toDp().value,
            compactLine = CompactLine.toDp().value,
            cardPadding = CardPadding.value,
            headerSpacing = HeaderSpacing.value,
            cardSpacing = CardSpacing.value,
            verticalInset = VerticalInset.value,
        )
    }
    val linesPerDay = agenda.map { (date, entries) ->
        if (isLoading) 2 else entries.size.coerceAtLeast(1) + comparison[date].comparisonLineCount()
    }
    val rowLines = weekBoardRowLines(linesPerDay, columns)
    val plan = planWeekBoard(rowLines, viewport.value, metrics)
    val compact = plan.density != WeekBoardDensity.DETAILED
    val line = (if (compact) metrics.compactLine else metrics.detailedLine).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .heightIn(min = viewport)
            .padding(horizontal = HorizontalInset, vertical = VerticalInset),
        verticalArrangement = Arrangement.spacedBy(CardSpacing),
    ) {
        agenda.chunked(columns).forEachIndexed { rowIndex, pair ->
            val rowHeight = naturalRowHeight(rowLines[rowIndex], line.value, metrics) + plan.extraPerRow
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight.dp),
                horizontalArrangement = Arrangement.spacedBy(CardSpacing),
            ) {
                pair.forEach { (date, entries) ->
                    DayCard(
                        date = date,
                        entries = entries,
                        isToday = date == today,
                        isPast = date.isBefore(today),
                        isLoading = isLoading,
                        line = line,
                        compact = compact,
                        headerHeight = metrics.header.dp,
                        nextLessonId = nextLessonId,
                        lessonPhases = lessonPhases,
                        notedLessonIds = notedLessonIds,
                        attendanceBadges = attendanceBadges,
                        onOpenDay = { onOpenDay(date) },
                        onLessonClick = onLessonClick,
                        comparison = comparison[date],
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCard(
    date: LocalDate,
    entries: List<AgendaEntry>,
    isToday: Boolean,
    isPast: Boolean,
    isLoading: Boolean,
    line: Dp,
    compact: Boolean,
    headerHeight: Dp,
    nextLessonId: String?,
    lessonPhases: Map<String, LessonPhase>,
    notedLessonIds: Set<String>,
    attendanceBadges: Map<String, LessonAttendanceBadge>,
    onOpenDay: () -> Unit,
    onLessonClick: (Lesson) -> Unit,
    comparison: ComparisonDaySummary?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val lessonCount = entries.sumOf { it.lessons.size }

    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerLow)
            .then(
                if (isToday) Modifier.border(1.5.dp, scheme.primary.copy(alpha = 0.6f), shape) else Modifier,
            )
            .padding(CardPadding),
        verticalArrangement = Arrangement.spacedBy(HeaderSpacing),
    ) {
        val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, RussianLocale)
            .replaceFirstChar { it.uppercase(RussianLocale) }
        val openLabel = stringResource(R.string.schedule_week_open_day)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = openLabel, onClick = onOpenDay)
                .semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = dayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isToday) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (lessonCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.pairs, lessonCount, lessonCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        when {
            isLoading -> SkeletonLines(line)

            else -> Column {
                if (entries.isEmpty()) {
                    Text(
                        text = stringResource(R.string.schedule_week_free_day),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.height(line).padding(start = 4.dp),
                    )
                }
                dayLines(entries, comparison?.windows.orEmpty()).forEach { dayLine ->
                    when (dayLine) {
                        is DayLine.Entry -> EntryRow(
                            entry = dayLine.entry,
                            isPast = isPast,
                            line = line,
                            compact = compact,
                            nextLessonId = nextLessonId,
                            lessonPhases = lessonPhases,
                            notedLessonIds = notedLessonIds,
                            attendanceBadges = attendanceBadges,
                            onClick = onLessonClick,
                        )
                        is DayLine.Window -> SharedTimeLine(
                            title = stringResource(R.string.comparison_week_break),
                            detail = "${dayLine.span.start.formatTime()}–${dayLine.span.end.formatTime()}",
                            compactTime = dayLine.span.start.formatTime(),
                            spoken = stringResource(
                                R.string.comparison_break_spoken,
                                dayLine.span.start.formatTime(),
                                dayLine.span.end.formatTime(),
                                spokenDuration(dayLine.span.length.toMinutes().toInt()),
                            ),
                            line = line,
                            compact = compact,
                        )
                    }
                }
                comparison?.end?.takeIf { it.isTogether }?.let { end ->
                    val clock = end.at.formatTime()
                    SharedTimeLine(
                        title = stringResource(R.string.comparison_week_home_together),
                        detail = stringResource(R.string.comparison_week_at, clock),
                        compactTime = clock,
                        spoken = stringResource(R.string.comparison_week_home_spoken, clock),
                        line = line,
                        compact = compact,
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryRow(
    entry: AgendaEntry,
    isPast: Boolean,
    line: Dp,
    compact: Boolean,
    nextLessonId: String?,
    lessonPhases: Map<String, LessonPhase>,
    notedLessonIds: Set<String>,
    attendanceBadges: Map<String, LessonAttendanceBadge>,
    onClick: (Lesson) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accents = LocalAccentPalette.current
    val typeAccent = entry.first.type.colors().accent

    val phases = entry.lessons.map { lessonPhases[it.id] }
    val badges = entry.lessons.map { attendanceBadges[it.id] }
    val offersAttendance = LessonAttendanceBadge.OPEN in badges
    val isOngoing = phases.any { it is LessonPhase.Ongoing }
    val isFinished = phases.all { it is LessonPhase.Finished }
    val isNext = entry.lessons.any { it.id == nextLessonId }
    val mark = badges.takeIf { all -> all.all { it == LessonAttendanceBadge.MARKED || it == LessonAttendanceBadge.MARKED_AUTOMATICALLY } }
        ?.let { all -> if (LessonAttendanceBadge.MARKED_AUTOMATICALLY in all) accents.teal else accents.green }
    val hasNote = entry.lessons.any { it.id in notedLessonIds }

    val highlight = when {
        offersAttendance -> accents.orange.accent
        isOngoing -> typeAccent
        isNext -> scheme.primary
        else -> null
    }

    val name = subjectShortName(entry.first.subject)
    val time = timeRange(entry)
    val room = formatRooms(entry.first.rooms).substringBefore(';').trim()
    val spoken = entrySpokenText(entry, time, room, offersAttendance, isOngoing, isNext, mark != null, hasNote)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(line)
            .alpha(if (isFinished && !offersAttendance) FinishedAlpha else 1f)
            .clip(RoundedCornerShape(8.dp))
            .background(highlight?.copy(alpha = HighlightAlpha)?.compositeOver(scheme.surfaceContainerLow) ?: Color.Transparent)
            .clickable { onClick(lessonToOpen(entry, lessonPhases, isPast)) }
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(TypeBarWidth)
                .fillMaxHeight()
                .padding(vertical = if (compact) 4.dp else 5.dp)
                .clip(CircleShape)
                .background(typeAccent),
        )
        Spacer(Modifier.width(7.dp))
        if (compact) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                entry.start?.let { start ->
                    Text(
                        text = start.formatTime(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOf(time, room).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Accessories(entry = entry, typeAccent = typeAccent, mark = mark?.accent, hasNote = hasNote)
    }
}

private fun ComparisonDaySummary?.comparisonLineCount(): Int {
    if (this == null) return 0
    return windows.size + if (end?.isTogether == true) 1 else 0
}

private sealed interface DayLine {
    data class Entry(val entry: AgendaEntry) : DayLine
    data class Window(val span: TimeSpan) : DayLine
}

private fun dayLines(entries: List<AgendaEntry>, windows: List<TimeSpan>): List<DayLine> {
    val lines = mutableListOf<DayLine>()
    var pending = windows
    entries.forEach { entry ->
        val start: LocalTime? = entry.start
        while (start != null && pending.isNotEmpty() && !start.isBefore(pending.first().end)) {
            lines += DayLine.Window(pending.first())
            pending = pending.drop(1)
        }
        lines += DayLine.Entry(entry)
    }
    return lines + pending.map { DayLine.Window(it) }
}

@Composable
private fun SharedTimeLine(
    title: String,
    detail: String,
    compactTime: String,
    spoken: String,
    line: Dp,
    compact: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(line)
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DottedBar(
            color = scheme.outline,
            modifier = Modifier
                .width(TypeBarWidth)
                .padding(vertical = if (compact) 4.dp else 5.dp),
        )
        Spacer(Modifier.width(7.dp))
        if (compact) {
            Text(
                text = compactTime,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = LocalAccentPalette.current.green.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalAccentPalette.current.green.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Accessories(entry: AgendaEntry, typeAccent: Color, mark: Color?, hasNote: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (entry.lessons.size > 1) {
            Text(
                text = stringResource(R.string.schedule_week_double, entry.lessons.size),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = typeAccent,
            )
        }
        if (mark != null) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = mark,
                modifier = Modifier.size(12.dp),
            )
        }
        if (hasNote) {
            Box(
                modifier = Modifier
                    .size(NoteDotSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun SkeletonLines(line: Dp) {
    val alpha = rememberSkeletonAlpha()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(2) { index ->
            SkeletonBlock(
                width = if (index == 0) 110.dp else 80.dp,
                height = (line.value * 0.4f).dp,
                alpha = alpha,
            )
        }
    }
}

private fun timeRange(entry: AgendaEntry): String {
    val start = entry.start?.formatTime() ?: return ""
    val end = entry.end?.formatTime()
    return if (entry.lessons.size == 1 || end == null) start else "$start–$end"
}

private fun lessonToOpen(entry: AgendaEntry, phases: Map<String, LessonPhase>, isPast: Boolean): Lesson =
    when {
        isPast -> entry.last
        else -> entry.lessons.firstOrNull { phases[it.id] !is LessonPhase.Finished } ?: entry.last
    }

@Composable
private fun entrySpokenText(
    entry: AgendaEntry,
    time: String,
    room: String,
    offersAttendance: Boolean,
    isOngoing: Boolean,
    isNext: Boolean,
    isMarked: Boolean,
    hasNote: Boolean,
): String = buildList {
    add(entry.first.subject)
    add(stringResource(entry.first.type.labelRes))
    if (time.isNotEmpty()) add(time)
    if (entry.lessons.size > 1) {
        add(pluralStringResource(R.plurals.schedule_week_double_spoken, entry.lessons.size, entry.lessons.size))
    }
    if (room.isNotEmpty()) add(stringResource(R.string.schedule_week_room_spoken, room))
    when {
        offersAttendance -> add(stringResource(R.string.lesson_attendance_open_now))
        isOngoing -> add(stringResource(R.string.schedule_week_ongoing_spoken))
        isNext -> add(stringResource(R.string.lesson_next))
    }
    if (isMarked) add(stringResource(R.string.lesson_attendance_marked_short))
    if (hasNote) add(stringResource(R.string.schedule_week_note_spoken))
}.joinToString(", ")

@Composable
private fun Modifier.weekSwipe(onPreviousWeek: () -> Unit, onNextWeek: () -> Unit): Modifier {
    val previous by rememberUpdatedState(onPreviousWeek)
    val next by rememberUpdatedState(onNextWeek)
    return pointerInput(Unit) {
        val threshold = WeekSwipeThreshold.toPx()
        var travel = 0f
        var changed = false
        detectHorizontalDragGestures(
            onDragStart = {
                travel = 0f
                changed = false
            },
            onHorizontalDrag = { change, amount ->
                change.consume()
                travel += amount
                if (!changed && abs(travel) >= threshold) {
                    changed = true
                    if (travel < 0) next() else previous()
                }
            },
        )
    }
}
