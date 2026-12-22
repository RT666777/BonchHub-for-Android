package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.feature.lesson.domain.LessonNoteLimits

@Composable
fun NoteSection(
    state: TextFieldState,
    modifier: Modifier = Modifier,
) {
    BonchListSection(
        modifier = modifier,
        header = stringResource(R.string.lesson_note),
        footer = stringResource(R.string.lesson_note_footer),
    ) {
        BonchTextField(
            state = state,
            placeholder = stringResource(R.string.lesson_note_placeholder),
            inputTransformation = InputTransformation.maxLength(LessonNoteLimits.MAX_LENGTH),
            minHeight = 112.dp,
        )
    }
}
