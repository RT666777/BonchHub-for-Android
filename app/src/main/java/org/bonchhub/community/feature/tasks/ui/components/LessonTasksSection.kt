package org.bonchhub.community.feature.tasks.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchHeaderAction
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.feature.tasks.ui.TaskRowModel

@Composable
fun LessonTasksSection(
    rows: List<TaskRowModel>,
    onToggle: (TaskRowModel) -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        BonchSectionHeader(
            text = stringResource(R.string.lesson_tasks),
            action = BonchHeaderAction(stringResource(R.string.lesson_tasks_add), onAdd),
        )
        Column(verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
            if (rows.isEmpty()) {
                BonchListRow(shape = BonchListDefaults.RowShape, onClick = onAdd) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    BonchRowText(
                        title = stringResource(R.string.lesson_tasks_new),
                        subtitle = stringResource(R.string.lesson_tasks_empty),
                        titleColor = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                rows.forEachIndexed { index, row ->
                    BonchListRow(
                        shape = BonchListDefaults.rowShape(index, rows.size),
                        onClick = { onOpen(row.clientId) },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        TaskRowContent(model = row, onToggle = { onToggle(row) }, showsLesson = false)
                    }
                }
            }
        }
    }
}
