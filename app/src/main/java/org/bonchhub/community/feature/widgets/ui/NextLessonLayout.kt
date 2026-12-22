package org.bonchhub.community.feature.widgets.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

@Immutable
internal data class NextLessonText(
    val eyebrows: List<String>,
    val hero: String,
    val heroTail: String?,
    val subject: String,
    val room: String?,
    val type: String,
    val teacher: String?,
    val attendanceLabels: List<String>,
    val followingAvailable: Int,
)

@Immutable
internal data class NextLessonPlan(
    val padding: Dp,
    val strip: Boolean,
    val eyebrow: String?,
    val heroSize: TextUnit,
    val showHeroTail: Boolean,
    val subjectSize: TextUnit,
    val subjectLines: Int,
    val showMeta: Boolean,
    val metaShowsType: Boolean,
    val showTeacher: Boolean,
    val showAttendance: Boolean,
    val attendanceLabel: String?,
    val roomy: Boolean,
    val following: Int,
    val usedHeight: Float,
    val contentHeight: Float,
)

internal fun planNextLessonCard(
    width: Dp,
    height: Dp,
    fontScale: Float,
    text: NextLessonText,
): NextLessonPlan {
    val short = height < SHORT_HEIGHT
    val padding = if (short) 10.dp else 14.dp
    val content = (height - padding * 2).value - HEIGHT_MARGIN
    val contentWidth = (width - padding * 2).value
    val roomy = width >= ROOMY_WIDTH
    fun line(size: TextUnit, lines: Int = 1) = textHeight(size, fontScale, lines)

    val heroSizes = if (short) HeroSizes.drop(1) else HeroSizes
    val heroSize = heroSizes.firstOrNull { textWidth(text.hero, it, fontScale, bold = true) <= contentWidth }
        ?: heroSizes.last()
    val heroWidth = textWidth(text.hero, heroSize, fontScale, bold = true)
    val showHeroTail = text.heroTail != null &&
        heroWidth + textWidth(text.heroTail, WidgetText.Subject, fontScale) <= contentWidth

    val blockWidth = contentWidth - TYPE_BAR_INSET
    val longestWord = text.subject.split(' ').maxByOrNull(String::length).orEmpty()
    val subjectSize = if (textWidth(longestWord, WidgetText.Subject, fontScale, bold = true) <= blockWidth) {
        WidgetText.Subject
    } else {
        WidgetText.Body
    }
    val subjectWants = wrappedLines(text.subject, subjectSize, fontScale, blockWidth, maxLines = 2, bold = true)

    var used = line(heroSize) + HERO_GAP + line(subjectSize)
    if (used > content) return stripPlan(width, height, fontScale)
    fun fits(extra: Float) = used + extra <= content

    val meta = META_GAP + max(line(WidgetText.Meta), ICON_SIZE)
    val showMeta = fits(meta).also { if (it) used += meta }
    val roomWidth = text.room?.let { ICON_SIZE + ICON_GAP + textWidth(it, WidgetText.Meta, fontScale, bold = true) } ?: 0f
    val metaShowsType = text.room == null ||
        roomWidth + textWidth(META_SEPARATOR + text.type, WidgetText.Meta, fontScale) <= blockWidth

    val eyebrowLine = line(WidgetText.Eyebrow) + EYEBROW_GAP
    val eyebrow = if (text.eyebrows.isNotEmpty() && fits(eyebrowLine)) {
        used += eyebrowLine
        text.eyebrows.firstOrNull { textWidth(it, WidgetText.Eyebrow, fontScale, bold = true) <= contentWidth }
            ?: text.eyebrows.last()
    } else {
        null
    }

    val second = line(subjectSize, lines = 2) - line(subjectSize)
    val subjectLines = if (subjectWants > 1 && fits(second)) { used += second; 2 } else 1

    val pill = ATTENDANCE_GAP + line(WidgetText.Eyebrow) + 2 * PillPaddingVertical.value
    val showAttendance = text.attendanceLabels.isNotEmpty() && fits(pill).also { if (it) used += pill }
    val attendanceLabel = text.attendanceLabels.firstOrNull { label ->
        pillWidth(label, fontScale) <= contentWidth
    }

    val teacherLine = TEACHER_GAP + max(line(WidgetText.Meta), ICON_SIZE)
    val showTeacher = text.teacher != null && fits(teacherLine).also { if (it) used += teacherLine }

    val row = line(WidgetText.Meta)
    var following = 0
    var withRows = used + FOLLOWING_DIVIDER + row
    while (following < min(text.followingAvailable, MAX_FOLLOWING) && withRows <= content) {
        following++
        used = withRows
        withRows += FOLLOWING_ROW_GAP + row
    }

    return NextLessonPlan(
        padding = padding,
        strip = false,
        eyebrow = eyebrow,
        heroSize = heroSize,
        showHeroTail = showHeroTail,
        subjectSize = subjectSize,
        subjectLines = subjectLines,
        showMeta = showMeta,
        metaShowsType = metaShowsType,
        showTeacher = showTeacher,
        showAttendance = showAttendance,
        attendanceLabel = attendanceLabel,
        roomy = roomy,
        following = following,
        usedHeight = used,
        contentHeight = content,
    )
}

private fun stripPlan(width: Dp, height: Dp, fontScale: Float): NextLessonPlan {
    val size = StripSizes.firstOrNull { textHeight(it, fontScale) <= height.value } ?: StripSizes.last()
    val lineHeight = textHeight(size, fontScale)
    val vertical = (floor(height.value - lineHeight) / 2).coerceIn(0f, STRIP_MAX_PADDING)
    return NextLessonPlan(
        padding = vertical.dp,
        strip = true,
        eyebrow = null,
        heroSize = size,
        showHeroTail = false,
        subjectSize = size,
        subjectLines = 1,
        showMeta = width >= STRIP_ROOM_WIDTH,
        metaShowsType = false,
        showTeacher = false,
        showAttendance = false,
        attendanceLabel = null,
        roomy = false,
        following = 0,
        usedHeight = lineHeight,
        contentHeight = height.value - 2 * vertical,
    )
}

internal fun pillWidth(label: String, fontScale: Float): Float =
    PILL_ICON + PILL_ICON_GAP + 2 * PILL_PADDING_HORIZONTAL + textWidth(label, WidgetText.Eyebrow, fontScale, bold = true)

private val HeroSizes = listOf(30.sp, 26.sp, 22.sp)

private val StripSizes = listOf(WidgetText.Subject, WidgetText.Meta, WidgetText.Eyebrow)

private val SHORT_HEIGHT = 140.dp

private val STRIP_ROOM_WIDTH = 200.dp

internal val ROOMY_WIDTH = 250.dp

internal const val EYEBROW_GAP = 2f
internal const val HERO_GAP = 6f
internal const val META_GAP = 4f
internal const val TEACHER_GAP = 3f
internal const val ATTENDANCE_GAP = 8f
internal const val ICON_SIZE = 14f
internal const val ICON_GAP = 4f
internal const val PILL_ICON = 13f
internal const val PILL_ICON_GAP = 4f
internal const val PILL_PADDING_HORIZONTAL = 8f

internal const val META_SEPARATOR = " · "

internal const val TYPE_BAR_INSET = 11f

private const val HEIGHT_MARGIN = 2f

internal const val FOLLOWING_DIVIDER = 19f
internal const val FOLLOWING_ROW_GAP = 5f

private const val MAX_FOLLOWING = 2

private const val STRIP_MAX_PADDING = 12f
