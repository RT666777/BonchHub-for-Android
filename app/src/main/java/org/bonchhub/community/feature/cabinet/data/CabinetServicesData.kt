package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

interface CabinetServicesRemoteDataSource {
    suspend fun electives(userId: String, term: String): ElectivesDto

    suspend fun teacherSurvey(userId: String): TeacherSurveyDto

    suspend fun certificates(userId: String): CertificatesDto

    suspend fun serviceAccess(userId: String): ServiceAccessDto
}

@Singleton
class CabinetServicesRepository @Inject constructor(
    private val remote: CabinetServicesRemoteDataSource,
    private val cache: DocumentCache,
) {
    fun electives(term: String) = DocumentSection(
        cache = cache,
        serializer = ElectivesDto.serializer(),
        keyPrefix = "electives:$term",
        freshness = 30.minutes,
        fetch = { userId -> remote.electives(userId, term) },
        toDomain = ElectivesDto::toDomain,
    )

    val teacherSurvey = DocumentSection(
        cache = cache,
        serializer = TeacherSurveyDto.serializer(),
        keyPrefix = "teacher_survey",
        freshness = 30.minutes,
        fetch = remote::teacherSurvey,
        toDomain = TeacherSurveyDto::toDomain,
    )

    val certificates = DocumentSection(
        cache = cache,
        serializer = CertificatesDto.serializer(),
        keyPrefix = "certificates",
        freshness = 24.hours,
        fetch = remote::certificates,
        toDomain = CertificatesDto::toDomain,
    )

    val serviceAccess = DocumentSection(
        cache = cache,
        serializer = ServiceAccessDto.serializer(),
        keyPrefix = "service_access",
        freshness = 24.hours,
        fetch = remote::serviceAccess,
        toDomain = ServiceAccessDto::toDomain,
    )
}

@Module
@InstallIn(SingletonComponent::class)
object CabinetServicesModule {
    @Provides
    @Singleton
    fun provideCabinetServicesApi(@SessionClient retrofit: Retrofit): CabinetServicesApi =
        retrofit.create(CabinetServicesApi::class.java)

    @Provides
    @Singleton
    fun provideCabinetServicesRemoteDataSource(
        mock: dagger.Lazy<MockCabinetServicesRemoteDataSource>,
        real: dagger.Lazy<RetrofitCabinetServicesRemoteDataSource>,
    ): CabinetServicesRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
