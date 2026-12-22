package org.bonchhub.community.feature.schedule.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.LessonTypeColors
import org.bonchhub.community.core.designsystem.theme.LocalLessonPalette
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.semester.domain.CourseStanding
import org.bonchhub.community.feature.semester.ui.components.shortText
import org.bonchhub.community.feature.semester.ui.components.spokenText

@Composable
@ReadOnlyComposable
internal fun LessonType.colors(): LessonTypeColors {
    val palette = LocalLessonPalette.current
    return when (this) {
        LessonType.LECTURE -> palette.lecture
        LessonType.PRACTICE -> palette.practice
        LessonType.LAB -> palette.lab
        LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT -> palette.exam
        LessonType.CONSULTATION -> palette.consultation
        LessonType.OTHER -> palette.other
    }
}

@Composable
internal fun LessonTypeChip(
    type: LessonType,
    modifier: Modifier = Modifier,
    standing: CourseStanding? = null,
) {
    val colors = type.colors()
    val label = stringResource(type.labelRes)
    if (standing == null) {
        LessonMetaChip(
            text = label,
            container = colors.container,
            content = colors.onContainer,
            modifier = modifier,
        )
        return
    }
    val count = standing.shortText()
    val spoken = standing.spokenText()
    LessonMetaChip(
        text = buildAnnotatedString {
            append(label)
            append(' ')
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(count) }
        },
        container = colors.container,
        content = colors.onContainer,
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
    )
}

@Composable
internal fun LessonMetaChip(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) = LessonMetaChip(AnnotatedString(text), container, content, modifier, leading, trailing)

@Composable
internal fun LessonMetaChip(
    text: AnnotatedString,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val chip = modifier
        .clip(RoundedCornerShape(6.dp))
        .background(container)
        .padding(horizontal = 8.dp, vertical = 3.dp)

    if (leading == null && trailing == null) {
        ChipLabel(text = text, color = content, modifier = chip)
        return
    }
    Row(
        modifier = chip,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        ChipLabel(text = text, color = content)
        trailing?.invoke()
    }
}

@Composable
private fun ChipLabel(text: AnnotatedString, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = color,
        maxLines = 1,
        modifier = modifier,
    )
}

@get:StringRes
internal val LessonType.labelRes: Int
    get() = when (this) {
        LessonType.LECTURE -> R.string.lesson_type_lecture
        LessonType.PRACTICE -> R.string.lesson_type_practice
        LessonType.LAB -> R.string.lesson_type_lab
        LessonType.EXAM -> R.string.lesson_type_exam
        LessonType.CREDIT -> R.string.lesson_type_credit
        LessonType.GRADED_CREDIT -> R.string.lesson_type_graded_credit
        LessonType.CONSULTATION -> R.string.lesson_type_consultation
        LessonType.OTHER -> R.string.lesson_type_other
    }
