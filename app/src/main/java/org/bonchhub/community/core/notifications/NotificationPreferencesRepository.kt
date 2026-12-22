package org.bonchhub.community.core.notifications

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.Retrofit
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val PREFERENCES_FRESHNESS = 5.minutes

private val WIRE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Singleton
class NotificationPreferencesRepository @Inject constructor(
    private val remote: NotificationPreferencesRemoteDataSource,
    private val accounts: AccountRepository,
    cache: DocumentCache,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = NotificationPreferencesDto.serializer(),
        keyPrefix = "notification_prefs",
        freshness = PREFERENCES_FRESHNESS,
        fetch = { remote.fetch() },
        toDomain = NotificationPreferencesDto::toDomain,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val preferences: Flow<NotificationPreferences> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()
        .flatMapLatest { userId ->
            if (userId == null) flowOf(null) else section.observe(userId)
        }
        .map { it ?: NotificationPreferences() }
        .distinctUntilChanged()

    suspend fun current(): NotificationPreferences {
        val userId = accounts.account.first()?.userId ?: return NotificationPreferences()
        return section.peek(userId) ?: NotificationPreferences()
    }

    suspend fun setAllEnabled(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.ALL,
        JsonPrimitive(enabled),
    ) { it.copy(allNotifications = enabled) }

    suspend fun setLessonReminder(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.LESSON_REMINDER,
        JsonPrimitive(enabled),
    ) { it.copy(pairReminder = enabled) }

    suspend fun setLessonReminderMinutes(userId: String, minutes: Int) = edit(
        userId,
        NotificationPreferenceKeys.LESSON_REMINDER_MINUTES,
        JsonPrimitive(minutes),
    ) { it.copy(pairBeforeMinutes = minutes) }

    suspend fun setScheduleChanges(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.SCHEDULE_CHANGES,
        JsonPrimitive(enabled),
    ) { it.copy(scheduleChanges = enabled) }

    suspend fun setCabinetMessages(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.CABINET_MESSAGES,
        JsonPrimitive(enabled),
    ) { it.copy(cabinetMessages = enabled) }

    suspend fun setNewGrades(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.NEW_GRADES,
        JsonPrimitive(enabled),
    ) { it.copy(newGrades = enabled) }

    suspend fun setAttestations(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.ATTESTATIONS,
        JsonPrimitive(enabled),
    ) { it.copy(attestations = enabled) }

    suspend fun setGroupFiles(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.GROUP_FILES,
        JsonPrimitive(enabled),
    ) { it.copy(groupFiles = enabled) }

    suspend fun setElectives(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.ELECTIVES,
        JsonPrimitive(enabled),
    ) { it.copy(electives = enabled) }

    suspend fun setTeacherSurvey(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.TEACHER_SURVEY,
        JsonPrimitive(enabled),
    ) { it.copy(teacherSurvey = enabled) }

    suspend fun setAutoAttendance(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.AUTO_ATTENDANCE,
        JsonPrimitive(enabled),
    ) { it.copy(autoAttendance = enabled) }

    suspend fun setMessengerMessages(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.MESSENGER_MESSAGES,
        JsonPrimitive(enabled),
    ) { it.copy(messengerMessages = enabled) }

    suspend fun setShowMessageText(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.SHOW_MESSAGE_TEXT,
        JsonPrimitive(enabled),
    ) { it.copy(showMessageText = enabled) }

    suspend fun setReviewReplies(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.REVIEW_REPLIES,
        JsonPrimitive(enabled),
    ) { it.copy(reviewReplies = enabled) }

    suspend fun setWallPosts(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.WALL_POSTS,
        JsonPrimitive(enabled),
    ) { it.copy(wallPosts = enabled) }

    suspend fun setWallComments(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.WALL_COMMENTS,
        JsonPrimitive(enabled),
    ) { it.copy(wallComments = enabled) }

    suspend fun setGroupAnnouncements(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.GROUP_ANNOUNCEMENTS,
        JsonPrimitive(enabled),
    ) { it.copy(groupAnnouncements = enabled) }

    suspend fun setGroupHomework(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.GROUP_HOMEWORK,
        JsonPrimitive(enabled),
    ) { it.copy(groupHomework = enabled) }

    suspend fun setSocialFollows(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.SOCIAL_FOLLOWS,
        JsonPrimitive(enabled),
    ) { it.copy(socialFollows = enabled) }

    suspend fun setDating(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.DATING,
        JsonPrimitive(enabled),
    ) { it.copy(dating = enabled) }

    suspend fun setSuggestionStatus(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.SUGGESTION_STATUS,
        JsonPrimitive(enabled),
    ) { it.copy(suggestionStatus = enabled) }

    suspend fun setDaySummary(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.DAY_SUMMARY,
        JsonPrimitive(enabled),
    ) { it.copy(daySummary = enabled) }

    suspend fun setDaySummaryTime(userId: String, time: LocalTime) = edit(
        userId,
        NotificationPreferenceKeys.DAY_SUMMARY_TIME,
        JsonPrimitive(time.format(WIRE_TIME)),
    ) { it.copy(daySummaryTime = time.format(WIRE_TIME)) }

    suspend fun setWeekSummary(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.WEEK_SUMMARY,
        JsonPrimitive(enabled),
    ) { it.copy(weekSummary = enabled) }

    suspend fun setWeekSummaryDay(userId: String, day: DayOfWeek) = edit(
        userId,
        NotificationPreferenceKeys.WEEK_SUMMARY_DAY,
        JsonPrimitive(day.value),
    ) { it.copy(weekSummaryDay = day.value) }

    suspend fun setWeekSummaryTime(userId: String, time: LocalTime) = edit(
        userId,
        NotificationPreferenceKeys.WEEK_SUMMARY_TIME,
        JsonPrimitive(time.format(WIRE_TIME)),
    ) { it.copy(weekSummaryTime = time.format(WIRE_TIME)) }

    suspend fun setQuietHours(userId: String, enabled: Boolean) = edit(
        userId,
        NotificationPreferenceKeys.QUIET_HOURS,
        JsonPrimitive(enabled),
    ) { it.copy(quietHours = enabled) }

    suspend fun setQuietWindow(userId: String, start: LocalTime, end: LocalTime) =
        section.edit(
            userId = userId,
            empty = NotificationPreferencesDto(),
            change = { it.copy(quietStart = start.format(WIRE_TIME), quietEnd = end.format(WIRE_TIME)) },
            push = {
                remote.update(
                    JsonObject(
                        mapOf(
                            NotificationPreferenceKeys.QUIET_START to JsonPrimitive(start.format(WIRE_TIME)),
                            NotificationPreferenceKeys.QUIET_END to JsonPrimitive(end.format(WIRE_TIME)),
                        ),
                    ),
                )
            },
        )

    private suspend fun edit(
        userId: String,
        key: String,
        value: JsonPrimitive,
        change: (NotificationPreferencesDto) -> NotificationPreferencesDto,
    ) = section.edit(
        userId = userId,
        empty = NotificationPreferencesDto(),
        change = change,
        push = { remote.update(JsonObject(mapOf(key to value))) },
    )
}

internal fun NotificationPreferencesDto.toDomain(): NotificationPreferences {
    val defaults = NotificationPreferences()
    return NotificationPreferences(
        allEnabled = allNotifications ?: defaults.allEnabled,
        lessonReminder = pairReminder ?: defaults.lessonReminder,
        lessonReminderMinutes = nearestReminderChoice(pairBeforeMinutes ?: defaults.lessonReminderMinutes),
        scheduleChanges = scheduleChanges ?: defaults.scheduleChanges,
        cabinetMessages = cabinetMessages ?: defaults.cabinetMessages,
        newGrades = newGrades ?: defaults.newGrades,
        attestations = attestations ?: defaults.attestations,
        groupFiles = groupFiles ?: defaults.groupFiles,
        electives = electives ?: defaults.electives,
        teacherSurvey = teacherSurvey ?: defaults.teacherSurvey,
        autoAttendance = autoAttendance ?: defaults.autoAttendance,
        messengerMessages = messengerMessages ?: defaults.messengerMessages,
        showMessageText = showMessageText ?: defaults.showMessageText,
        reviewReplies = reviewReplies ?: defaults.reviewReplies,
        wallPosts = wallPosts ?: defaults.wallPosts,
        wallComments = wallComments ?: defaults.wallComments,
        groupAnnouncements = groupAnnouncements ?: defaults.groupAnnouncements,
        groupHomework = groupHomework ?: defaults.groupHomework,
        dating = dating ?: defaults.dating,
        socialFollows = socialFollows ?: defaults.socialFollows,
        suggestionStatus = suggestionStatus ?: defaults.suggestionStatus,
        daySummary = daySummary ?: defaults.daySummary,
        daySummaryTime = parseTime(daySummaryTime) ?: defaults.daySummaryTime,
        weekSummary = weekSummary ?: defaults.weekSummary,
        weekSummaryDay = parseDayOfWeek(weekSummaryDay) ?: defaults.weekSummaryDay,
        weekSummaryTime = parseTime(weekSummaryTime) ?: defaults.weekSummaryTime,
        quietHours = quietHours ?: defaults.quietHours,
        quietStart = parseTime(quietStart) ?: defaults.quietStart,
        quietEnd = parseTime(quietEnd) ?: defaults.quietEnd,
    )
}

internal fun parseTime(stored: String?): LocalTime? =
    stored?.let { runCatching { LocalTime.parse(it, WIRE_TIME) }.getOrNull() }

internal fun parseDayOfWeek(stored: Int?): DayOfWeek? =
    stored?.let { runCatching { DayOfWeek.of(it) }.getOrNull() }

internal fun nearestReminderChoice(minutes: Int): Int =
    NotificationPreferences.LESSON_REMINDER_CHOICES.minBy { kotlin.math.abs(it - minutes) }

@Singleton
class MockNotificationPreferencesRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
) : NotificationPreferencesRemoteDataSource {
    private val mutex = Mutex()
    private var saved = NotificationPreferencesDto()

    override suspend fun fetch(): NotificationPreferencesDto {
        university.simulateNetworkLatency()
        return mutex.withLock { saved }
    }

    override suspend fun update(patch: JsonObject) {
        university.simulateNetworkLatency()
        mutex.withLock { saved = saved.merging(patch) }
    }
}

private fun NotificationPreferencesDto.merging(patch: JsonObject): NotificationPreferencesDto {
    fun flag(key: String, current: Boolean?) =
        (patch[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: current

    fun number(key: String, current: Int?) =
        (patch[key] as? JsonPrimitive)?.content?.toIntOrNull() ?: current

    fun text(key: String, current: String?) =
        (patch[key] as? JsonPrimitive)?.content ?: current

    return NotificationPreferencesDto(
        allNotifications = flag(NotificationPreferenceKeys.ALL, allNotifications),
        pairReminder = flag(NotificationPreferenceKeys.LESSON_REMINDER, pairReminder),
        pairBeforeMinutes = number(NotificationPreferenceKeys.LESSON_REMINDER_MINUTES, pairBeforeMinutes),
        scheduleChanges = flag(NotificationPreferenceKeys.SCHEDULE_CHANGES, scheduleChanges),
        cabinetMessages = flag(NotificationPreferenceKeys.CABINET_MESSAGES, cabinetMessages),
        newGrades = flag(NotificationPreferenceKeys.NEW_GRADES, newGrades),
        attestations = flag(NotificationPreferenceKeys.ATTESTATIONS, attestations),
        groupFiles = flag(NotificationPreferenceKeys.GROUP_FILES, groupFiles),
        electives = flag(NotificationPreferenceKeys.ELECTIVES, electives),
        teacherSurvey = flag(NotificationPreferenceKeys.TEACHER_SURVEY, teacherSurvey),
        autoAttendance = flag(NotificationPreferenceKeys.AUTO_ATTENDANCE, autoAttendance),
        messengerMessages = flag(NotificationPreferenceKeys.MESSENGER_MESSAGES, messengerMessages),
        showMessageText = flag(NotificationPreferenceKeys.SHOW_MESSAGE_TEXT, showMessageText),
        reviewReplies = flag(NotificationPreferenceKeys.REVIEW_REPLIES, reviewReplies),
        wallPosts = flag(NotificationPreferenceKeys.WALL_POSTS, wallPosts),
        wallComments = flag(NotificationPreferenceKeys.WALL_COMMENTS, wallComments),
        groupAnnouncements = flag(NotificationPreferenceKeys.GROUP_ANNOUNCEMENTS, groupAnnouncements),
        groupHomework = flag(NotificationPreferenceKeys.GROUP_HOMEWORK, groupHomework),
        dating = flag(NotificationPreferenceKeys.DATING, dating),
        socialFollows = flag(NotificationPreferenceKeys.SOCIAL_FOLLOWS, socialFollows),
        suggestionStatus = flag(NotificationPreferenceKeys.SUGGESTION_STATUS, suggestionStatus),
        daySummary = flag(NotificationPreferenceKeys.DAY_SUMMARY, daySummary),
        daySummaryTime = text(NotificationPreferenceKeys.DAY_SUMMARY_TIME, daySummaryTime),
        weekSummary = flag(NotificationPreferenceKeys.WEEK_SUMMARY, weekSummary),
        weekSummaryDay = number(NotificationPreferenceKeys.WEEK_SUMMARY_DAY, weekSummaryDay),
        weekSummaryTime = text(NotificationPreferenceKeys.WEEK_SUMMARY_TIME, weekSummaryTime),
        quietHours = flag(NotificationPreferenceKeys.QUIET_HOURS, quietHours),
        quietStart = text(NotificationPreferenceKeys.QUIET_START, quietStart),
        quietEnd = text(NotificationPreferenceKeys.QUIET_END, quietEnd),
    )
}

@Module
@InstallIn(SingletonComponent::class)
object NotificationPreferencesModule {
    @Provides
    @Singleton
    fun provideNotificationPreferencesApi(
        @SessionClient retrofit: Retrofit,
    ): NotificationPreferencesApi = retrofit.create(NotificationPreferencesApi::class.java)

    @Provides
    @Singleton
    fun provideNotificationPreferencesRemoteDataSource(
        mock: dagger.Lazy<MockNotificationPreferencesRemoteDataSource>,
        real: dagger.Lazy<RetrofitNotificationPreferencesRemoteDataSource>,
    ): NotificationPreferencesRemoteDataSource =
        if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
