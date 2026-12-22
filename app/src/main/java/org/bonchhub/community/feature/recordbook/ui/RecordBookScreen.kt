package org.bonchhub.community.feature.recordbook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.ControlFormBadge
import org.bonchhub.community.core.designsystem.component.GradeBadge
import org.bonchhub.community.core.designsystem.component.SectionPage
import org.bonchhub.community.core.ui.formatFullDate
import org.bonchhub.community.feature.recordbook.domain.RecordBook
import org.bonchhub.community.feature.recordbook.domain.RecordBookEntry

@Composable
fun RecordBookRoute(
    onBack: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    viewModel: RecordBookViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RecordBookScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenTeacher = onOpenTeacher,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )
}

@Composable
fun RecordBookScreen(
    uiState: RecordBookUiState,
    onBack: () -> Unit,
    onOpenTeacher: (Int) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
) {
    SectionPage(
        title = stringResource(R.string.menu_record_book),
        onBack = onBack,
        content = uiState.recordBook,
        status = uiState.status,
        onRefresh = onRefresh,
        onRetry = onRetry,
        emptyIcon = BonchIcons.Description,
        emptyTitle = stringResource(R.string.record_book_empty_title),
        emptyBody = stringResource(R.string.record_book_empty_body),
        isEmpty = { it.semesters.isEmpty() },
    ) { book: RecordBook ->
        book.averageGrade?.let { average ->
            item(key = "average") {
                AverageCard(average = average, gradedCount = book.gradedCount)
            }
        }

        book.semesters.forEach { semester ->
            item(key = semester.id) {
                BonchListSection(
                    items = semester.entries,
                    header = stringResource(
                        R.string.academic_semester_title,
                        semester.course,
                        semester.semester,
                    ),
                    footer = semester.averageGrade?.let {
                        stringResource(R.string.record_book_semester_average, it.formatGrade())
                    },
                ) { entry, shape ->
                    EntryRow(entry = entry, shape = shape, onOpenTeacher = onOpenTeacher)
                }
            }
        }
    }
}

@Composable
private fun AverageCard(average: Double, gradedCount: Int) {
    BonchListRow(
        shape = BonchListDefaults.RowShape,
        modifier = Modifier.padding(top = 12.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.record_book_average),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = average.formatGrade(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = pluralStringResource(R.plurals.grades, gradedCount, gradedCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryRow(
    entry: RecordBookEntry,
    shape: Shape,
    onOpenTeacher: (Int) -> Unit,
) {
    val linkable = entry.teachers.mapNotNull { it.teacherId }
    val singleTeacher = linkable.singleOrNull()

    BonchListRow(
        shape = shape,
        onClick = singleTeacher?.let { id -> { onOpenTeacher(id) } },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                GradeBadge(
                    text = entry.grade,
                    gradeValue = entry.gradeValue,
                    isPending = entry.isPending,
                )
            }

            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                ControlFormBadge(entry.control)
                entry.hours?.let { hours ->
                    Text(
                        text = stringResource(R.string.study_plan_hours_total, hours),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                entry.date?.let { date ->
                    Text(
                        text = formatFullDate(date),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (entry.teachers.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    entry.teachers.forEach { teacher ->
                        val id = teacher.teacherId
                        Text(
                            text = teacher.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (id != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = if (id != null && singleTeacher == null) {
                                Modifier.clickable { onOpenTeacher(id) }
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun Double.formatGrade(): String = String.format(java.util.Locale.ROOT, "%.2f", this)
