package org.bonchhub.community.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LessonTypeColors(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

@Immutable
data class LessonPalette(
    val lecture: LessonTypeColors,
    val practice: LessonTypeColors,
    val lab: LessonTypeColors,
    val exam: LessonTypeColors,
    val consultation: LessonTypeColors,
    val other: LessonTypeColors,
)

internal val LightLessonPalette = LessonPalette(
    lecture = LessonTypeColors(Color(0xFF0856CF), Color(0xFFDAE2FF), Color(0xFF001847)),
    practice = LessonTypeColors(Color(0xFF006E2E), Color(0xFFCAEBCD), Color(0xFF002109)),
    lab = LessonTypeColors(Color(0xFFBA1919), Color(0xFFFFDAD5), Color(0xFF410002)),
    exam = LessonTypeColors(Color(0xFF8C33B3), Color(0xFFF5D9FB), Color(0xFF320047)),
    consultation = LessonTypeColors(Color(0xFF994700), Color(0xFFFFDBC8), Color(0xFF321300)),
    other = LessonTypeColors(Color(0xFF5B5F64), Color(0xFFDFE3E8), Color(0xFF181C20)),
)

internal val DarkLessonPalette = LessonPalette(
    lecture = LessonTypeColors(Color(0xFFB2C5FF), Color(0xFF0040A1), Color(0xFFDAE2FF)),
    practice = LessonTypeColors(Color(0xFF93D69C), Color(0xFF005321), Color(0xFFCAEBCD)),
    lab = LessonTypeColors(Color(0xFFFFB4AA), Color(0xFF930009), Color(0xFFFFDAD5)),
    exam = LessonTypeColors(Color(0xFFE7B5F8), Color(0xFF721199), Color(0xFFF5D9FB)),
    consultation = LessonTypeColors(Color(0xFFFFB68A), Color(0xFF743500), Color(0xFFFFDBC8)),
    other = LessonTypeColors(Color(0xFFC3C7CC), Color(0xFF43474C), Color(0xFFDFE3E8)),
)

val LocalLessonPalette = staticCompositionLocalOf { LightLessonPalette }
