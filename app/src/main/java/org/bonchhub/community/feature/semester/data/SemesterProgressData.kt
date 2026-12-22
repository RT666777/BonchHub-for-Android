package org.bonchhub.community.feature.semester.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockTimetable
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.semester.domain.CourseKind
import org.bonchhub.community.feature.semester.domain.CourseRow
import org.bonchhub.community.feature.semester.domain.SemesterCoverage
import org.bonchhub.community.feature.semester.domain.SemesterProgress
import org.bonchhub.community.feature.semester.domain.SemesterTerm
import org.bonchhub.community.feature.semester.domain.SubjectCourse
import org.bonchhub.community.feature.semester.domain.parseOccurrence
import org.bonchhub.community.feature.semester.domain.subjectKey
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours

private val FRESHNESS = 6.hours

interface SemesterProgressApi {
    @POST("get_semester_progress")
    suspend fun semesterProgress(@Body request: SemesterProgressRequest): SemesterProgressDto
}

@Serializable
data class SemesterProgressRequest(val group: Int)

@Serializable
data class SemesterProgressDto(
    @SerialName("group_id") val groupId: Int,
    val term: SemesterTermDto,
    val coverage: SemesterCoverageDto,
    val subjects: List<SemesterSubjectDto> = emptyList(),
    @SerialName("generated_at") val generatedAt: String? = null,
)

@Serializable
data class SemesterTermDto(
    val key: String,
    val title: String,
    @SerialName("starts_on") val startsOn: String,
    @SerialName("ends_on") val endsOn: String,
)

@Serializable
data class SemesterCoverageDto(
    @SerialName("weeks_total") val weeksTotal: Int = 0,
    @SerialName("weeks_known") val weeksKnown: Int = 0,
)

@Serializable
data class SemesterSubjectDto(
    val key: String,
    val title: String,
    val kinds: List<SemesterSubjectKindDto> = emptyList(),
)

@Serializable
data class SemesterSubjectKindDto(
    val kind: String,
    val occurrences: List<String> = emptyList(),
)

interface SemesterProgressRemoteDataSource {
    suspend fun fetch(groupId: String): SemesterProgressDto
}

@Singleton
class RetrofitSemesterProgressRemoteDataSource @Inject constructor(
    private val api: SemesterProgressApi,
) : SemesterProgressRemoteDataSource {
    override suspend fun fetch(groupId: String): SemesterProgressDto {
        val number = requireNotNull(groupId.toIntOrNull()) { "not a server group id: $groupId" }
        return api.semesterProgress(SemesterProgressRequest(number))
    }
}

@Singleton
class MockSemesterProgressRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val timetable: MockTimetable,
    private val clock: AppClock,
) : SemesterProgressRemoteDataSource {
    override suspend fun fetch(groupId: String): SemesterProgressDto {
        university.simulateNetworkLatency()
        val term = mockTermFor(clock.today())
        val occurrences = LinkedHashMap<Pair<String, String>, MutableSet<String>>()
        val titles = HashMap<String, String>()

        var day = term.startsOn
        while (!day.isAfter(term.endsOn)) {
            if (day.dayOfWeek != DayOfWeek.SUNDAY) {
                timetable.day(groupId, day).forEach { pair ->
                    val kind = CourseKind.of(LessonType.fromRawServerType(pair.type))
                    if (kind != null && !pair.isTimeless) {
                        val title = pair.subject.substringBefore('(').trim()
                        val key = subjectKey(title)
                        titles.putIfAbsent(key, title)
                        occurrences.getOrPut(key to kind.wire) { sortedSetOf() }
                            .add("$day ${pair.slot.printedStart}")
                    }
                }
            }
            day = day.plusDays(1)
        }

        val weeks = term.weekCount().toInt()
        return SemesterProgressDto(
            groupId = groupId.toIntOrNull() ?: 0,
            term = SemesterTermDto(
                key = term.key,
                title = term.title,
                startsOn = term.startsOn.toString(),
                endsOn = term.endsOn.toString(),
            ),
            coverage = SemesterCoverageDto(weeksTotal = weeks, weeksKnown = weeks),
            subjects = occurrences.entries
                .groupBy({ it.key.first }) { (key, moments) ->
                    SemesterSubjectKindDto(kind = key.second, occurrences = moments.toList())
                }
                .map { (key, kinds) -> SemesterSubjectDto(key = key, title = titles.getValue(key), kinds = kinds) }
                .sortedBy { it.title.lowercase() },
            generatedAt = clock.now().toString(),
        )
    }
}

internal fun mockTermFor(today: LocalDate): SemesterTerm {
    val isAutumn = today.monthValue in AUTUMN_MONTHS
    if (isAutumn) {
        val startYear = if (today.monthValue == 1) today.year - 1 else today.year
        return SemesterTerm(
            key = "$startYear-autumn",
            title = "Осенний семестр $startYear/${startYear + 1}",
            startsOn = LocalDate.of(startYear, 9, 1),
            endsOn = LocalDate.of(startYear + 1, 1, 31),
        )
    }
    return SemesterTerm(
        key = "${today.year}-spring",
        title = "Весенний семестр ${today.year - 1}/${today.year}",
        startsOn = LocalDate.of(today.year, 2, 1),
        endsOn = LocalDate.of(today.year, 6, 30),
    )
}

private val AUTUMN_MONTHS = setOf(7, 8, 9, 10, 11, 12, 1)

private fun SemesterTerm.weekCount(): Long {
    val first = startsOn.minusDays((startsOn.dayOfWeek.value - 1).toLong())
    val last = endsOn.minusDays((endsOn.dayOfWeek.value - 1).toLong())
    return java.time.temporal.ChronoUnit.WEEKS.between(first, last) + 1
}

@Singleton
class SemesterProgressRepository @Inject constructor(
    private val remote: SemesterProgressRemoteDataSource,
    cache: DocumentCache,
) {
    private val section = DocumentSection(
        cache = cache,
        serializer = SemesterProgressDto.serializer(),
        keyPrefix = "semester_progress",
        freshness = FRESHNESS,
        fetch = { groupId -> remote.fetch(groupId) },
        toDomain = SemesterProgressDto::toDomain,
    )

    private val locks = ConcurrentHashMap<String, Mutex>()

    fun observe(groupId: String): Flow<SemesterProgress?> =
        section.observe(groupId).map { it?.copy(groupId = groupId) }

    suspend fun peek(groupId: String): SemesterProgress? = section.peek(groupId)?.copy(groupId = groupId)

    suspend fun refresh(groupId: String, force: Boolean = false) {
        locks.getOrPut(groupId) { Mutex() }.withLock {
            if (!force && section.isFresh(groupId)) return
            section.refresh(groupId)
        }
    }
}

internal fun SemesterProgressDto.toDomain(): SemesterProgress {
    val start = runCatching { LocalDate.parse(term.startsOn) }.getOrNull()
    val end = runCatching { LocalDate.parse(term.endsOn) }.getOrNull()
    return SemesterProgress(
        groupId = groupId.toString(),
        term = if (start != null && end != null) {
            SemesterTerm(key = term.key, title = term.title, startsOn = start, endsOn = end)
        } else {
            null
        },
        coverage = SemesterCoverage(coverage.weeksTotal, coverage.weeksKnown),
        courses = subjects.mapNotNull { subject ->
            val rows = subject.kinds.mapNotNull { row ->
                val kind = CourseKind.fromWire(row.kind) ?: return@mapNotNull null
                val moments = row.occurrences.mapNotNull(::parseOccurrence).distinct().sorted()
                if (moments.isEmpty()) null else CourseRow(kind, moments)
            }
            if (rows.isEmpty()) null else SubjectCourse(subjectKey(subject.title), subject.title, rows)
        },
    )
}

@Module
@InstallIn(SingletonComponent::class)
object SemesterProgressDataModule {
    @Provides
    @Singleton
    fun provideSemesterProgressApi(@SessionClient retrofit: Retrofit): SemesterProgressApi =
        retrofit.create(SemesterProgressApi::class.java)

    @Provides
    @Singleton
    fun provideSemesterProgressRemoteDataSource(
        mock: dagger.Lazy<MockSemesterProgressRemoteDataSource>,
        real: dagger.Lazy<RetrofitSemesterProgressRemoteDataSource>,
    ): SemesterProgressRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
