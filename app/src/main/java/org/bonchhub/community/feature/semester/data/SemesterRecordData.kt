package org.bonchhub.community.feature.semester.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.CabinetRequest
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.diary.data.DiaryRepository
import org.bonchhub.community.feature.diary.domain.JournalEntry
import org.bonchhub.community.feature.lesson.data.AttendanceMarkDto
import org.bonchhub.community.feature.lesson.data.MockLessonRemoteDataSource
import org.bonchhub.community.feature.lesson.domain.isAutomaticMarkType
import org.bonchhub.community.feature.semester.domain.SemesterAttendanceMark
import org.bonchhub.community.feature.semester.domain.SemesterJournalCell
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val FRESHNESS = 5.minutes

interface TermAttendanceApi {
    @POST("get_term_attendance_marks")
    suspend fun termAttendanceMarks(@Body request: CabinetRequest): TermAttendanceMarksDto
}

@Serializable
data class TermAttendanceMarksDto(
    @SerialName("term_key") val termKey: String,
    @SerialName("starts_on") val startsOn: String = "",
    @SerialName("ends_on") val endsOn: String = "",
    @SerialName("group_id") val groupId: Int? = null,
    val marks: List<AttendanceMarkDto> = emptyList(),
)

interface TermAttendanceRemoteDataSource {
    suspend fun fetch(userId: String): TermAttendanceMarksDto
}

@Singleton
class RetrofitTermAttendanceRemoteDataSource @Inject constructor(
    private val api: TermAttendanceApi,
) : TermAttendanceRemoteDataSource {
    override suspend fun fetch(userId: String): TermAttendanceMarksDto =
        api.termAttendanceMarks(CabinetRequest(userId))
}

@Singleton
class MockTermAttendanceRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val register: MockLessonRemoteDataSource,
    private val userPreferences: UserPreferencesRepository,
    private val clock: AppClock,
) : TermAttendanceRemoteDataSource {
    override suspend fun fetch(userId: String): TermAttendanceMarksDto {
        university.simulateNetworkLatency()
        val today = clock.today()
        val term = mockTermFor(today)
        val last = minOf(today, term.endsOn)

        val marks = ArrayList<AttendanceMarkDto>()
        var week = term.startsOn.startOfStudyWeek()
        while (!week.isAfter(last)) {
            marks += register.marksOf(week).filter { mark ->
                val day = mark.lessonDate?.let(LocalDate::parse) ?: return@filter false
                !day.isBefore(term.startsOn) && !day.isAfter(term.endsOn)
            }
            week = week.plusWeeks(1)
        }

        return TermAttendanceMarksDto(
            termKey = term.key,
            startsOn = term.startsOn.toString(),
            endsOn = term.endsOn.toString(),
            groupId = userPreferences.selectedGroup.first()?.id?.toIntOrNull(),
            marks = marks,
        )
    }
}

data class TermAttendance(
    val termKey: String,
    val groupId: String?,
    val marks: List<SemesterAttendanceMark>,
)

data class SemesterRecordInputs(
    val journal: List<SemesterJournalCell>?,
    val attendance: TermAttendance?,
)

@Singleton
class SemesterRecordRepository @Inject constructor(
    private val accounts: AccountRepository,
    private val diary: DiaryRepository,
    remote: TermAttendanceRemoteDataSource,
    cache: DocumentCache,
) {
    private val attendanceSection = DocumentSection(
        cache = cache,
        serializer = TermAttendanceMarksDto.serializer(),
        keyPrefix = "term_attendance_marks",
        freshness = FRESHNESS,
        fetch = { userId -> remote.fetch(userId) },
        toDomain = TermAttendanceMarksDto::toDomain,
    )

    private val userId: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<SemesterRecordInputs?> = userId.flatMapLatest { id ->
        if (id == null) {
            flowOf(null)
        } else {
            combine(diary.section.observe(id), attendanceSection.observe(id)) { journal, attendance ->
                SemesterRecordInputs(journal = journal?.map(JournalEntry::toCell), attendance = attendance)
            }
        }
    }

    suspend fun refresh(force: Boolean) {
        val id = userId.first() ?: return
        coroutineScope {
            launch { quietly { if (force || !diary.section.isFresh(id)) diary.section.refresh(id) } }
            launch { quietly { if (force || !attendanceSection.isFresh(id)) attendanceSection.refresh(id) } }
        }
    }

    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }
}

private fun JournalEntry.toCell() = SemesterJournalCell(date = date, subject = subject, text = mark)

internal fun TermAttendanceMarksDto.toDomain() = TermAttendance(
    termKey = termKey,
    groupId = groupId?.toString(),
    marks = marks.mapNotNull { mark ->
        val day = mark.lessonDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
        val subject = mark.subject?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val time = mark.lessonTime?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        SemesterAttendanceMark(
            lessonDate = day,
            lessonTime = time,
            subject = subject,
            isAutomatic = isAutomaticMarkType(mark.markType),
        )
    },
)

@Module
@InstallIn(SingletonComponent::class)
object SemesterRecordDataModule {
    @Provides
    @Singleton
    fun provideTermAttendanceApi(@SessionClient retrofit: Retrofit): TermAttendanceApi =
        retrofit.create(TermAttendanceApi::class.java)

    @Provides
    @Singleton
    fun provideTermAttendanceRemoteDataSource(
        mock: dagger.Lazy<MockTermAttendanceRemoteDataSource>,
        real: dagger.Lazy<RetrofitTermAttendanceRemoteDataSource>,
    ): TermAttendanceRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
