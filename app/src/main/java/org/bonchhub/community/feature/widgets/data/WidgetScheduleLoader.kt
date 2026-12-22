package org.bonchhub.community.feature.widgets.data

import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.settings.AppSettingsRepository
import org.bonchhub.community.core.settings.ThemeChoice
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.lesson.domain.AttendanceRegister
import org.bonchhub.community.feature.lesson.domain.AttendanceRegistry
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.ui.lessonAttendanceBadges
import org.bonchhub.community.feature.widgets.domain.WallpaperTone
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetDayPlan
import org.bonchhub.community.feature.widgets.domain.WidgetSnapshot
import org.bonchhub.community.feature.widgets.domain.nextWidgetRefresh
import org.bonchhub.community.feature.widgets.domain.planWidgetDay
import org.bonchhub.community.feature.widgets.domain.readsWallpaper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WidgetScheduleLoader @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val settings: AppSettingsRepository,
    private val schedule: ScheduleRepository,
    private val attendance: AttendanceRegistry,
    private val widgetPreferences: WidgetPreferencesRepository,
    private val wallpaper: WallpaperToneReader,
    private val clock: AppClock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(appWidgetId: Int? = null): Flow<WidgetSnapshot> = combine(
        preferences.selectedGroup,
        settings.settings,
        appWidgetId?.let(widgetPreferences::config) ?: flowOf(WidgetConfig()),
    ) { group, appSettings, config -> Triple(group, appSettings, config) }
        .distinctUntilChanged()
        .flatMapLatest { (group, appSettings, config) ->
            if (group == null) {
                flowOf(
                    WidgetSnapshot(
                        groupName = null,
                        plan = WidgetDayPlan(clock.today(), emptyList(), null),
                        weekCached = false,
                        attendance = emptyMap(),
                        theme = appSettings.theme,
                        config = config,
                        wallpaper = wallpaperTone(config),
                        now = clock.now(),
                    ),
                )
            } else {
                combine(
                    schedule.observeLessons(group.id, windowStart(), windowEnd()),
                    schedule.observeWeekFreshness(group.id),
                    attendance.observe(attendanceWeeks()),
                ) { lessons, freshness, register ->
                    Triple(lessons, freshness.keys, register)
                }
                    .distinctUntilChanged()
                    .flatMapLatest { (lessons, cachedWeeks, register) ->
                        ticking(
                            groupName = group.name,
                            lessons = lessons,
                            cachedWeeks = cachedWeeks,
                            register = register,
                            theme = appSettings.theme,
                            config = config,
                        )
                    }
            }
        }
        .flowOn(ioDispatcher)

    suspend fun current(appWidgetId: Int? = null): WidgetSnapshot = observe(appWidgetId).first()

    private fun ticking(
        groupName: String,
        lessons: List<Lesson>,
        cachedWeeks: Set<LocalDate>,
        register: AttendanceRegister,
        theme: ThemeChoice,
        config: WidgetConfig,
    ): Flow<WidgetSnapshot> = flow {
        while (true) {
            val now = clock.now()
            val plan = planWidgetDay(now, lessons)
            emit(
                WidgetSnapshot(
                    groupName = groupName,
                    plan = plan,
                    weekCached = plan.date.startOfStudyWeek() in cachedWeeks,
                    attendance = lessonAttendanceBadges(
                        lessons = plan.lessons,
                        available = register.available,
                        marks = register.marks,
                        today = now.toLocalDate(),
                    ),
                    theme = theme,
                    config = config,
                    wallpaper = wallpaperTone(config),
                    now = now,
                ),
            )
            val wait = Duration.between(now, nextWidgetRefresh(now, plan)).toMillis()
            delay(wait.coerceAtLeast(1_000L))
        }
    }

    private fun wallpaperTone(config: WidgetConfig): WallpaperTone? =
        if (config.readsWallpaper()) wallpaper.read() else null

    private fun windowStart(): LocalDate = clock.today().startOfStudyWeek()

    private fun windowEnd(): LocalDate = windowStart().plusDays(WINDOW_DAYS)

    private fun attendanceWeeks(): List<LocalDate> =
        listOf(windowStart(), windowStart().plusWeeks(1))

    private companion object {
        const val WINDOW_DAYS = 13L
    }
}
