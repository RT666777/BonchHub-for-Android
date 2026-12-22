package org.bonchhub.community.feature.teachers.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.feature.lesson.domain.RoomPhoto
import org.bonchhub.community.feature.lesson.ui.components.RoomSection
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.ui.components.LessonTypeChip
import org.bonchhub.community.feature.schedule.ui.formatFullDay
import org.bonchhub.community.feature.schedule.ui.formatTime
import org.bonchhub.community.feature.teachers.domain.TeacherLesson
import org.bonchhub.community.feature.teachers.domain.TeacherLessonGroup
import kotlinx.coroutines.launch

@Composable
internal fun TeacherLessonSheet(
    lesson: TeacherLesson,
    photos: List<RoomPhoto>?,
    canAddPhoto: Boolean,
    isUploadingPhoto: Boolean,
    photoSubmitted: Boolean,
    canOpenMap: Boolean,
    snackbarHostState: SnackbarHostState,
    onAddPhoto: (Uri) -> Unit,
    onOpenMap: () -> Unit,
    onDismiss: () -> Unit,
) {
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let(onAddPhoto) }

    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        Box {
            BonchSheetColumn {
                LessonSummaryCard(lesson)

                GroupsSection(lesson)

                if (!lesson.hasSplitRooms) {
                    RoomSection(
                        room = formatRooms(lesson.rooms),
                        photos = photos,
                        canOpenMap = canOpenMap,
                        canAddPhoto = canAddPhoto,
                        isUploading = isUploadingPhoto,
                        photoSubmitted = photoSubmitted,
                        onOpenMap = {
                            scope.launch {
                                handle.close()
                                onOpenMap()
                                onDismiss()
                            }
                        },
                        onAddPhoto = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun LessonSummaryCard(lesson: TeacherLesson) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BonchListDefaults.RowShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LessonTypeChip(lesson.type)
            if (lesson.pairNumber.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.lesson_pair_number, lesson.pairNumber),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = lesson.cleanSubject,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(12.dp))

        Text(
            text = lesson.timeRange() ?: stringResource(R.string.lesson_time_unknown),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = lesson.date.formatFullDay().replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GroupsSection(lesson: TeacherLesson) {
    BonchListSection(
        header = stringResource(R.string.teacher_lesson_groups),
        headerTrailing = pluralStringResource(
            R.plurals.groups,
            lesson.groups.size,
            lesson.groups.size,
        ).takeIf { lesson.groups.isNotEmpty() },
        footer = stringResource(R.string.teacher_lesson_groups_empty)
            .takeIf { lesson.groups.isEmpty() },
        modifier = Modifier.padding(top = 4.dp),
    ) {
        lesson.groups.forEachIndexed { index, group ->
            BonchListRow(shape = BonchListDefaults.rowShape(index, lesson.groups.size)) {
                BonchRowText(title = group.displayName(), titleMaxLines = 2)
                if (lesson.hasSplitRooms && group.room.isNotEmpty()) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = formatRooms(listOf(group.room)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun TeacherLessonGroup.displayName(): String = name.ifEmpty {
    id?.let { stringResource(R.string.teacher_lesson_group_unnamed, it) }
        ?: stringResource(R.string.teacher_lesson_group_unknown)
}

private fun TeacherLesson.timeRange(): String? {
    val start = startTime ?: return null
    val end = endTime ?: return start.formatTime()
    return "${start.formatTime()} — ${end.formatTime()}"
}
