package org.bonchhub.community.feature.university.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.university.domain.AutomarkConfig
import org.bonchhub.community.feature.university.domain.AutomarkRule
import org.bonchhub.community.feature.university.domain.CabinetSubject
import org.bonchhub.community.feature.university.domain.StudyProgress
import org.bonchhub.community.feature.university.domain.SubjectSelection
import org.bonchhub.community.feature.university.domain.withSelection
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val AUTOMARK_FRESHNESS = 5.minutes

private val PROGRESS_FRESHNESS = 12.hours

private val SUBJECTS_FRESHNESS = 6.hours

@Singleton
class UniversityRepository @Inject constructor(
    private val remote: UniversityRemoteDataSource,
    cache: DocumentCache,
) {
    val automarkSection = DocumentSection(
        cache = cache,
        serializer = AutomarkStatusDto.serializer(),
        keyPrefix = "automark",
        freshness = AUTOMARK_FRESHNESS,
        fetch = { userId -> remote.fetchAutomark(userId) },
        toDomain = AutomarkStatusDto::toDomain,
    )

    val progressSection = DocumentSection(
        cache = cache,
        serializer = StudyProgressDto.serializer(),
        keyPrefix = "study_progress",
        freshness = PROGRESS_FRESHNESS,
        fetch = { userId -> remote.fetchStudyProgress(userId) },
        toDomain = StudyProgressDto::toDomain,
    )

    val subjectsSection = DocumentSection(
        cache = cache,
        serializer = CabinetSubjectsDto.serializer(),
        keyPrefix = "cabinet_subjects",
        freshness = SUBJECTS_FRESHNESS,
        fetch = { userId -> remote.fetchCabinetSubjects(userId) },
        toDomain = CabinetSubjectsDto::toDomain,
    )

    suspend fun setAutomarkEnabled(userId: String, isEnabled: Boolean) = automarkSection.edit(
        userId = userId,
        empty = AutomarkStatusDto(),
        change = { it.copy(automark = if (isEnabled) 1 else 0) },
        push = { remote.updateAutomark(userId, isEnabled) },
    )

    suspend fun setSelection(userId: String, subject: String, selection: SubjectSelection) =
        updateRules(userId) { it.withSelection(subject, selection) }

    suspend fun clearSelection(userId: String) = updateRules(userId) { emptyList() }

    private suspend fun updateRules(
        userId: String,
        change: (List<AutomarkRule>) -> List<AutomarkRule>,
    ) = automarkSection.edit(
        userId = userId,
        empty = AutomarkStatusDto(),
        change = { it.copy(subjects = change(it.toDomain().rules).map(AutomarkRule::toDto)) },
        push = { next -> remote.updateAutomarkRules(userId, next.subjects) },
    )
}

internal fun AutomarkStatusDto.toDomain() = AutomarkConfig(
    isEnabled = automark != 0,
    rules = subjects
        .map { AutomarkRule(subject = it.subject.trim(), type = it.type?.trim()?.takeIf(String::isNotEmpty)) }
        .filter { it.subject.isNotEmpty() },
)

internal fun StudyProgressDto.toDomain() = StudyProgress(course = course, semester = semester)

internal fun CabinetSubjectsDto.toDomain(): List<CabinetSubject> = subjects
    .map { subject ->
        CabinetSubject(
            name = subject.name.trim(),
            types = subject.types.map { it.trim() }.filter { it.isNotEmpty() },
        )
    }
    .filter { it.name.isNotEmpty() }

private fun AutomarkRule.toDto() = AutomarkRuleDto(subject = subject, type = type)

@Singleton
class MockUniversityRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
) : UniversityRemoteDataSource {
    private val mutex = Mutex()
    private val saved = mutableMapOf<String, AutomarkStatusDto>()

    override suspend fun fetchAutomark(userId: String): AutomarkStatusDto {
        university.simulateNetworkLatency()
        return mutex.withLock { saved.getOrPut(userId) { AutomarkStatusDto() } }
    }

    override suspend fun fetchStudyProgress(userId: String): StudyProgressDto {
        university.simulateNetworkLatency()
        val random = seededRandom(userId, "progress")
        val course = random.nextInt(1, 5)
        return StudyProgressDto(course = course, semester = course * 2 - random.nextInt(2))
    }

    override suspend fun fetchCabinetSubjects(userId: String): CabinetSubjectsDto {
        university.simulateNetworkLatency()
        return CabinetSubjectsDto(
            subjects = university.catalog().subjects.map { subject ->
                CabinetSubjectDto(name = subject.subject, types = subject.types)
            },
        )
    }

    override suspend fun updateAutomark(userId: String, isEnabled: Boolean) {
        university.simulateNetworkLatency()
        mutex.withLock {
            val current = saved.getOrPut(userId) { AutomarkStatusDto() }
            saved[userId] = current.copy(automark = if (isEnabled) 1 else 0)
        }
    }

    override suspend fun updateAutomarkRules(userId: String, rules: List<AutomarkRuleDto>) {
        university.simulateNetworkLatency()
        mutex.withLock {
            val current = saved.getOrPut(userId) { AutomarkStatusDto() }
            saved[userId] = current.copy(subjects = rules)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object UniversityDataModule {
    @Provides
    @Singleton
    fun provideUniversityApi(@SessionClient retrofit: Retrofit): UniversityApi =
        retrofit.create(UniversityApi::class.java)

    @Provides
    @Singleton
    fun provideUniversityRemoteDataSource(
        mock: dagger.Lazy<MockUniversityRemoteDataSource>,
        real: dagger.Lazy<RetrofitUniversityRemoteDataSource>,
    ): UniversityRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
