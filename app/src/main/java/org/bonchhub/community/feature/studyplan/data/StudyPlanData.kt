package org.bonchhub.community.feature.studyplan.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.academic.ControlForm
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.studyplan.domain.StudyPlan
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSemester
import org.bonchhub.community.feature.studyplan.domain.StudyPlanSubject
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours

private val FRESHNESS = 6.hours

@Serializable
data class StudyPlanDto(
    @SerialName("group_id") val groupId: Int? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val semesters: List<StudyPlanSemesterDto> = emptyList(),
    @SerialName("is_cached") val isCached: Boolean? = null,
)

@Serializable
data class StudyPlanSemesterDto(
    val course: Int,
    val semester: Int,
    val subjects: List<StudyPlanSubjectDto> = emptyList(),
)

@Serializable
data class StudyPlanSubjectDto(
    val code: String,
    val name: String,
    @SerialName("hours_total") val hoursTotal: Int? = null,
    @SerialName("hours_audit") val hoursAudit: Int? = null,
    val exam: Boolean = false,
    val zachet: Boolean = false,
    @SerialName("zachet_with_grade") val zachetWithGrade: Boolean = false,
    @SerialName("course_project") val courseProject: Boolean = false,
    @SerialName("course_work") val courseWork: Boolean = false,
)

interface StudyPlanRemoteDataSource {
    suspend fun fetchStudyPlan(userId: String): StudyPlanDto
}

@Singleton
class MockStudyPlanRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : StudyPlanRemoteDataSource {
    override suspend fun fetchStudyPlan(userId: String): StudyPlanDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()

        val semesters = (1..SEMESTER_COUNT).map { semesterNumber ->
            val course = (semesterNumber + 1) / 2
            val random = seededRandom(userId, "plan", semesterNumber)
            val subjects = catalog.subjects
                .shuffled(random)
                .take(random.nextInt(5, 8))
                .mapIndexed { index, subject ->
                    val hasExam = random.nextInt(100) < 45
                    val hasCourseWork = !hasExam && random.nextInt(100) < 18
                    StudyPlanSubjectDto(
                        code = "Б1.О.%02d.%02d".format(semesterNumber, index + 1),
                        name = subject.subject,
                        hoursTotal = random.nextInt(2, 7) * 36,
                        hoursAudit = random.nextInt(1, 4) * 34,
                        exam = hasExam,
                        zachet = !hasExam && random.nextInt(100) < 70,
                        zachetWithGrade = !hasExam && random.nextInt(100) >= 70,
                        courseProject = hasExam && random.nextInt(100) < 15,
                        courseWork = hasCourseWork,
                    )
                }
            StudyPlanSemesterDto(course = course, semester = semesterNumber, subjects = subjects)
        }

        return StudyPlanDto(
            groupId = MOCK_GROUP_ID,
            updatedAt = clock.now().minusHours(SCRAPED_HOURS_AGO).toString(),
            semesters = semesters,
        )
    }

    private companion object {
        const val SEMESTER_COUNT = 8

        const val MOCK_GROUP_ID = 55210
        const val SCRAPED_HOURS_AGO = 19L
    }
}

@Singleton
class StudyPlanRepository @Inject constructor(
    remote: StudyPlanRemoteDataSource,
    cache: DocumentCache,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = StudyPlanDto.serializer(),
        keyPrefix = "study_plan",
        freshness = FRESHNESS,
        fetch = { userId -> remote.fetchStudyPlan(userId) },
        toDomain = StudyPlanDto::toDomain,
    )
}

internal fun StudyPlanDto.toDomain() = StudyPlan(
    isGroupWide = groupId != null,
    updatedAt = parseServerTimestamp(updatedAt),
    groupId = groupId?.toString(),
    semesters = semesters.map { semester ->
        StudyPlanSemester(
            course = semester.course,
            semester = semester.semester,
            subjects = semester.subjects.map { it.toDomain() },
        )
    },
)

private fun StudyPlanSubjectDto.toDomain() = StudyPlanSubject(
    code = code,
    name = name,
    hoursTotal = hoursTotal,
    hoursAudit = hoursAudit,
    controls = buildList {
        if (exam) add(ControlForm.EXAM)
        if (zachet) add(ControlForm.CREDIT)
        if (zachetWithGrade) add(ControlForm.GRADED_CREDIT)
        if (courseProject) add(ControlForm.COURSE_PROJECT)
        if (courseWork) add(ControlForm.COURSE_WORK)
    },
)

@Module
@InstallIn(SingletonComponent::class)
object StudyPlanDataModule {
    @Provides
    @Singleton
    fun provideStudyPlanApi(@SessionClient retrofit: Retrofit): StudyPlanApi =
        retrofit.create(StudyPlanApi::class.java)

    @Provides
    @Singleton
    fun provideStudyPlanRemoteDataSource(
        mock: dagger.Lazy<MockStudyPlanRemoteDataSource>,
        real: dagger.Lazy<RetrofitStudyPlanRemoteDataSource>,
    ): StudyPlanRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
