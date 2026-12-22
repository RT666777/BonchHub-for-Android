package org.bonchhub.community.feature.schedule.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.ui.DayChip
import org.bonchhub.community.feature.schedule.ui.WeekCaption
import org.bonchhub.community.feature.schedule.ui.formatFullDay
import org.bonchhub.community.feature.schedule.ui.formatShortDayName
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

private val DayCellHeight = 56.dp
private val DayCellCorner = 18.dp

private val DayCellGap = 6.dp

private const val PillStretch = 0.16f

private const val FreeDayAlpha = 0.45f

private val DayStripInset = 9.dp

@Composable
fun WeekSelector(
    weekStart: LocalDate,
    caption: WeekCaption,
    chips: List<DayChip>,
    selectionOffset: (weekStart: LocalDate) -> Float,
    onDaySelected: (LocalDate) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onWeekRangeClick: () -> Unit,
    modifier: Modifier = Modifier,
    commonBreakDays: Set<LocalDate> = emptySet(),
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .weekSwipe(onPreviousWeek = onPreviousWeek, onNextWeek = onNextWeek),
    ) {
        AnimatedContent(
            targetState = WeekState(weekStart, caption, chips, commonBreakDays),
            contentKey = { it.weekStart },
            transitionSpec = {
                val direction = if (targetState.weekStart > initialState.weekStart) {
                    SlideDirection.Left
                } else {
                    SlideDirection.Right
                }
                (slideIntoContainer(direction, BonchMotion.Slide) + fadeIn(BonchMotion.Effects))
                    .togetherWith(
                        slideOutOfContainer(direction, BonchMotion.Slide) +
                            fadeOut(BonchMotion.Effects),
                    )
            },
            label = "week",
        ) { week ->
            Column {
                WeekRangeRow(
                    caption = week.caption,
                    onPreviousWeek = onPreviousWeek,
                    onNextWeek = onNextWeek,
                    onClick = onWeekRangeClick,
                )
                DayStrip(
                    chips = week.chips,
                    commonBreakDays = week.commonBreakDays,
                    selectionOffset = { selectionOffset(week.weekStart) },
                    onDaySelected = onDaySelected,
                )
            }
        }
    }
}

private data class WeekState(
    val weekStart: LocalDate,
    val caption: WeekCaption,
    val chips: List<DayChip>,
    val commonBreakDays: Set<LocalDate>,
)

@Composable
private fun Modifier.weekSwipe(
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
): Modifier {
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
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                travel += dragAmount
                if (!changed && abs(travel) >= threshold) {
                    changed = true
                    if (travel < 0) next() else previous()
                }
            },
        )
    }
}

private val WeekSwipeThreshold = 48.dp

@Composable
private fun WeekRangeRow(
    caption: WeekCaption,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPreviousWeek) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.schedule_previous_week),
            )
        }
        WeekCaptionText(
            caption = caption,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    onClickLabel = stringResource(R.string.schedule_pick_week),
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 8.dp),
        )
        IconButton(onClick = onNextWeek) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.schedule_next_week),
            )
        }
    }
}

@Composable
private fun WeekCaptionText(caption: WeekCaption, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.titleSmall
    val week = caption.week
    val forms = if (week == null) {
        listOf(caption.dates, caption.shortDates)
    } else {
        val parity = stringResource(
            if (week.isEven) R.string.schedule_week_even else R.string.schedule_week_odd,
        )
        val full = stringResource(R.string.schedule_week_number, week.number)
        val short = stringResource(R.string.schedule_week_number_short, week.number)
        listOf(
            stringResource(R.string.schedule_week_caption, caption.dates, full, parity),
            stringResource(R.string.schedule_week_caption, caption.dates, short, parity),
            stringResource(R.string.schedule_week_caption, caption.shortDates, short, parity),
        )
    }
    val spoken = if (week == null) {
        caption.dates
    } else {
        stringResource(
            R.string.schedule_week_caption_spoken,
            caption.dates,
            stringResource(R.string.schedule_week_number, week.number),
            stringResource(if (week.isEven) R.string.schedule_week_even else R.string.schedule_week_odd),
        )
    }
    val measurer = rememberTextMeasurer(cacheSize = 4)

    BoxWithConstraints(
        modifier = modifier.semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        val available = constraints.maxWidth
        val text = remember(forms, available, style) {
            forms.firstOrNull { form ->
                measurer.measure(form, style, maxLines = 1, softWrap = false).size.width <= available
            } ?: forms.last()
        }
        Text(
            text = text,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        )
    }
}

@Composable
private fun DayStrip(
    chips: List<DayChip>,
    commonBreakDays: Set<LocalDate>,
    selectionOffset: () -> Float,
    onDaySelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(DayCellHeight)
            .padding(horizontal = DayStripInset)
            .drawBehind {
                val pill = selectionPill(selectionOffset(), size.width, DayCellGap.toPx())
                drawRoundRect(
                    color = pillColor,
                    topLeft = Offset(pill.left, 0f),
                    size = Size(pill.width, size.height),
                    cornerRadius = CornerRadius(DayCellCorner.toPx()),
                )
            },
    ) {
        DayRow(chips = chips, commonBreakDays = commonBreakDays, onPill = false, modifier = Modifier.paintedOutsidePill(selectionOffset))
        DayRow(chips = chips, commonBreakDays = commonBreakDays, onPill = true, modifier = Modifier.paintedInsidePill(selectionOffset))
        DayTouchTargets(chips = chips, commonBreakDays = commonBreakDays, onDaySelected = onDaySelected)
    }
}

@Composable
private fun DayRow(
    chips: List<DayChip>,
    commonBreakDays: Set<LocalDate>,
    onPill: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxSize().clearAndSetSemantics {},
    ) {
        chips.forEach { chip ->
            DayCell(
                chip = chip,
                hasCommonBreak = chip.date in commonBreakDays,
                onPill = onPill,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun DayCell(
    chip: DayChip,
    hasCommonBreak: Boolean,
    onPill: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val labelColor = if (onPill) scheme.onPrimary else scheme.onSurfaceVariant
    val dayColor = when {
        onPill -> scheme.onPrimary
        chip.isToday -> scheme.primary
        else -> scheme.onSurface
    }
    val examColor = if (onPill) scheme.onPrimary else LessonType.EXAM.colors().accent
    val breakColor = if (onPill) scheme.onPrimary else LocalAccentPalette.current.green.accent

    val contentAlpha by animateFloatAsState(
        targetValue = if (onPill || chip.hasLessons) 1f else FreeDayAlpha,
        animationSpec = BonchMotion.Effects,
        label = "dayAlpha",
    )

    Column(
        modifier = modifier.graphicsLayer { alpha = contentAlpha },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = chip.date.formatShortDayName(),
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = chip.date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (chip.isToday) FontWeight.Bold else FontWeight.Medium,
            color = dayColor,
        )
        Spacer(Modifier.height(3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (chip.hasExams || !hasCommonBreak) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(if (chip.hasExams) examColor else Color.Transparent),
                )
            }
            if (hasCommonBreak) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(breakColor),
                )
            }
        }
    }
}

@Composable
private fun DayTouchTargets(
    chips: List<DayChip>,
    commonBreakDays: Set<LocalDate>,
    onDaySelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val todayLabel = stringResource(R.string.schedule_today)
    val freeLabel = stringResource(R.string.schedule_day_free)
    val breakLabel = stringResource(R.string.comparison_day_has_break)

    Row(modifier = modifier.fillMaxSize()) {
        chips.forEach { chip ->
            val hasCommonBreak = chip.date in commonBreakDays
            val description = remember(chip, hasCommonBreak, todayLabel, freeLabel, breakLabel) {
                buildString {
                    append(chip.date.formatFullDay())
                    if (chip.isToday) append(", ").append(todayLabel)
                    if (!chip.hasLessons) append(", ").append(freeLabel)
                    if (hasCommonBreak) append(", ").append(breakLabel)
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = DayCellGap / 2)
                    .clip(RoundedCornerShape(DayCellCorner))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onDaySelected(chip.date) }
                    .semantics {
                        contentDescription = description
                        selected = chip.isSelected
                        role = Role.Tab
                    },
            )
        }
    }
}

private fun Modifier.paintedOutsidePill(selectionOffset: () -> Float) = drawWithContent {
    val pill = selectionPill(selectionOffset(), size.width, DayCellGap.toPx())
    clipRect(right = pill.left) { this@drawWithContent.drawContent() }
    clipRect(left = pill.right) { this@drawWithContent.drawContent() }
}

private fun Modifier.paintedInsidePill(selectionOffset: () -> Float) = drawWithContent {
    val pill = selectionPill(selectionOffset(), size.width, DayCellGap.toPx())
    clipRect(left = pill.left, right = pill.right) { this@drawWithContent.drawContent() }
}

@Immutable
internal data class SelectionPill(val left: Float, val width: Float) {
    val right: Float get() = left + width
}

internal fun selectionPill(offset: Float, rowWidth: Float, gap: Float): SelectionPill {
    val cell = rowWidth / STUDY_DAYS_PER_WEEK
    val stretch = PillStretch * cell * sin((offset - floor(offset)) * PI).toFloat()
    return SelectionPill(
        left = offset * cell - stretch / 2f + gap / 2f,
        width = cell + stretch - gap,
    )
}
