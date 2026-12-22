package org.bonchhub.community.feature.semester.ui.components

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.schedule.ui.components.labelRes
import org.bonchhub.community.feature.semester.domain.CourseKind
import org.bonchhub.community.feature.semester.domain.CourseRow
import org.bonchhub.community.feature.semester.domain.CourseStanding
import org.bonchhub.community.feature.semester.domain.LessonPresence
import org.bonchhub.community.feature.semester.domain.LessonRecord
import java.time.LocalDateTime

private const val MaxSegments = 24

private val SegmentGap = 3.dp

private val LabelGap = 3.dp

private val AbsentStroke = 1.5.dp

private const val MinLabelScale = 0.5f

private const val PassedAlpha = 0.35f

@Composable
fun CourseProgressScale(
    total: Int,
    passed: Int,
    color: Color,
    modifier: Modifier = Modifier,
    highlight: Int? = null,
    height: Dp = 6.dp,
    records: List<LessonRecord>? = null,
) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val highlighted = (highlight ?: passed) - 1
    val marks = records?.takeIf { it.size == total && total in 1..MaxSegments }
    val absentColor = LocalAccentPalette.current.red.accent

    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val labelTexts = marks?.map { it.segmentLabel() }
    val labelColors = labelTexts?.mapIndexed { index, label ->
        when {
            label == null -> Color.Unspecified
            marks[index].grades.size == 1 -> markColor(marks[index].grades.single())
            marks[index].grades.isEmpty() -> absentColor
            else -> MaterialTheme.colorScheme.onSurface
        }
    }
    val labels = remember(labelTexts, labelStyle, measurer) {
        labelTexts?.takeIf { texts -> texts.any { it != null } }
            ?.map { text -> text?.let { measurer.measure(it, labelStyle, maxLines = 1, softWrap = false) } }
    }
    val labelHeight = with(LocalDensity.current) {
        labels?.firstNotNullOfOrNull { it }?.size?.height?.toDp() ?: 0.dp
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(if (labels != null) height + LabelGap + labelHeight else height),
    ) {
        val barHeight = height.toPx()
        val radius = CornerRadius(barHeight / 2, barHeight / 2)
        when {
            total <= 0 -> drawRoundRect(track, size = Size(size.width, barHeight), cornerRadius = radius)

            total <= MaxSegments -> {
                val gap = SegmentGap.toPx()
                val width = (size.width - gap * (total - 1)) / total
                val stroke = AbsentStroke.toPx()
                repeat(total) { index ->
                    val left = index * (width + gap)
                    val mark = marks?.get(index)
                    if (mark?.presence == LessonPresence.ABSENT) {
                        drawRoundRect(
                            color = absentColor,
                            topLeft = Offset(left + stroke / 2, stroke / 2),
                            size = Size(width - stroke, barHeight - stroke),
                            cornerRadius = CornerRadius((barHeight - stroke) / 2),
                            style = Stroke(stroke),
                        )
                    } else {
                        val washed = color.copy(alpha = color.alpha * PassedAlpha)
                        val fill = when {
                            mark != null -> when {
                                mark.presence.isMarked -> color
                                index < passed -> washed
                                else -> track
                            }
                            index == highlighted -> color
                            index < passed -> washed
                            else -> track
                        }
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(left, 0f),
                            size = Size(width, barHeight),
                            cornerRadius = radius,
                        )
                    }

                    val label = labels?.get(index) ?: return@repeat
                    val centre = left + width / 2
                    val top = barHeight + LabelGap.toPx()
                    val fit = (width / label.size.width).coerceIn(MinLabelScale, 1f)
                    scale(fit, pivot = Offset(centre, top + label.size.height / 2f)) {
                        drawText(
                            textLayoutResult = label,
                            color = labelColors!![index],
                            topLeft = Offset(centre - label.size.width / 2f, top),
                        )
                    }
                }
            }

            else -> {
                drawRoundRect(track, size = Size(size.width, barHeight), cornerRadius = radius)
                val fraction = (passed.toFloat() / total).coerceIn(0f, 1f)
                drawRoundRect(
                    color = color,
                    size = Size(size.width * fraction, barHeight),
                    cornerRadius = radius,
                )
            }
        }
    }
}

private fun LessonRecord.segmentLabel(): String? = when {
    grades.isNotEmpty() -> grades.joinToString(" ")
    presence == LessonPresence.ABSENT -> "Н"
    else -> null
}

@Composable
fun CourseProgressRow(
    row: CourseRow,
    now: LocalDateTime,
    modifier: Modifier = Modifier,
    showsTotal: Boolean = true,
    records: List<LessonRecord>? = null,
) {
    val passed = row.passedCount(now)
    val title = stringResource(row.kind.pluralTitleRes)
    val count = if (showsTotal) {
        stringResource(R.string.course_count_of, passed, row.total)
    } else {
        stringResource(R.string.course_count_passed, passed)
    }
    val spokenMarks = records?.let { lessons ->
        val absences = lessons.count { it.presence == LessonPresence.ABSENT }
        val grades = lessons.flatMap { it.grades }
        buildList {
            if (absences > 0) add(pluralStringResource(R.plurals.absences, absences, absences))
            if (grades.isNotEmpty()) {
                add(stringResource(R.string.semester_record_scale_grades_spoken, grades.joinToString(", ")))
            }
        }.joinToString(", ")
    }.orEmpty()
    val spoken = if (spokenMarks.isEmpty()) "$title: $count" else "$title: $count, $spokenMarks"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = count,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                color = if (passed >= row.total) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        CourseProgressScale(
            total = row.total,
            passed = passed,
            color = row.kind.lessonType.colors().accent,
            records = records,
        )
    }
}

@get:StringRes
val CourseKind.pluralTitleRes: Int
    get() = when (this) {
        CourseKind.LECTURE -> R.string.course_kind_lectures
        CourseKind.PRACTICE -> R.string.course_kind_practices
        CourseKind.LAB -> R.string.course_kind_labs
        CourseKind.OTHER -> R.string.course_kind_others
    }

@get:PluralsRes
val CourseKind.countedRes: Int
    get() = when (this) {
        CourseKind.LECTURE -> R.plurals.course_lectures
        CourseKind.PRACTICE -> R.plurals.course_practices
        CourseKind.LAB -> R.plurals.course_labs
        CourseKind.OTHER -> R.plurals.course_others
    }

@Composable
fun CourseKind.counted(count: Int): String = pluralStringResource(countedRes, count, count)

@Composable
fun CourseKind.ordinalTitle(ordinal: Int): String = stringResource(
    when (this) {
        CourseKind.LECTURE -> R.string.course_ordinal_lecture
        CourseKind.PRACTICE -> R.string.course_ordinal_practice
        CourseKind.LAB -> R.string.course_ordinal_lab
        CourseKind.OTHER -> R.string.course_ordinal_other
    },
    ordinal,
)

@Composable
fun CourseStanding.title(): String = if (isTotalKnown) {
    stringResource(R.string.course_standing_of, stringResource(kind.lessonType.labelRes), ordinal, total)
} else {
    kind.ordinalTitle(ordinal)
}

@Composable
fun CourseStanding.shortText(): String = if (isTotalKnown) {
    stringResource(R.string.course_standing_short_of, ordinal, total)
} else {
    stringResource(R.string.course_standing_short_number, ordinal)
}

@Composable
fun CourseStanding.spokenText(): String {
    val kindName = stringResource(kind.lessonType.labelRes)
    return if (isTotalKnown) {
        stringResource(R.string.course_standing_spoken_of, kindName, ordinal, total)
    } else {
        stringResource(R.string.course_standing_spoken_number, kindName, ordinal)
    }
}
