package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.lesson.domain.LessonAttendanceState
import org.bonchhub.community.feature.schedule.ui.formatTime

@Composable
fun AttendanceSection(
    state: LessonAttendanceState,
    hasAccount: Boolean,
    isToday: Boolean,
    isMarking: Boolean,
    onMark: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccentPalette.current

    when {
        state is LessonAttendanceState.Marked -> BonchListSection(
            modifier = modifier,
            header = stringResource(R.string.lesson_attendance_header),
        ) {
            val family = if (state.mark.isAutomatic) accents.teal else accents.green
            BonchListRow(shape = BonchListDefaults.RowShape) {
                BonchRowIcon(
                    icon = Icons.Default.CheckCircle,
                    container = family.container,
                    tint = family.accent,
                )
                Spacer(Modifier.size(12.dp))
                BonchRowText(
                    title = stringResource(
                        if (state.mark.isAutomatic) {
                            R.string.lesson_attendance_automatic
                        } else {
                            R.string.lesson_attendance_manual
                        },
                    ),
                    subtitle = state.mark.markedAt
                        ?.toLocalTime()
                        ?.let { stringResource(R.string.lesson_attendance_at, it.formatTime()) },
                )
            }
        }

        state is LessonAttendanceState.Open -> BonchListSection(
            modifier = modifier,
            header = stringResource(R.string.lesson_attendance_header),
            footer = stringResource(R.string.lesson_attendance_open_footer),
        ) {
            Button(
                onClick = onMark,
                enabled = !isMarking,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isMarking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.lesson_attendance_mark))
                }
            }
        }

        state is LessonAttendanceState.Silent && hasAccount && isToday -> BonchListSection(
            modifier = modifier,
            header = stringResource(R.string.lesson_attendance_header),
        ) {
            BonchListRow(shape = BonchListDefaults.RowShape) {
                BonchRowIcon(
                    icon = Icons.Default.CheckCircle,
                    container = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    enabled = false,
                )
                Spacer(Modifier.size(12.dp))
                BonchRowText(
                    title = stringResource(R.string.lesson_attendance_closed),
                    subtitle = stringResource(R.string.lesson_attendance_closed_subtitle),
                )
            }
        }

        else -> Unit
    }
}
