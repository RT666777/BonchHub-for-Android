package org.bonchhub.community.feature.calendarsync.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.schedule.data.remote.MockScheduleRemoteDataSource
import org.bonchhub.community.feature.schedule.data.remote.PairDto
import org.bonchhub.community.feature.schedule.data.remote.PairResponse
import org.bonchhub.community.feature.schedule.data.remote.ScheduleDayDto
import org.bonchhub.community.feature.schedule.data.toDomain
import org.bonchhub.community.feature.schedule.data.toEntities
import org.bonchhub.community.feature.schedule.domain.mergeSubgroupDuplicates
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.semester.data.SemesterCoverageDto
import org.bonchhub.community.feature.semester.data.SemesterTermDto
import org.bonchhub.community.feature.semester.data.mockTermFor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val FRESHNESS = 30.minutes

interface SemesterScheduleApi {
    @POST("get_semester_schedule")
    suspend fun semesterSchedule(@Body request: SemesterScheduleRequest): SemesterScheduleDto
}

@Serializable
data class SemesterScheduleRequest(val group: Int)

@Serializable
data class SemesterScheduleDto(
    @SerialName("group_id") val groupId: Int,
    val term: SemesterTermDto,
    val coverage: SemesterCoverageDto = SemesterCoverageDto(),
    val weeks: List<SemesterScheduleWeekDto> = emptyList(),
)

@Serializable
data class SemesterScheduleWeekDto(
    @SerialName("week_start") val weekStart: String,
    val known: Boolean = false,
    @SerialName("checked_at") val checkedAt: String? = null,
    val days: List<List<PairResponse>> = emptyList(),
)

data class SemesterSchedule(
    val termEnd: LocalDate?,
    val weeks: Map<LocalDate, List<Lesson>>,
)

internal fun SemesterScheduleDto.toDomain(): SemesterSchedule {
    val groupId = groupId.toString()
    val weeks = HashMap<LocalDate, List<Lesson>>()
    this.weeks.forEach { week ->
        if (!week.known) return@forEach
        val monday = runCatching { LocalDate.parse(week.weekStart) }.getOrNull()?.startOfStudyWeek()
            ?: return@forEach
        weeks[monday] = week.days.take(STUDY_DAYS_PER_WEEK).flatMapIndexed { index, pairs ->
            ScheduleDayDto(
                date = monday.plusDays(index.toLong()).toString(),
                pairs = pairs.map { it.toPairDto() },
            ).toEntities(groupId)
        }.map { it.toDomain() }.mergeSubgroupDuplicates()
    }
    return SemesterSchedule(
        termEnd = runCatching { LocalDate.parse(term.endsOn) }.getOrNull(),
        weeks = weeks,
    )
}

private fun PairResponse.toPairDto() = PairDto(
    pairNumber = pairNumber.orEmpty(),
    timeStart = timeStart.orEmpty(),
    timeEnd = timeEnd.orEmpty(),
    subject = subject.orEmpty(),
    teacher = teacher.orEmpty(),
    room = room.orEmpty(),
    type = type.orEmpty(),
)

interface SemesterScheduleRemoteDataSource {
    suspend fun fetch(groupId: String): SemesterScheduleDto
}

@Singleton
class RetrofitSemesterScheduleRemoteDataSource @Inject constructor(
    private val api: SemesterScheduleApi,
) : SemesterScheduleRemoteDataSource {
    override suspend fun fetch(groupId: String): SemesterScheduleDto {
        val number = requireNotNull(groupId.toIntOrNull()) { "not a server group id: $groupId" }
        return api.semesterSchedule(SemesterScheduleRequest(number))
    }
}

@Singleton
class MockSemesterScheduleRemoteDataSource @Inject constructor(
    private val feed: MockScheduleRemoteDataSource,
    private val clock: AppClock,
) : SemesterScheduleRemoteDataSource {
    override suspend fun fetch(groupId: String): SemesterScheduleDto {
        val term = mockTermFor(clock.today())
        val weeks = generateSequence(term.startsOn.startOfStudyWeek()) { it.plusWeeks(1) }
            .takeWhile { !it.isAfter(term.endsOn) }
            .toList()
            .map { monday ->
                SemesterScheduleWeekDto(
                    weekStart = monday.toString(),
                    known = true,
                    days = feed.publishedWeek(groupId, monday).map { day -> day.pairs.map { it.toResponse() } },
                )
            }
        return SemesterScheduleDto(
            groupId = groupId.toIntOrNull() ?: 0,
            term = SemesterTermDto(
                key = term.key,
                title = term.title,
                startsOn = term.startsOn.toString(),
                endsOn = term.endsOn.toString(),
            ),
            coverage = SemesterCoverageDto(weeksTotal = weeks.size, weeksKnown = weeks.size),
            weeks = weeks,
        )
    }

    private fun PairDto.toResponse() = PairResponse(
        pairNumber = pairNumber,
        timeStart = timeStart,
        timeEnd = timeEnd,
        subject = subject,
        teacher = teacher,
        room = room,
        type = type,
    )
}

@Singleton
class SemesterScheduleRepository @Inject constructor(
    private val remote: SemesterScheduleRemoteDataSource,
    cache: DocumentCache,
) {
    private val section = DocumentSection(
        cache = cache,
        serializer = SemesterScheduleDto.serializer(),
        keyPrefix = "semester_schedule",
        freshness = FRESHNESS,
        fetch = { groupId -> remote.fetch(groupId) },
        toDomain = SemesterScheduleDto::toDomain,
    )

    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun peek(groupId: String): SemesterSchedule? = section.peek(groupId)

    suspend fun fetchedAt(groupId: String): Instant? = section.fetchedAt(groupId)

    suspend fun isFresh(groupId: String): Boolean = section.isFresh(groupId)

    suspend fun refresh(groupId: String): Boolean =
        locks.getOrPut(groupId) { Mutex() }.withLock {
            if (section.isFresh(groupId)) return@withLock false
            section.refresh(groupId)
            true
        }
}

@Module
@InstallIn(SingletonComponent::class)
object SemesterScheduleDataModule {
    @Provides
    @Singleton
    fun provideSemesterScheduleApi(@SessionClient retrofit: Retrofit): SemesterScheduleApi =
        retrofit.create(SemesterScheduleApi::class.java)

    @Provides
    @Singleton
    fun provideSemesterScheduleRemoteDataSource(
        mock: dagger.Lazy<MockSemesterScheduleRemoteDataSource>,
        real: dagger.Lazy<RetrofitSemesterScheduleRemoteDataSource>,
    ): SemesterScheduleRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
