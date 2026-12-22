package org.bonchhub.community.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette

@Composable
fun ControlFormBadge(
    control: ControlForm,
    modifier: Modifier = Modifier,
    short: Boolean = true,
) {
    val accent = control.accent()
    BonchBadge(
        text = stringResource(if (short) control.shortLabelRes else control.labelRes),
        container = accent.container,
        content = accent.onContainer,
        modifier = modifier,
    )
}

@Composable
fun GradeBadge(
    text: String,
    gradeValue: Int?,
    isPending: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAccentPalette.current
    val accent = when {
        isPending -> null
        gradeValue != null -> when (gradeValue) {
            5 -> palette.green
            4 -> palette.blue
            3 -> palette.orange
            else -> palette.red
        }
        text.trim().startsWith("не", ignoreCase = true) -> palette.red
        else -> palette.green
    }

    BonchBadge(
        text = if (isPending) "—" else text,
        container = accent?.container ?: MaterialTheme.colorScheme.surfaceContainerHighest,
        content = accent?.onContainer ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
fun ControlForm.accent(): AccentColors = with(LocalAccentPalette.current) {
    when (this@accent) {
        ControlForm.EXAM -> purple
        ControlForm.CREDIT -> green
        ControlForm.GRADED_CREDIT -> teal
        ControlForm.COURSE_PROJECT -> orange
        ControlForm.COURSE_WORK -> blue
        ControlForm.UNKNOWN -> AccentColors(
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val ControlForm.labelRes: Int
    get() = when (this) {
        ControlForm.EXAM -> R.string.control_exam
        ControlForm.CREDIT -> R.string.control_credit
        ControlForm.GRADED_CREDIT -> R.string.control_graded_credit
        ControlForm.COURSE_PROJECT -> R.string.control_course_project
        ControlForm.COURSE_WORK -> R.string.control_course_work
        ControlForm.UNKNOWN -> R.string.control_unknown
    }

private val ControlForm.shortLabelRes: Int
    get() = when (this) {
        ControlForm.GRADED_CREDIT -> R.string.control_graded_credit_short
        ControlForm.COURSE_PROJECT -> R.string.control_course_project_short
        ControlForm.COURSE_WORK -> R.string.control_course_work_short
        else -> labelRes
    }
