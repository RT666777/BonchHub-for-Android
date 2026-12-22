package org.bonchhub.community.feature.recordbook.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.recordbook.domain.RecordBook
import org.bonchhub.community.feature.recordbook.domain.RecordBookEntry
import org.bonchhub.community.feature.recordbook.domain.RecordBookSemester
import org.bonchhub.community.feature.recordbook.domain.RecordBookTeacher
import org.bonchhub.community.feature.recordbook.domain.averageGrade
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours

private val FRESHNESS = 3.hours

@Serializable
data class RecordBookDto(
    val semesters: List<RecordBookSemesterDto> = emptyList(),
    @SerialName("average_grade") val averageGrade: Double? = null,
    @SerialName("graded_count") val gradedCount: Int = 0,
    @SerialName("is_cached") val isCached: Boolean? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class RecordBookSemesterDto(
    val course: Int,
    val semester: Int,
    val entries: List<RecordBookEntryDto> = emptyList(),
    @SerialName("average_grade") val averageGrade: Double? = null,
)

@Serializable
data class RecordBookEntryDto(
    val name: String,
    val hours: Int? = null,
    val control: String = "",
    val grade: String = "",
    @SerialName("grade_value") val gradeValue: Int? = null,
    val teachers: List<RecordBookTeacherDto> = emptyList(),
    val date: String? = null,
)

@Serializable
data class RecordBookTeacherDto(
    val name: String,
    @SerialName("teacher_id") val teacherId: Int? = null,
)

interface RecordBookRemoteDataSource {
    suspend fun fetchRecordBook(userId: String): RecordBookDto
}

@Singleton
class MockRecordBookRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : RecordBookRemoteDataSource {
    override suspend fun fetchRecordBook(userId: String): RecordBookDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val today = clock.today()

        val semesters = (1..CLOSED_SEMESTERS + 1).map { semesterNumber ->
            val isOpen = semesterNumber > CLOSED_SEMESTERS
            val random = seededRandom(userId, "record_book", semesterNumber)
            val entries = catalog.subjects
                .shuffled(random)
                .take(random.nextInt(4, 7))
                .map { subject ->
                    val isExam = random.nextInt(100) < 45
                    val isGradedCredit = !isExam && random.nextInt(100) < 20
                    val gradeValue = when {
                        isOpen -> null
                        isExam || isGradedCredit -> weightedGrade(random.nextInt(100))
                        else -> null
                    }
                    val teacherName = subject.teachers.random(random)

                    RecordBookEntryDto(
                        name = subject.subject,
                        hours = random.nextInt(2, 7) * 36,
                        control = when {
                            isOpen -> "unknown"
                            isExam -> "exam"
                            else -> "zachet"
                        },
                        grade = when {
                            isOpen -> ""
                            gradeValue != null -> gradeValue.toString()
                            else -> "зачтено"
                        },
                        gradeValue = gradeValue,
                        teachers = listOf(
                            RecordBookTeacherDto(
                                name = teacherName,
                                teacherId = catalog.teacherIdOf(teacherName),
                            ),
                        ),
                        date = if (isOpen) {
                            null
                        } else {
                            sessionDate(today, semesterNumber, random.nextInt(0, 12)).toString()
                        },
                    )
                }
            RecordBookSemesterDto(
                course = (semesterNumber + 1) / 2,
                semester = semesterNumber,
                entries = entries,
                averageGrade = entries.mapNotNull { it.gradeValue }
                    .takeIf { it.isNotEmpty() }
                    ?.let { it.sum().toDouble() / it.size },
            )
        }

        val allValues = semesters.flatMap { it.entries }.mapNotNull { it.gradeValue }
        return RecordBookDto(
            semesters = semesters.reversed(),
            averageGrade = allValues.takeIf { it.isNotEmpty() }
                ?.let { it.sum().toDouble() / it.size },
            gradedCount = allValues.size,
        )
    }

    private fun weightedGrade(roll: Int): Int = when {
        roll < 42 -> 5
        roll < 80 -> 4
        else -> 3
    }

    private fun sessionDate(today: LocalDate, semesterNumber: Int, dayOffset: Int): LocalDate {
        val semestersAgo = CLOSED_SEMESTERS + 1 - semesterNumber
        val isWinter = semesterNumber % 2 == 1
        val base = today.minusMonths(semestersAgo * 6L)
        return base.withMonth(if (isWinter) 1 else 6).withDayOfMonth(9).plusDays(dayOffset.toLong())
    }

    private companion object {
        const val CLOSED_SEMESTERS = 6
    }
}

@Singleton
class RecordBookRepository @Inject constructor(
    remote: RecordBookRemoteDataSource,
    cache: DocumentCache,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = RecordBookDto.serializer(),
        keyPrefix = "record_book",
        freshness = FRESHNESS,
        fetch = { userId -> remote.fetchRecordBook(userId) },
        toDomain = RecordBookDto::toDomain,
    )
}

internal fun RecordBookDto.toDomain(): RecordBook {
    val semesters = semesters.map { semester ->
        val entries = semester.entries.map { it.toDomain() }
        RecordBookSemester(
            course = semester.course,
            semester = semester.semester,
            entries = entries,
            averageGrade = semester.averageGrade ?: entries.averageGrade(),
        )
    }
    return RecordBook(
        semesters = semesters,
        averageGrade = averageGrade ?: semesters.flatMap { it.entries }.averageGrade(),
        gradedCount = gradedCount,
    )
}

private fun RecordBookEntryDto.toDomain() = RecordBookEntry(
    name = name,
    hours = hours,
    control = ControlForm.fromZachetkaControl(control, hasNumericGrade = gradeValue != null),
    grade = grade,
    gradeValue = gradeValue,
    teachers = teachers.map { RecordBookTeacher(it.name, it.teacherId) },
    date = date?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
)

@Module
@InstallIn(SingletonComponent::class)
object RecordBookDataModule {
    @Provides
    @Singleton
    fun provideRecordBookApi(@SessionClient retrofit: Retrofit): RecordBookApi =
        retrofit.create(RecordBookApi::class.java)

    @Provides
    @Singleton
    fun provideRecordBookRemoteDataSource(
        mock: dagger.Lazy<MockRecordBookRemoteDataSource>,
        real: dagger.Lazy<RetrofitRecordBookRemoteDataSource>,
    ): RecordBookRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
