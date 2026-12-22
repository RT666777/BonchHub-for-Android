package org.bonchhub.community.feature.diary.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.mock.MockPresence
import org.bonchhub.community.core.mock.MockTimetable
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.mockPresence
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.diary.domain.JournalEntry
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.semester.domain.CourseKind
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val FRESHNESS = 10.minutes

@Serializable
data class JournalDto(val entries: List<JournalEntryDto> = emptyList())

@Serializable
data class JournalEntryDto(
    val date: String,
    val subject: String,
    val mark: String,
)

interface DiaryRemoteDataSource {
    suspend fun fetchJournal(userId: String): JournalDto
}

@Singleton
class MockDiaryRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val timetable: MockTimetable,
    private val userPreferences: UserPreferencesRepository,
    private val clock: AppClock,
) : DiaryRemoteDataSource {
    override suspend fun fetchJournal(userId: String): JournalDto {
        university.simulateNetworkLatency()
        val today = clock.today()
        val groupId = userPreferences.selectedGroup.first()?.id
            ?.takeIf { university.catalog().groupName(it) != null }

        val entries = if (groupId != null) derivedJournal(groupId, today) else scatteredJournal(userId, today)
        return JournalDto(entries = entries.sortedBy { it.date })
    }

    private suspend fun derivedJournal(groupId: String, today: LocalDate): List<JournalEntryDto> = buildList {
        var date = today.minusWeeks(WEEKS_BACK)
        while (date.isBefore(today)) {
            timetable.day(groupId, date).filterNot { it.isTimeless }.forEach { pair ->
                val type = LessonType.fromRawServerType(pair.type)
                if (CourseKind.of(type) == null) return@forEach
                val mark = when (mockPresence(date, pair)) {
                    MockPresence.ABSENT -> ABSENCE
                    else -> {
                        val random = seededRandom("journal", date.toEpochDay(), pair.slot.number)
                        val chance = if (type == LessonType.LECTURE) LECTURE_GRADE_PERCENT else CLASS_GRADE_PERCENT
                        if (random.nextInt(100) < chance) randomGrade(random.nextInt(100)) else null
                    }
                }
                if (mark != null) add(JournalEntryDto(date = date.toString(), subject = pair.subject, mark = mark))
            }
            date = date.plusDays(1)
        }
    }

    private suspend fun scatteredJournal(userId: String, today: LocalDate): List<JournalEntryDto> = buildList {
        university.catalog().subjects.forEach { subject ->
            val random = seededRandom(userId, "journal", subject.subject)
            var date = today.minusWeeks(WEEKS_BACK)
            while (date.isBefore(today)) {
                if (date.dayOfWeek != DayOfWeek.SUNDAY && random.nextInt(100) < 12) {
                    val roll = random.nextInt(100)
                    add(
                        JournalEntryDto(
                            date = date.toString(),
                            subject = subject.subject,
                            mark = if (roll < SCATTERED_ABSENCE_PERCENT) ABSENCE else randomGrade(roll),
                        ),
                    )
                }
                date = date.plusDays(1)
            }
        }
    }

    private fun randomGrade(roll: Int): String = when {
        roll < 42 -> "5"
        roll < 76 -> "4"
        roll < 93 -> "3"
        else -> "2"
    }

    private companion object {
        const val WEEKS_BACK = 14L
        const val ABSENCE = "Н"
        const val LECTURE_GRADE_PERCENT = 8
        const val CLASS_GRADE_PERCENT = 45
        const val SCATTERED_ABSENCE_PERCENT = 18
    }
}

@Singleton
class DiaryRepository @Inject constructor(
    remote: DiaryRemoteDataSource,
    cache: DocumentCache,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = JournalDto.serializer(),
        keyPrefix = "journal",
        freshness = FRESHNESS,
        fetch = { userId -> remote.fetchJournal(userId) },
        toDomain = JournalDto::toDomain,
    )
}

internal fun JournalDto.toDomain(): List<JournalEntry> = entries.mapNotNull { entry ->
    val date = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: return@mapNotNull null
    JournalEntry(date = date, subject = entry.subject, mark = entry.mark)
}

@Module
@InstallIn(SingletonComponent::class)
object DiaryDataModule {
    @Provides
    @Singleton
    fun provideDiaryApi(@SessionClient retrofit: Retrofit): DiaryApi =
        retrofit.create(DiaryApi::class.java)

    @Provides
    @Singleton
    fun provideDiaryRemoteDataSource(
        mock: dagger.Lazy<MockDiaryRemoteDataSource>,
        real: dagger.Lazy<RetrofitDiaryRemoteDataSource>,
    ): DiaryRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
