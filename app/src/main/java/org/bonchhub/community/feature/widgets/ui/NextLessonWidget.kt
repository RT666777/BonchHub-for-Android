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
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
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
import org.bonchhub.community.feature.widgets.domain.LessonCountdown
import org.bonchhub.community.feature.widgets.domain.WidgetSnapshot
import org.bonchhub.community.feature.widgets.domain.lessonCountdown
import java.time.Duration
import java.time.LocalDateTime

class NextLessonWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loader = context.widgetEntryPoint().scheduleLoader()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val initial = loader.current(appWidgetId)
        val snapshots = loader.observe(appWidgetId)
        provideContent {
            val snapshot by snapshots.collectAsState(initial)
            BonchGlanceTheme(snapshot.theme, snapshot.config, snapshot.wallpaper) {
                NextLessonContent(snapshot)
            }
        }
    }
}

class NextLessonWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextLessonWidget()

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
internal fun NextLessonContent(snapshot: WidgetSnapshot) {
    val lesson = snapshot.plan.next
    if (lesson != null && snapshot.hasGroup) {
        LessonCard(snapshot, lesson)
        return
    }
    val day = widgetDayName(snapshot.plan.date, snapshot.now.toLocalDate()).let { listOf(it.full, it.short).distinct() }
    val size = LocalSize.current
    val width = size.width - MESSAGE_PADDING * 2
    val height = size.height - MESSAGE_PADDING * 2
    WidgetCard(padding = MESSAGE_PADDING) {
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
                eyebrows = day,
            )

            else -> WidgetMessage(
                title = widgetString(R.string.widget_no_lessons),
                hint = widgetString(R.string.widget_no_lessons_hint),
                width = width,
                height = height,
                eyebrows = day,
            )
        }
    }
}

private val MESSAGE_PADDING = 14.dp

@Composable
private fun LessonCard(snapshot: WidgetSnapshot, lesson: Lesson) {
    val size = LocalSize.current
    val config = snapshot.config
    val fontScale = LocalContext.current.resources.configuration.fontScale
    val countdown = lessonCountdown(lesson, snapshot.now) as? LessonCountdown.Ticking
    val running = countdown?.phase == LessonCountdown.Phase.DURING
    val ticking = countdown?.takeIf { config.showCountdown }
    val attendance = snapshot.shownAttendance[lesson.id]
    val following = snapshot.plan.lessons.dropWhile { it.id != lesson.id }.drop(1)
    val rooms = formatRooms(lesson.rooms).takeIf(String::isNotEmpty)
    val type = widgetString(lesson.type.labelRes)
    val teacher = lesson.teachers.firstOrNull()?.takeIf { config.showTeacher }
    val start = lesson.startTime?.formatTime()
    val end = lesson.endTime?.formatTime()

    val text = NextLessonText(
        eyebrows = lessonEyebrows(snapshot, lesson, ticking, running, start, end),
        hero = when {
            ticking != null -> widestReading(snapshot.now, ticking.target)
            start != null -> start
            else -> widgetString(R.string.widget_pair_number, lesson.pairNumber)
        },
        heroTail = if (ticking == null && start != null && end != null) "–$end" else null,
        subject = lesson.cleanSubject,
        room = rooms,
        type = type,
        teacher = teacher,
        attendanceLabels = attendance?.attendanceLabels().orEmpty(),
        followingAvailable = if (config.showFollowing) following.size else 0,
    )
    val plan = planNextLessonCard(size.width, size.height, fontScale, text)
    val scheme = LocalWidgetColorScheme.current
    val accent = lesson.type.widgetAccent()

    if (plan.strip) {
        LessonStrip(lesson, start, ticking, attendance, rooms, plan)
        return
    }

    WidgetCard(padding = plan.padding) {
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            plan.eyebrow?.let { eyebrow ->
                Text(
                    text = eyebrow,
                    modifier = GlanceModifier.padding(bottom = EYEBROW_GAP.dp),
                    style = TextStyle(
                        color = ColorProvider(scheme.onSurfaceVariant),
                        fontSize = WidgetText.Eyebrow,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            HeroRow(text, ticking, plan, fontScale)
            Spacer(modifier = GlanceModifier.height(HERO_GAP.dp))
            LessonTypeBlock(color = accent, modifier = GlanceModifier.fillMaxWidth()) {
                Text(
                    text = lesson.cleanSubject,
                    style = TextStyle(
                        color = ColorProvider(scheme.onSurface),
                        fontSize = plan.subjectSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = plan.subjectLines,
                )
                if (plan.showMeta) {
                    Spacer(modifier = GlanceModifier.height(META_GAP.dp))
                    MetaRow(rooms, type.takeIf { plan.metaShowsType })
                }
                if (plan.showTeacher && teacher != null) {
                    Spacer(modifier = GlanceModifier.height(TEACHER_GAP.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DetailIcon(R.drawable.ic_person, scheme.onSurfaceVariant)
                        Text(
                            text = teacher,
                            style = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Meta),
                            maxLines = 1,
                        )
                    }
                }
            }
            if (plan.showAttendance && attendance != null) {
                Spacer(modifier = GlanceModifier.height(ATTENDANCE_GAP.dp))
                AttendanceChip(attendance, plan.attendanceLabel)
            }
        }

        if (plan.following > 0) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Spacer(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ColorProvider(scheme.outlineVariant)),
                )
                following.take(plan.following).forEachIndexed { index, next ->
                    Spacer(modifier = GlanceModifier.height(if (index == 0) 8.dp else FOLLOWING_ROW_GAP.dp))
                    FollowingRow(next, snapshot.shownAttendance[next.id], plan)
                }
            }
        }
    }
}

@Composable
private fun lessonEyebrows(
    snapshot: WidgetSnapshot,
    lesson: Lesson,
    ticking: LessonCountdown.Ticking?,
    running: Boolean,
    start: String?,
    end: String?,
): List<String> {
    val context = LocalContext.current
    fun joined(first: String, second: String?) =
        second?.let { context.getString(R.string.widget_day_line, first, it) }
    if (ticking != null) {
        val label = widgetString(ticking.phase.labelRes())
        val hour = if (ticking.phase == LessonCountdown.Phase.BEFORE) start else end
        return listOfNotNull(joined(label, hour), label)
    }
    if (running) {
        val label = widgetString(R.string.widget_lesson_running)
        return listOfNotNull(joined(label, end?.let { widgetString(R.string.widget_until, it) }), label)
    }
    val day = widgetDayName(lesson.date, snapshot.now.toLocalDate())
    val pair = lesson.pairNumber.trim()
        .takeIf { it.length in 1..2 }
        ?.let { widgetString(R.string.widget_pair_number, it) }
    return listOfNotNull(joined(day.full, pair), day.full, joined(day.short, pair), day.short).distinct()
}

private fun widestReading(now: LocalDateTime, target: LocalDateTime): String =
    if (Duration.between(now, target) >= Duration.ofHours(1)) "0:00:00" else "00:00"

@Composable
private fun HeroRow(
    text: NextLessonText,
    ticking: LessonCountdown.Ticking?,
    plan: NextLessonPlan,
    fontScale: Float,
) {
    val scheme = LocalWidgetColorScheme.current
    Row(verticalAlignment = Alignment.Bottom) {
        if (ticking != null) {
            WidgetCountdown(target = ticking.target, color = scheme.onSurface, fontSize = plan.heroSize)
        } else {
            Text(
                text = text.hero,
                style = TextStyle(
                    color = ColorProvider(scheme.onSurface),
                    fontSize = plan.heroSize,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
        val tail = text.heroTail
        if (plan.showHeroTail && tail != null) {
            val lift = baselineDrop(plan.heroSize, fontScale) - baselineDrop(WidgetText.Subject, fontScale)
            Text(
                text = tail,
                modifier = GlanceModifier.padding(start = 2.dp, bottom = lift.coerceAtLeast(0f).dp),
                style = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Subject),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MetaRow(rooms: String?, type: String?) {
    val scheme = LocalWidgetColorScheme.current
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rooms != null) {
            DetailIcon(R.drawable.ic_place, scheme.onSurfaceVariant)
            Text(
                text = rooms,
                style = TextStyle(
                    color = ColorProvider(scheme.onSurface),
                    fontSize = WidgetText.Meta,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
        if (type != null) {
            Text(
                text = if (rooms != null) META_SEPARATOR + type else type,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Meta),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FollowingRow(lesson: Lesson, attendance: LessonAttendanceBadge?, plan: NextLessonPlan) {
    val scheme = LocalWidgetColorScheme.current
    val muted = TextStyle(color = ColorProvider(scheme.onSurfaceVariant), fontSize = WidgetText.Meta)
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = lesson.startTime?.formatTime()
                ?: widgetString(R.string.widget_pair_number, lesson.pairNumber),
            modifier = GlanceModifier.padding(end = 8.dp),
            style = TextStyle(
                color = ColorProvider(scheme.onSurface),
                fontSize = WidgetText.Meta,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Text(
            text = lesson.cleanSubject,
            modifier = GlanceModifier.defaultWeight(),
            style = muted,
            maxLines = 1,
        )
        formatRooms(lesson.rooms).takeIf { plan.roomy && it.isNotEmpty() }?.let { rooms ->
            Text(
                text = rooms,
                modifier = GlanceModifier.padding(start = 8.dp),
                style = muted,
                maxLines = 1,
            )
        }
        if (attendance != null) {
            AttendanceMarkGlyph(badge = attendance, modifier = GlanceModifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun LessonStrip(
    lesson: Lesson,
    start: String?,
    ticking: LessonCountdown.Ticking?,
    attendance: LessonAttendanceBadge?,
    rooms: String?,
    plan: NextLessonPlan,
) {
    val scheme = LocalWidgetColorScheme.current
    val strong = TextStyle(
        color = ColorProvider(scheme.onSurface),
        fontSize = plan.heroSize,
        fontWeight = FontWeight.Bold,
    )
    WidgetCard(padding = 0.dp) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = plan.padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ticking != null) {
                WidgetCountdown(target = ticking.target, color = scheme.onSurface, fontSize = plan.heroSize)
            } else {
                Text(
                    text = start ?: widgetString(R.string.widget_pair_number, lesson.pairNumber),
                    style = strong,
                    maxLines = 1,
                )
            }
            Spacer(modifier = GlanceModifier.width(10.dp))
            LessonTypeBlock(color = lesson.type.widgetAccent(), modifier = GlanceModifier.defaultWeight()) {
                Text(text = lesson.cleanSubject, style = strong, maxLines = 1)
            }
            if (plan.showMeta && rooms != null) {
                Text(
                    text = rooms,
                    modifier = GlanceModifier.padding(start = 8.dp),
                    style = TextStyle(
                        color = ColorProvider(scheme.onSurfaceVariant),
                        fontSize = WidgetText.Meta,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            if (attendance != null) {
                AttendanceMarkGlyph(badge = attendance, modifier = GlanceModifier.padding(start = 8.dp))
            }
        }
    }
}
