package org.bonchhub.community.feature.semester.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchBadge
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.semester.domain.CourseRecordSummary
import org.bonchhub.community.feature.semester.domain.JournalMarks
import org.bonchhub.community.feature.semester.domain.LessonPresence
import org.bonchhub.community.feature.semester.domain.LessonRecord
import org.bonchhub.community.feature.semester.domain.SemesterRecord
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun markColor(mark: String): Color = with(LocalAccentPalette.current) {
    if (JournalMarks.absenceCount(mark) > 0) return red.accent
    when (JournalMarks.gradeValue(mark)) {
        5 -> green.accent
        4 -> blue.accent
        3 -> orange.accent
        2 -> red.accent
        else -> MaterialTheme.colorScheme.onSurface
    }
}

@Composable
fun averageColor(average: Double): Color = markColor(average.roundToInt().coerceIn(2, 5).toString())

fun formatAverage(average: Double): String = String.format(RussianLocale, "%.1f", average)

@Composable
fun presenceColor(presence: LessonPresence): Color = with(LocalAccentPalette.current) {
    when (presence) {
        LessonPresence.MARKED -> green.accent
        LessonPresence.MARKED_AUTOMATICALLY -> teal.accent
        LessonPresence.ABSENT -> red.accent
        LessonPresence.UNKNOWN -> Color.Transparent
    }
}

@Composable
fun recordProvenance(record: SemesterRecord): String = stringResource(
    if (record.hasAttendanceData) {
        R.string.semester_record_provenance_attendance
    } else {
        R.string.semester_record_provenance_journal
    },
)

@Composable
fun CourseRecordPills(summary: CourseRecordSummary, modifier: Modifier = Modifier) {
    val accents = LocalAccentPalette.current
    val average = summary.average
    val spoken = buildList {
        if (summary.absences > 0) {
            add(pluralStringResource(R.plurals.absences, summary.absences, summary.absences))
        }
        if (average != null) add(stringResource(R.string.semester_record_average_short_spoken, formatAverage(average)))
    }.joinToString(", ")

    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (summary.absences > 0) {
            BonchBadge(
                text = stringResource(R.string.semester_record_absences_pill, summary.absences),
                container = accents.red.container,
                content = accents.red.onContainer,
            )
        }
        if (average != null) {
            val family = when (average.roundToInt()) {
                5 -> accents.green
                4 -> accents.blue
                3 -> accents.orange
                else -> accents.red
            }
            BonchBadge(
                text = stringResource(R.string.semester_record_average_pill, formatAverage(average)),
                container = family.container,
                content = family.onContainer,
            )
        }
    }
}

@Composable
fun CourseRecordSummaryTiles(
    summary: CourseRecordSummary,
    showsAttendance: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val secondary = SpanStyle(
        color = scheme.onSurfaceVariant,
        fontWeight = FontWeight.Normal,
        fontSize = MaterialTheme.typography.bodyMedium.fontSize,
    )
    val tiles = buildList {
        if (showsAttendance) {
            add(
                Triple(
                    stringResource(R.string.semester_record_tile_marked),
                    buildAnnotatedString {
                        append(summary.markedCount.toString())
                        withStyle(secondary) {
                            append(stringResource(R.string.semester_record_tile_of, summary.passedCount))
                        }
                    },
                    stringResource(R.string.semester_record_marked_spoken, summary.markedCount, summary.passedCount),
                ),
            )
        }
        add(
            Triple(
                stringResource(R.string.semester_record_tile_absences),
                buildAnnotatedString {
                    withStyle(SpanStyle(color = if (summary.absences > 0) markColor("Н") else scheme.onSurface)) {
                        append(stringResource(R.string.semester_record_absences_pill, summary.absences))
                    }
                },
                if (summary.absences > 0) {
                    pluralStringResource(R.plurals.absences, summary.absences, summary.absences)
                } else {
                    stringResource(R.string.semester_record_no_absences_spoken)
                },
            ),
        )
        val average = summary.average
        add(
            Triple(
                stringResource(R.string.semester_record_tile_average),
                buildAnnotatedString {
                    if (average == null) {
                        withStyle(SpanStyle(color = scheme.onSurfaceVariant)) { append("—") }
                    } else {
                        withStyle(SpanStyle(color = averageColor(average))) { append(formatAverage(average)) }
                        withStyle(secondary) {
                            append(stringResource(R.string.semester_record_tile_count, summary.gradeValues.size))
                        }
                    }
                },
                if (average == null) {
                    stringResource(R.string.semester_record_no_grades_spoken)
                } else {
                    stringResource(
                        R.string.semester_record_average_spoken,
                        formatAverage(average),
                        pluralStringResource(R.plurals.grades, summary.gradeValues.size, summary.gradeValues.size),
                    )
                },
            ),
        )
    }

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
        tiles.forEachIndexed { index, (title, value, spoken) ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .background(scheme.surfaceContainerHigh, horizontalTileShape(index, tiles.size))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .clearAndSetSemantics { contentDescription = spoken },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun horizontalTileShape(index: Int, count: Int): RoundedCornerShape {
    val outer = BonchListDefaults.OuterCorner
    val joint = BonchListDefaults.JointCorner
    val start = if (index <= 0) outer else joint
    val end = if (index >= count - 1) outer else joint
    return RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
}

val LessonPresenceColumnWidth = 22.dp

@Composable
fun LessonPresenceMark(presence: LessonPresence, modifier: Modifier = Modifier) {
    Box(modifier = modifier.width(LessonPresenceColumnWidth), contentAlignment = Alignment.Center) {
        when (presence) {
            LessonPresence.MARKED, LessonPresence.MARKED_AUTOMATICALLY -> Icon(
                imageVector = BonchIcons.CheckCircle,
                contentDescription = null,
                tint = presenceColor(presence),
                modifier = Modifier.size(18.dp),
            )
            LessonPresence.ABSENT -> Text(
                text = stringResource(R.string.semester_record_absence_mark),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = presenceColor(presence),
            )
            LessonPresence.UNKNOWN -> Unit
        }
    }
}

@Composable
fun LessonGrades(grades: List<String>, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        grades.forEach { grade ->
            Text(
                text = grade,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = markColor(grade),
            )
        }
    }
}

@Composable
fun DayMarksBadge(marks: List<String>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
            .padding(horizontal = 8.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        marks.forEach { mark ->
            Text(
                text = mark,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = markColor(mark),
            )
        }
    }
}

@Composable
fun LessonRecord.spoken(includesDayMarks: Boolean): String {
    val and = stringResource(R.string.semester_record_and)
    return buildList {
        when (presence) {
            LessonPresence.MARKED -> add(stringResource(R.string.lesson_attendance_marked_short).lowercase())
            LessonPresence.MARKED_AUTOMATICALLY ->
                add(stringResource(R.string.lesson_attendance_automatic_short).lowercase())
            LessonPresence.ABSENT -> add(stringResource(R.string.semester_record_absent_spoken))
            LessonPresence.UNKNOWN -> Unit
        }
        if (grades.isNotEmpty()) add(stringResource(R.string.semester_record_grades_spoken, grades.joinToString(and)))
        if (includesDayMarks && sharedDayMarks.isNotEmpty()) {
            add(stringResource(R.string.semester_record_day_marks_spoken, sharedDayMarks.joinToString(and)))
        }
    }.joinToString(", ")
}

private val RussianLocale: Locale = Locale.forLanguageTag("ru-RU")
