package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.cabinet.domain.TeacherSurvey
import org.bonchhub.community.feature.cabinet.domain.TeacherSurveyEntry

@Composable
fun TeacherSurveyRoute(onBack: () -> Unit, viewModel: TeacherSurveyViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CabinetPage(
        title = stringResource(R.string.menu_teacher_survey),
        icon = BonchIcons.HowToReg,
        emptyTitle = stringResource(R.string.teacher_survey_empty_title),
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        isEmpty = { it.entries.isEmpty() },
    ) { survey ->
        item(key = "status") { SurveyStatus(survey) }
        survey.entries.groupBy { it.term }.forEach { (term, entries) ->
            item(key = "term-$term") {
                BonchListSection(
                    items = entries.sortedBy { it.isDone },
                    header = term.ifEmpty { stringResource(R.string.menu_teachers) },
                ) { entry, shape -> SurveyRow(entry, shape) }
            }
        }
        item(key = "privacy") {
            Text(
                text = stringResource(R.string.teacher_survey_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun SurveyStatus(survey: TeacherSurvey) {
    val palette = LocalAccentPalette.current
    val left = survey.waiting
    StatusCard(
        icon = if (left == 0) BonchIcons.CheckCircle else BonchIcons.HowToReg,
        accent = if (left == 0) palette.green else palette.orange,
        title = if (left == 0) {
            stringResource(R.string.teacher_survey_done)
        } else {
            pluralStringResource(R.plurals.teacher_survey_left, left, left)
        },
        body = stringResource(R.string.teacher_survey_progress, survey.done, survey.entries.size),
        progress = survey.done.toFloat() / survey.entries.size,
        showsCabinetButton = left > 0,
    )
}

@Composable
private fun SurveyRow(entry: TeacherSurveyEntry, shape: Shape) {
    val palette = LocalAccentPalette.current
    val accent = if (entry.isDone) palette.green else palette.orange
    BonchListRow(shape = shape) {
        BonchRowIcon(
            icon = if (entry.isDone) BonchIcons.CheckCircle else BonchIcons.RadioUnchecked,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = entry.teacher.ifEmpty { entry.subject },
            subtitle = entry.subject.takeIf { entry.teacher.isNotEmpty() && it.isNotEmpty() },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(if (entry.isDone) R.string.teacher_survey_row_done else R.string.teacher_survey_row_waiting),
            style = MaterialTheme.typography.labelMedium,
            color = accent.accent,
        )
    }
}
