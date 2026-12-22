package org.bonchhub.community.feature.widgets.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.bonchhub.community.core.settings.ThemeChoice
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.schedule.ui.LessonAttendanceBadge
import org.bonchhub.community.feature.widgets.domain.WidgetBackground
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetDayPlan
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import org.bonchhub.community.feature.widgets.domain.WidgetSnapshot
import org.bonchhub.community.feature.widgets.domain.WidgetTheme
import org.bonchhub.community.feature.widgets.domain.planWidgetDay
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class WidgetGalleryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    @Test
    fun nextLesson() = gallery(WidgetKind.NEXT_LESSON, NextLessonSizes)

    @Test
    fun today() = gallery(WidgetKind.TODAY, TodaySizes)

    private fun gallery(kind: WidgetKind, sizes: List<DpSize>) {
        val states = states()
        Looks.forEach { look ->
            val themed = context.withFontScale(look.fontScale)
            val cells = states.map { state ->
                sizes.map { size -> render(kind, state.snapshot(look), size, themed, look) }
            }
            val sheet = sheet(cells, states.map { it.name }, sizes)
            save(sheet, "${kind.name.lowercase()}_${look.name}.png")
        }
    }

    private fun render(
        kind: WidgetKind,
        snapshot: WidgetSnapshot,
        size: DpSize,
        themed: Context,
        look: Look,
    ): Bitmap {
        val views: RemoteViews = runBlocking { GalleryWidget(kind, snapshot).compose(themed, size = size) }
        val density = themed.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        instrumentation.runOnMainSync {
            val frame = FrameLayout(themed)
            frame.addView(views.apply(themed, frame))
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            frame.layout(0, 0, width, height)
            val canvas = Canvas(bitmap)
            canvas.drawWallpaper(look, width, height)
            frame.draw(canvas)
        }
        return bitmap
    }

    private fun sheet(cells: List<List<Bitmap>>, rows: List<String>, sizes: List<DpSize>): Bitmap {
        val gap = 40
        val label = 44
        val columnWidths = sizes.indices.map { column -> cells.maxOf { it[column].width } }
        val rowHeights = cells.map { row -> row.maxOf { it.height } }
        val width = gap + columnWidths.sumOf { it + gap }
        val height = gap + rowHeights.sumOf { it + label + gap }
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(0xFF7F7F7F.toInt())
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 28f
            typeface = Typeface.MONOSPACE
        }
        var top = gap
        cells.forEachIndexed { rowIndex, row ->
            var left = gap
            row.forEachIndexed { column, bitmap ->
                val size = sizes[column]
                canvas.drawText("${rows[rowIndex]} ${size.width.value.toInt()}×${size.height.value.toInt()}", left.toFloat(), top + 30f, text)
                canvas.drawBitmap(bitmap, left.toFloat(), (top + label).toFloat(), null)
                left += columnWidths[column] + gap
            }
            top += rowHeights[rowIndex] + label + gap
        }
        return sheet
    }

    private fun save(bitmap: Bitmap, name: String) {
        val directory = File(context.getExternalFilesDir(null), "widget-gallery").apply { mkdirs() }
        File(directory, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun states(): List<GalleryState> {
        val now = LocalDateTime.now(UniversityZone).withSecond(0).withNano(0)
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        fun day(vararg lessons: Lesson?) = lessons.filterNotNull()

        val tomorrowDay = day(
            lesson(1, now.minusHours(4), "Физика", LessonType.LECTURE, "214", "Ковалёв Д. С."),
            lesson(1, tomorrow.at(9, 0), "Управление данными", LessonType.LECTURE, "116/1", "Медведев С. А."),
            lesson(2, tomorrow.at(10, 45), "Философия", LessonType.PRACTICE, "513/1", "Романова Т. А."),
            lesson(3, tomorrow.at(13, 0), "Базы данных", LessonType.LAB, "513/1", "Лебедев К. О."),
            lesson(4, tomorrow.at(14, 45), "Проектирование инфокоммуникационных систем", LessonType.LECTURE, "710/1", "Гусев А. А."),
        )
        val before = day(
            lesson(1, now.minusMinutes(230), "Управление данными", LessonType.LECTURE, "116/1", "Медведев С. А."),
            lesson(2, now.minusMinutes(125), "Философия", LessonType.PRACTICE, "513/1", "Романова Т. А."),
            lesson(3, now.plusMinutes(25), "Базы данных", LessonType.LAB, "513/1", "Лебедев К. О."),
            lesson(4, now.plusMinutes(130), "Проектирование инфокоммуникационных систем", LessonType.LECTURE, "710/1", "Гусев А. А."),
        )
        val during = day(
            lesson(1, now.minusMinutes(160), "Управление данными", LessonType.LECTURE, "116/1", "Медведев С. А."),
            lesson(2, now.minusMinutes(40), "Философия", LessonType.PRACTICE, "513/1", "Романова Т. А."),
            lesson(3, now.plusMinutes(65), "Базы данных", LessonType.LAB, "513/1", "Лебедев К. О."),
        )
        return listOf(
            GalleryState("tomorrow", now, tomorrowDay, emptyMap()),
            GalleryState(
                "soon",
                now,
                before,
                listOf(LessonAttendanceBadge.MARKED, LessonAttendanceBadge.MARKED_AUTOMATICALLY).zip(before).associate { (badge, lesson) -> lesson.id to badge },
            ),
            GalleryState(
                "during",
                now,
                during,
                listOf(LessonAttendanceBadge.MARKED, LessonAttendanceBadge.OPEN).zip(during).associate { (badge, lesson) -> lesson.id to badge },
            ),
            GalleryState("free", now, emptyList(), emptyMap()),
            GalleryState("nodata", now, emptyList(), emptyMap(), weekCached = false),
            GalleryState("nogroup", now, emptyList(), emptyMap(), hasGroup = false),
        )
    }

    private fun lesson(
        pair: Int,
        start: LocalDateTime,
        subject: String,
        type: LessonType,
        room: String,
        teacher: String,
    ): Lesson? = if (start.plusMinutes(PAIR_MINUTES).toLocalDate() != start.toLocalDate()) {
        null
    } else Lesson(
        id = "$pair-$start",
        date = start.toLocalDate(),
        pairNumber = "$pair",
        startTime = start.toLocalTime(),
        endTime = start.plusMinutes(PAIR_MINUTES).toLocalTime(),
        subject = subject,
        type = type,
        teachers = listOf(teacher),
        rooms = listOf(room),
    )

    private fun LocalDate.at(hour: Int, minute: Int) = atTime(hour, minute)

    private data class GalleryState(
        val name: String,
        val now: LocalDateTime,
        val lessons: List<Lesson>,
        val attendance: Map<String, LessonAttendanceBadge>,
        val weekCached: Boolean = true,
        val hasGroup: Boolean = true,
    ) {
        fun snapshot(look: Look) = WidgetSnapshot(
            groupName = "ИКТ-11".takeIf { hasGroup },
            plan = if (hasGroup) planWidgetDay(now, lessons) else WidgetDayPlan(now.toLocalDate(), emptyList(), null),
            weekCached = weekCached,
            attendance = attendance,
            theme = ThemeChoice.SYSTEM,
            config = WidgetConfig(background = look.background, theme = look.theme),
            wallpaper = null,
            now = now,
        )
    }

    private data class Look(
        val name: String,
        val theme: WidgetTheme,
        val background: WidgetBackground,
        val wallpaper: IntArray,
        val fontScale: Float = 1f,
    )

    private class GalleryWidget(
        private val kind: WidgetKind,
        private val snapshot: WidgetSnapshot,
    ) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Exact

        override suspend fun provideGlance(context: Context, id: GlanceId) {
            provideContent {
                BonchGlanceTheme(snapshot.theme, snapshot.config, snapshot.wallpaper) {
                    when (kind) {
                        WidgetKind.NEXT_LESSON -> NextLessonContent(snapshot)
                        WidgetKind.TODAY -> TodayContent(snapshot)
                    }
                }
            }
        }
    }

    private fun Canvas.drawWallpaper(look: Look, width: Int, height: Int) {
        val paint = Paint().apply {
            shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), look.wallpaper, null, Shader.TileMode.CLAMP)
        }
        drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    private fun Context.withFontScale(scale: Float): Context =
        createConfigurationContext(Configuration(resources.configuration).apply { fontScale = scale })

    private companion object {
        const val PAIR_MINUTES = 95L

        val NightSky = intArrayOf(0xFF10131C.toInt(), 0xFF2A3350.toInt())
        val Daylight = intArrayOf(0xFFE8EEF8.toInt(), 0xFFB9C7DE.toInt())
        val Photo = intArrayOf(0xFFF2A65A.toInt(), 0xFF3B5B92.toInt(), 0xFF0E1A2B.toInt())

        val Looks = listOf(
            Look("dark", WidgetTheme.DARK, WidgetBackground.SOLID, NightSky),
            Look("light", WidgetTheme.LIGHT, WidgetBackground.SOLID, Daylight),
            Look("translucent", WidgetTheme.DARK, WidgetBackground.TRANSLUCENT, Photo),
            Look("transparent", WidgetTheme.DARK, WidgetBackground.TRANSPARENT, NightSky),
            Look("dark_large_font", WidgetTheme.DARK, WidgetBackground.SOLID, NightSky, fontScale = 1.3f),
        )

        val NextLessonSizes = listOf(
            DpSize(179.dp, 210.dp),
            DpSize(110.dp, 175.dp),
            DpSize(142.dp, 175.dp),
            DpSize(170.dp, 130.dp),
            DpSize(373.dp, 208.dp),
            DpSize(373.dp, 56.dp),
        )

        val TodaySizes = listOf(
            DpSize(373.dp, 310.dp),
            DpSize(373.dp, 208.dp),
            DpSize(250.dp, 208.dp),
            DpSize(373.dp, 440.dp),
        )
    }
}
