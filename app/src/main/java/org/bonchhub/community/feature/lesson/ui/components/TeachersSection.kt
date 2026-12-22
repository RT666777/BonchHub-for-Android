package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.RatingValue
import org.bonchhub.community.feature.lesson.ui.LessonTeacher
import org.bonchhub.community.feature.teachertags.domain.TeacherTagsBoard
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsController
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsInlineTile
import org.bonchhub.community.feature.teachertags.ui.TeacherTagsState

@Composable
fun TeachersSection(
    teachers: List<LessonTeacher>,
    tags: TeacherTagsState,
    tagsController: TeacherTagsController,
    onOpenTeacher: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (teachers.isEmpty()) return

    val rows = teachers.flatMap { teacher ->
        val teacherId = teacher.profile?.id
        val board = teacherId?.let { tags.boards[it] }
        listOfNotNull(
            TeacherSectionRow.Person(teacher),
            if (teacherId != null && board != null) TeacherSectionRow.Tags(teacherId, board) else null,
        )
    }

    BonchListSection(
        items = rows,
        modifier = modifier,
        header = stringResource(
            if (teachers.size > 1) R.string.lesson_teachers else R.string.lesson_teacher,
        ),
    ) { row, shape ->
        when (row) {
            is TeacherSectionRow.Person -> TeacherRow(teacher = row.teacher, shape = shape, onOpenTeacher = onOpenTeacher)
            is TeacherSectionRow.Tags -> TeacherTagsInlineTile(
                teacherId = row.teacherId,
                board = row.board,
                controller = tagsController,
                shape = shape,
            )
        }
    }
}

private sealed interface TeacherSectionRow {
    data class Person(val teacher: LessonTeacher) : TeacherSectionRow
    data class Tags(val teacherId: Int, val board: TeacherTagsBoard) : TeacherSectionRow
}

@Composable
private fun TeacherRow(teacher: LessonTeacher, shape: Shape, onOpenTeacher: (Int) -> Unit) {
    val profile = teacher.profile
    BonchListRow(
        shape = shape,
        onClick = profile?.let { { onOpenTeacher(it.id) } },
    ) {
        BonchAvatar(name = teacher.displayName, size = 40.dp, photoUrl = profile?.avatarUrl)
        Spacer(Modifier.size(12.dp))
        BonchRowText(
            title = teacher.displayName,
            subtitle = profile?.let {
                if (it.isUnrated) {
                    stringResource(R.string.lesson_teacher_unrated)
                } else {
                    pluralStringResource(
                        R.plurals.lesson_teacher_reviews,
                        it.reviewCount,
                        it.reviewCount,
                    )
                }
            },
            titleTrailing = profile?.takeIf { !it.isUnrated }?.let {
                { RatingValue(rating = it.rating) }
            },
        )
        if (profile != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
