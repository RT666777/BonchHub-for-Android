package org.bonchhub.community.feature.widgets.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentSize
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import org.bonchhub.community.MainActivity
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LessonTypeColors
import org.bonchhub.community.core.notifications.BonchNotifier
import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import org.bonchhub.community.feature.widgets.domain.LessonCountdown
import org.bonchhub.community.feature.widgets.domain.cardAlpha
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object WidgetText {
    val Eyebrow = 12.sp

    val Meta = 13.sp

    val Body = 14.sp

    val Time = 15.sp

    val Subject = 16.sp
}

@Composable
internal fun WidgetCard(
    padding: Dp,
    content: @Composable () -> Unit,
) {
    val alpha = LocalWidgetBackground.current.cardAlpha
    val surface = LocalWidgetColorScheme.current.surfaceContainer.copy(alpha = alpha)
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(R.dimen.widget_corner_radius)
            .clickable(openScheduleAction())
            .background(ColorProvider(surface))
            .padding(padding),
        contentAlignment = Alignment.TopStart,
    ) { content() }
}

@Composable
internal fun openScheduleAction(): Action {
    val context = LocalContext.current
    return actionStartActivity(
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(BonchNotifier.EXTRA_LINKS, arrayOf(PushLinks.SCHEDULE))
        },
    )
}

@Composable
internal fun WidgetCountdown(
    target: LocalDateTime,
    color: Color,
    fontSize: TextUnit,
    modifier: GlanceModifier = GlanceModifier,
) {
    val context = LocalContext.current
    val targetMillis = target.atZone(UniversityZone).toInstant().toEpochMilli()
    val views = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
        setChronometerCountDown(R.id.widget_countdown, true)
        setChronometer(
            R.id.widget_countdown,
            SystemClock.elapsedRealtime() + (targetMillis - System.currentTimeMillis()),
            null,
            true,
        )
        setTextColor(R.id.widget_countdown, color.toArgb())
        setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_SP, fontSize.value)
    }
    AndroidRemoteViews(views, GlanceModifier.wrapContentSize().then(modifier))
}

internal fun LessonCountdown.Phase.labelRes(): Int = when (this) {
    LessonCountdown.Phase.BEFORE -> R.string.widget_before_start
    LessonCountdown.Phase.DURING -> R.string.widget_before_end
}

@Composable
internal fun WidgetPill(
    text: String?,
    container: Color,
    content: Color,
    @DrawableRes icon: Int,
    verticalPadding: Dp = PillPaddingVertical,
    contentDescription: String? = null,
) {
    Row(
        modifier = GlanceModifier
            .background(ColorProvider(container))
            .cornerRadius(R.dimen.widget_chip_corner_radius)
            .padding(horizontal = PILL_PADDING_HORIZONTAL.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = if (text == null) contentDescription else null,
            colorFilter = ColorFilter.tint(ColorProvider(content)),
            modifier = GlanceModifier.size(PILL_ICON.dp),
        )
        if (text != null) {
            Spacer(modifier = GlanceModifier.width(PILL_ICON_GAP.dp))
            Text(
                text = text,
                style = TextStyle(
                    color = ColorProvider(content),
                    fontSize = WidgetText.Eyebrow,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}

internal val PillPaddingVertical = 3.dp

internal val InlinePillPaddingVertical = 1.dp

@Composable
internal fun LessonType.highlightColor(): Color =
    LocalWidgetColorScheme.current.surfaceContainerHigh.tintedWith(widgetAccent(), HIGHLIGHT_TINT)

@Composable
internal fun LessonTypeBlock(
    color: Color,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .background(
                imageProvider = ImageProvider(R.drawable.widget_type_bar),
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(ColorProvider(color)),
            )
            .padding(start = TYPE_BAR_INSET.dp),
        content = content,
    )
}

@Composable
internal fun DetailIcon(@DrawableRes icon: Int, color: Color) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = null,
        colorFilter = ColorFilter.tint(ColorProvider(color)),
        modifier = GlanceModifier.size(ICON_SIZE.dp),
    )
    Spacer(modifier = GlanceModifier.width(4.dp))
}

@Composable
internal fun LessonType.widgetAccent(): Color = widgetColors().accent

@Composable
internal fun LessonType.widgetColors(): LessonTypeColors {
    val palette = LocalWidgetLessonPalette.current
    return when (this) {
        LessonType.LECTURE -> palette.lecture
        LessonType.PRACTICE -> palette.practice
        LessonType.LAB -> palette.lab
        LessonType.EXAM, LessonType.CREDIT, LessonType.GRADED_CREDIT -> palette.exam
        LessonType.CONSULTATION -> palette.consultation
        LessonType.OTHER -> palette.other
    }
}

internal fun Color.tintedWith(tint: Color, alpha: Float): Color =
    tint.copy(alpha = alpha).compositeOver(this)

@Composable
internal fun WidgetMessage(
    title: String,
    hint: String?,
    width: Dp,
    height: Dp,
    eyebrows: List<String> = emptyList(),
) {
    val scheme = LocalWidgetColorScheme.current
    val plan = planMessage(
        width = width,
        height = height,
        fontScale = LocalContext.current.resources.configuration.fontScale,
        title = title,
        hint = hint,
        eyebrows = eyebrows,
    )
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = if (plan.centred) Alignment.CenterVertically else Alignment.Top,
    ) {
        plan.eyebrow?.let { eyebrow ->
            Text(
                text = eyebrow,
                modifier = GlanceModifier.padding(bottom = MESSAGE_EYEBROW_GAP.dp),
                style = TextStyle(
                    color = ColorProvider(scheme.onSurfaceVariant),
                    fontSize = WidgetText.Eyebrow,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
        Text(
            text = title,
            style = TextStyle(
                color = ColorProvider(scheme.onSurface),
                fontSize = plan.titleSize,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = plan.titleLines,
        )
        if (plan.hintLines > 0 && hint != null) {
            Text(
                text = hint,
                modifier = GlanceModifier.padding(top = MESSAGE_HINT_GAP.dp),
                style = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Meta),
                maxLines = plan.hintLines,
            )
        }
    }
}

@Composable
internal fun widgetString(resId: Int, vararg args: Any): String {
    val context: Context = LocalContext.current
    return if (args.isEmpty()) context.getString(resId) else context.getString(resId, *args)
}

internal data class WidgetDayName(val word: String?, val date: String) {
    val full: String
        get() = if (word != null) "$word, ${date.replace(",", "")}" else date.capitalized()

    val short: String get() = word ?: date.capitalized()
}

@Composable
internal fun widgetDayName(date: LocalDate, today: LocalDate): WidgetDayName = WidgetDayName(
    word = when (date) {
        today -> widgetString(R.string.widget_day_today)
        today.plusDays(1) -> widgetString(R.string.widget_day_tomorrow)
        else -> null
    },
    date = date.format(ShortDateFormatter),
)

private fun String.capitalized(): String = replaceFirstChar { it.uppercase(RussianLocale) }

private val RussianLocale: Locale = Locale.forLanguageTag("ru-RU")

private val ShortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", RussianLocale)

@Composable
internal fun AttendanceChip(
    badge: LessonAttendanceBadge,
    label: String?,
    verticalPadding: Dp = PillPaddingVertical,
) {
    val family = badge.accents()
    WidgetPill(
        text = label,
        container = family.container,
        content = family.onContainer,
        icon = badge.glyph(),
        verticalPadding = verticalPadding,
        contentDescription = widgetString(badge.labelRes(compact = false)),
    )
}

@Composable
internal fun LessonAttendanceBadge.attendanceLabels(): List<String> =
    listOf(widgetString(labelRes(compact = false)), widgetString(labelRes(compact = true))).distinct()

@Composable
internal fun AttendanceMarkGlyph(
    badge: LessonAttendanceBadge,
    modifier: GlanceModifier = GlanceModifier,
) {
    Image(
        provider = ImageProvider(badge.glyph()),
        contentDescription = widgetString(badge.labelRes(compact = false)),
        colorFilter = ColorFilter.tint(ColorProvider(badge.accents().accent)),
        modifier = modifier.size(MARK_GLYPH_SIZE.dp),
    )
}

@DrawableRes
private fun LessonAttendanceBadge.glyph(): Int = when (this) {
    LessonAttendanceBadge.OPEN -> R.drawable.ic_dot
    LessonAttendanceBadge.MARKED,
    LessonAttendanceBadge.MARKED_AUTOMATICALLY,
    -> R.drawable.ic_check_circle
}

@Composable
internal fun LessonAttendanceBadge.accents(): AccentColors {
    val palette = LocalWidgetAccents.current
    return when (this) {
        LessonAttendanceBadge.MARKED -> palette.green
        LessonAttendanceBadge.MARKED_AUTOMATICALLY -> palette.teal
        LessonAttendanceBadge.OPEN -> palette.orange
    }
}

internal fun LessonAttendanceBadge.labelRes(compact: Boolean): Int = when (this) {
    LessonAttendanceBadge.MARKED -> R.string.widget_attendance_marked
    LessonAttendanceBadge.MARKED_AUTOMATICALLY -> R.string.widget_attendance_automatic
    LessonAttendanceBadge.OPEN ->
        if (compact) R.string.widget_attendance_open_short else R.string.widget_attendance_open
}

internal const val HIGHLIGHT_TINT = 0.14f

internal const val MARK_GLYPH_SIZE = 16f
