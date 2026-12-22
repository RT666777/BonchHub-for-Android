package org.bonchhub.community.feature.diary.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatDateWithWeekday
import org.bonchhub.community.feature.diary.domain.DiaryBadge
import org.bonchhub.community.feature.diary.domain.MarkKind

@Composable
fun DiarySubjectRoute(
    subject: String,
    onBack: () -> Unit,
    viewModel: DiaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val diarySubject = uiState.subjects?.firstOrNull { it.name == subject }

    val listState = rememberLazyListState()

    DetailScaffold(title = subject, onBack = onBack) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            if (diarySubject == null || diarySubject.badges.isEmpty()) {
                MessageState(
                    icon = BonchIcons.MenuBook,
                    title = stringResource(R.string.diary_subject_empty_title),
                    body = stringResource(R.string.diary_subject_empty_body),
                    modifier = Modifier.padding(top = 64.dp),
                )
            } else {
                val badges = diarySubject.badges.reversed()
                LazyColumn(
                    state = listState,
                    modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
                ) {
                    item(key = "marks") {
                        BonchListSection(
                            items = badges,
                            header = stringResource(R.string.diary_subject_marks_header),
                            footer = diarySubject.averageGrade?.let {
                                stringResource(
                                    R.string.diary_subject_average,
                                    String.format(java.util.Locale.ROOT, "%.2f", it),
                                )
                            },
                        ) { badge, shape ->
                            BonchListRow(shape = shape) {
                                Text(
                                    text = badge.mark,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = badge.markColor(),
                                    modifier = Modifier.width(28.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                BonchRowText(
                                    title = formatDateWithWeekday(badge.date),
                                    subtitle = if (badge.kind == MarkKind.ABSENCE) {
                                        stringResource(R.string.diary_absence)
                                    } else {
                                        null
                                    },
                                    titleMaxLines = 1,
                                )
                            }
                        }
                    }

                    item(key = "absences") {
                        val absences = diarySubject.absences
                        if (absences > 0) {
                            Text(
                                text = pluralStringResource(R.plurals.absences, absences, absences),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryBadge.markColor() = with(LocalAccentPalette.current) {
    when {
        kind == MarkKind.ABSENCE -> MaterialTheme.colorScheme.onSurfaceVariant
        mark == "5" -> green.accent
        mark == "4" -> blue.accent
        mark == "3" -> orange.accent
        mark == "2" -> red.accent
        else -> MaterialTheme.colorScheme.onSurface
    }
}
