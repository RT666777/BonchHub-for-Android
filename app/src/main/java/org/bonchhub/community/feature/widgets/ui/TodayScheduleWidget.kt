package org.bonchhub.community.feature.widgets.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import org.bonchhub.community.R
import org.bonchhub.community.feature.schedule.domain.formatRooms
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import org.bonchhub.community.feature.schedule.ui.components.labelRes
import org.bonchhub.community.feature.schedule.ui.formatTime
import org.bonchhub.community.feature.widgets.data.widgetEntryPoint
import org.bonchhub.community.feature.widgets.domain.WidgetSnapshot

class TodayScheduleWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loader = context.widgetEntryPoint().scheduleLoader()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val initial = loader.current(appWidgetId)
        val snapshots = loader.observe(appWidgetId)
        provideContent {
            val snapshot by snapshots.collectAsState(initial)
            BonchGlanceTheme(snapshot.theme, snapshot.config, snapshot.wallpaper) {
                TodayContent(snapshot)
            }
        }
    }
}

class TodayScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayScheduleWidget()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        context.widgetEntryPoint().updateScheduler().refresh(fetch = true)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        context.widgetEntryPoint().updateScheduler().forget(appWidgetIds)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        context.widgetEntryPoint().updateScheduler().restore(oldWidgetIds, newWidgetIds)
    }
}

@Composable
internal fun TodayContent(snapshot: WidgetSnapshot) {
    val lessons = snapshot.plan.lessons
    val size = LocalSize.current
    if (!snapshot.hasGroup || lessons.isEmpty()) {
        val fontScale = LocalContext.current.resources.configuration.fontScale
        val header = if (snapshot.hasGroup) textHeight(WidgetText.Subject, fontScale) + HEADER_GAP else 0f
        val headerText = dayHeaderText(snapshot)
        val width = size.width - MESSAGE_PADDING * 2
        val height = size.height - MESSAGE_PADDING * 2 - header.dp
        WidgetCard(padding = MESSAGE_PADDING) {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                if (snapshot.hasGroup) {
                    DayHeader(headerText, planDayHeader(width.value, fontScale, headerText))
                    Spacer(modifier = GlanceModifier.height(HEADER_GAP.dp))
                }
                when {
                    !snapshot.hasGroup -> WidgetMessage(
                        title = widgetString(R.string.widget_no_group),
                        hint = widgetString(R.string.widget_no_group_hint),
                        width = width,
                        height = height,
                    )

                    !snapshot.weekCached -> WidgetMessage(
                        title = widgetString(R.string.widget_no_data),
                        hint = widgetString(R.string.widget_no_data_hint),
                        width = width,
                        height = height,
                    )

                    else -> WidgetMessage(
                        title = widgetString(R.string.widget_no_lessons),
                        hint = widgetString(R.string.widget_no_lessons_hint),
                        width = width,
                        height = height,
                    )
                }
            }
        }
        return
    }

    val config = snapshot.config
    val headerText = dayHeaderText(snapshot)
    val plan = planDayList(
        width = size.width,
        height = size.height,
        fontScale = LocalContext.current.resources.configuration.fontScale,
        lessonCount = lessons.size,
        endedCount = snapshot.plan.endedCount,
        showEnded = config.showEnded,
        compactRows = config.compactRows,
        showTeacher = config.showTeacher,
        headerText = headerText,
    )
    val attendance = snapshot.shownAttendance
    val next = snapshot.plan.next

    WidgetCard(padding = plan.padding) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            if (plan.showHeader) {
                DayHeader(headerText, plan.header, GlanceModifier.padding(bottom = HEADER_GAP.dp))
            }
            val ended = lessons.take(snapshot.plan.endedCount)
            when (plan.ended) {
                EndedFold.NONE -> Unit
                EndedFold.SUMMARY -> EndedSummary(ended, attendance)
                EndedFold.LINES -> Column(modifier = GlanceModifier.fillMaxWidth()) {
                    ended.forEach { lesson -> EndedRow(lesson, attendance[lesson.id], plan) }
                }
            }
            plan.rows.forEach { row ->
                val lesson = lessons[row.index]
                LessonRow(
                    lesson = lesson,
                    highlighted = lesson.id == next?.id,
                    detailed = row.detailed,
                    attendance = attendance[lesson.id],
                    plan = plan,
                )
            }
            if (plan.hiddenCount > 0) {
                OverflowLine(hidden = plan.hiddenCount, lastOfDay = lessons.last())
            }
        }
    }
}

@Composable
private fun dayHeaderText(snapshot: WidgetSnapshot): DayHeaderText {
    val day = widgetDayName(snapshot.plan.date, snapshot.now.toLocalDate())
    return DayHeaderText(title = day.short, date = day.date.takeIf { day.word != null }, group = snapshot.groupName)
}

@Composable
private fun DayHeader(text: DayHeaderText, plan: DayHeaderPlan, modifier: GlanceModifier = GlanceModifier) {
    val scheme = LocalWidgetColorScheme.current
    val quiet = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Meta)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.title,
            style = TextStyle(
                color = ColorProvider(scheme.onSurface),
                fontSize = WidgetText.Subject,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Text(
            text = text.date?.takeIf { plan.showDate }.orEmpty(),
            modifier = GlanceModifier.defaultWeight().padding(start = HEADER_ITEM_GAP.dp),
            style = quiet,
            maxLines = 1,
        )
        text.group?.takeIf { plan.showGroup }?.let { group ->
            Text(text = group, modifier = GlanceModifier.padding(start = HEADER_ITEM_GAP.dp), style = quiet, maxLines = 1)
        }
    }
}

@Composable
private fun LessonRow(
    lesson: Lesson,
    highlighted: Boolean,
    detailed: Boolean,
    attendance: LessonAttendanceBadge?,
    plan: DayListPlan,
) {
    val scheme = LocalWidgetColorScheme.current
    val fontScale = LocalContext.current.resources.configuration.fontScale
    val muted = scheme.onSurfaceVariant
    val rooms = formatRooms(lesson.rooms).takeIf(String::isNotEmpty)
    val verticalPadding = if (detailed) DETAILED_ROW_PADDING else COMPACT_ROW_PADDING
    var row = GlanceModifier.fillMaxWidth()
    if (highlighted) {
        row = row
            .background(ColorProvider(lesson.type.highlightColor()))
            .cornerRadius(R.dimen.widget_inner_corner_radius)
    }

    Box(modifier = GlanceModifier.fillMaxWidth().padding(bottom = ROW_GAP.dp)) {
        Row(
            modifier = row.padding(horizontal = ROW_PADDING_HORIZONTAL.dp, vertical = verticalPadding.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.width(plan.timeWidth)) {
                Text(
                    text = lesson.startTime?.formatTime()
                        ?: widgetString(R.string.widget_pair_mark, lesson.pairNumber),
                    style = TextStyle(
                        color = ColorProvider(scheme.onSurface),
                        fontSize = WidgetText.Time,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                val end = lesson.endTime
                if (detailed && end != null) {
                    Text(
                        text = end.formatTime(),
                        style = TextStyle(color = ColorProvider(muted), fontSize = WidgetText.Eyebrow),
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = GlanceModifier.width(TIME_GAP.dp))
            LessonTypeBlock(color = lesson.type.widgetAccent(), modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = lesson.cleanSubject,
                    style = TextStyle(
                        color = ColorProvider(scheme.onSurface),
                        fontSize = WidgetText.Body,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                if (detailed && attendance == LessonAttendanceBadge.OPEN) {
                    Spacer(modifier = GlanceModifier.height(DETAIL_LINE_GAP.dp))
                    val labels = attendance.attendanceLabels()
                    AttendanceChip(
                        badge = attendance,
                        label = labels.firstOrNull { pillWidth(it, fontScale) <= plan.blockWidth.value },
                        verticalPadding = InlinePillPaddingVertical,
                    )
                } else if (detailed) {
                    val second = listOfNotNull(
                        widgetString(lesson.type.labelRes),
                        if (plan.roomOnLine) {
                            lesson.teachers.firstOrNull()?.takeIf { plan.showTeacher }
                        } else {
                            rooms
                        },
                    )
                    Text(
                        text = second.joinToString(META_SEPARATOR),
                        modifier = GlanceModifier.padding(top = DETAIL_LINE_GAP.dp),
                        style = TextStyle(color = ColorProvider(muted), fontSize = WidgetText.Eyebrow),
                        maxLines = 1,
                    )
                }
            }
            if (plan.roomOnLine && rooms != null) {
                Text(
                    text = rooms,
                    modifier = GlanceModifier.padding(start = ROOM_GAP.dp),
                    style = TextStyle(
                        color = ColorProvider(scheme.onSurface),
                        fontSize = WidgetText.Body,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            if (attendance != null && !(detailed && attendance == LessonAttendanceBadge.OPEN)) {
                AttendanceMarkGlyph(badge = attendance, modifier = GlanceModifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun EndedRow(lesson: Lesson, attendance: LessonAttendanceBadge?, plan: DayListPlan) {
    val scheme = LocalWidgetColorScheme.current
    val muted = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Meta)
    val faded = scheme.surfaceContainer.tintedWith(lesson.type.widgetAccent(), ENDED_BAR_TINT)
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = ROW_PADDING_HORIZONTAL.dp, vertical = ENDED_ROW_PADDING.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = lesson.startTime?.formatTime() ?: widgetString(R.string.widget_pair_mark, lesson.pairNumber),
            modifier = GlanceModifier.width(plan.timeWidth),
            style = muted,
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.width(TIME_GAP.dp))
        LessonTypeBlock(color = faded, modifier = GlanceModifier.defaultWeight()) {
            Text(text = lesson.cleanSubject, style = muted, maxLines = 1)
        }
        if (attendance != null) {
            AttendanceMarkGlyph(badge = attendance, modifier = GlanceModifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun EndedSummary(ended: List<Lesson>, attendance: Map<String, LessonAttendanceBadge>) {
    val scheme = LocalWidgetColorScheme.current
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = ROW_PADDING_HORIZONTAL.dp, vertical = ENDED_ROW_PADDING.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = context.resources.getQuantityString(R.plurals.widget_lessons_ended, ended.size, ended.size),
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Meta),
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            ended.mapNotNull { attendance[it.id] }.take(MAX_SUMMARY_GLYPHS).forEach { badge ->
                AttendanceMarkGlyph(badge = badge, modifier = GlanceModifier.padding(start = 2.dp))
            }
        }
    }
}

@Composable
private fun OverflowLine(hidden: Int, lastOfDay: Lesson) {
    val scheme = LocalWidgetColorScheme.current
    val context = LocalContext.current
    val count = context.resources.getQuantityString(R.plurals.widget_lessons_more, hidden, hidden)
    val end = (lastOfDay.endTime ?: lastOfDay.startTime)?.formatTime()
    Text(
        text = if (end != null) widgetString(R.string.widget_lessons_more_until, count, end) else count,
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(start = ROW_PADDING_HORIZONTAL.dp, end = ROW_PADDING_HORIZONTAL.dp, top = OVERFLOW_TOP.dp),
        style = TextStyle(
            color = ColorProvider(scheme.onSurfaceVariant),
            fontSize = WidgetText.Meta,
            fontWeight = FontWeight.Bold,
        ),
        maxLines = 1,
    )
}

private val MESSAGE_PADDING = 14.dp

private const val ENDED_BAR_TINT = 0.45f

private const val MAX_SUMMARY_GLYPHS = 8
