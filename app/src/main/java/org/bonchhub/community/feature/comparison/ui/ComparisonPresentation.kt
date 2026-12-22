package org.bonchhub.community.feature.comparison.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.comparison.domain.TimeSpan
import org.bonchhub.community.feature.schedule.ui.formatTime

@Composable
@ReadOnlyComposable
fun comparisonColors(index: Int): AccentColors {
    val palette = LocalAccentPalette.current
    val families = listOf(palette.pink, palette.cyan, palette.indigo)
    return families[index.mod(families.size)]
}

internal fun TimeSpan.rangeText(): String = "${start.formatTime()}–${end.formatTime()}"

@Composable
internal fun joinedNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names.single()
    else -> stringResource(R.string.comparison_list_two, names.dropLast(1).joinToString(", "), names.last())
}

@Composable
internal fun teachersText(teachers: List<String>): String = when (teachers.size) {
    0 -> ""
    1 -> teachers.single()
    else -> stringResource(R.string.comparison_teachers_more, teachers.first(), teachers.size - 1)
}
