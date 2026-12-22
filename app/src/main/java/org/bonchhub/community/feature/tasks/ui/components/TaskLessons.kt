package org.bonchhub.community.feature.tasks.ui.components

import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.rememberSheetCloser
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.feature.schedule.ui.components.colors
import org.bonchhub.community.feature.schedule.ui.formatFullDay
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.lessonTypeOfWire
import org.bonchhub.community.feature.tasks.ui.TaskText

@Composable
fun TaskLessonSummary(lesson: TaskLessonLink, showsDay: Boolean, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val type = lessonTypeOfWire(lesson.type)
    Row(modifier = modifier, verticalAlignment = Alignment.Top) {
        if (!showsDay) {
            Column(modifier = Modifier.widthIn(min = 48.dp), horizontalAlignment = Alignment.End) {
                Text(
                    text = lesson.timeStart,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (lesson.pairNumber.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.tasks_lesson_pair, lesson.pairNumber),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = lesson.subject,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = TaskText.lessonTypeName(resources, type),
                    style = MaterialTheme.typography.bodyMedium,
                    color = type.colors().accent,
                )
                lesson.room?.takeIf(String::isNotBlank)?.let { room ->
                    Text(
                        text = " · $room",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showsDay) {
                val moment = resources.getString(R.string.tasks_lesson_day_time, TaskText.date(lesson.day), lesson.timeStart)
                Text(
                    text = if (lesson.pairNumber.isEmpty()) {
                        moment
                    } else {
                        "$moment · " + resources.getString(R.string.tasks_lesson_pair, lesson.pairNumber)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun TaskLessonPickerSheet(
    lessons: List<TaskLessonLink>,
    selected: TaskLessonLink?,
    onPick: (TaskLessonLink) -> Unit,
    onDismiss: () -> Unit,
) {
    val search = rememberTextFieldState()
    var query by remember { mutableStateOf("") }
    SearchQueryEffect(search) { query = it.trim() }
    val filtered = remember(lessons, query) {
        lessons.filterBySearch(SearchQuery.of(query)) { listOf(it.subject) }
    }
    val byDay = remember(filtered) { filtered.groupBy(TaskLessonLink::day).toSortedMap() }
    val sheetBackground = MaterialTheme.colorScheme.surfaceContainerLow

    BonchModalSheet(onDismissRequest = onDismiss) {
        val closer = rememberSheetCloser()
        Column {
            Text(
                text = stringResource(R.string.tasks_lesson_picker_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
            )
            BonchSearchField(state = search, placeholder = stringResource(R.string.tasks_lesson_picker_search))

            if (byDay.isEmpty()) {
                MessageState(
                    icon = Icons.Default.Search,
                    title = stringResource(if (query.isEmpty()) R.string.tasks_editor_no_lessons else R.string.tasks_lesson_picker_empty),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    byDay.forEach { (day, pairs) ->
                        stickyHeader(key = "day-$day") {
                            BonchSectionHeader(
                                text = day.formatFullDay().replaceFirstChar(Char::titlecase),
                                modifier = Modifier.background(sheetBackground).padding(horizontal = 12.dp),
                            )
                        }
                        itemsIndexed(pairs, key = { _, pair -> pair.key.toString() }) { index, pair ->
                            val isSelected = selected?.key == pair.key
                            BonchListRow(
                                shape = BonchListDefaults.rowShape(index, pairs.size),
                                onClick = { closer.closeThen { onPick(pair) } },
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = if (index == pairs.lastIndex) 0.dp else BonchListDefaults.RowSpacing)
                                    .semantics { this.selected = isSelected },
                            ) {
                                TaskLessonSummary(lesson = pair, showsDay = false, modifier = Modifier.weight(1f))
                                if (isSelected) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
