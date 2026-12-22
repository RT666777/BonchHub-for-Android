package org.bonchhub.community.feature.academicinfo.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.academicinfo.domain.AcademicInfo
import org.bonchhub.community.feature.academicinfo.domain.academicValuesOf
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
import retrofit2.http.GET
import retrofit2.http.PUT
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

interface AcademicInfoApi {
    @GET("me/academic_info")
    suspend fun info(): AcademicInfoDto

    @PUT("me/academic_info/visibility")
    suspend fun setVisibility(@Body request: UpdateAcademicVisibilityRequest): AcademicInfoDto
}

@Serializable
data class AcademicInfoDto(
    val values: Map<String, String?> = emptyMap(),
    val visible: List<String> = emptyList(),
    @SerialName("synced_at") val syncedAt: String? = null,
)

@Serializable
data class UpdateAcademicVisibilityRequest(val visible: List<String>)

internal fun Set<AcademicField>.toWire(): List<String> =
    AcademicField.entries.filter { it in this }.map { it.wire }

internal fun AcademicInfoDto.toDomain() = AcademicInfo(
    values = academicValuesOf(values),
    visibleFields = visible.mapNotNullTo(LinkedHashSet()) { AcademicField.fromWire(it) },
    syncedAt = parseServerTimestamp(syncedAt),
)

interface AcademicInfoRemoteDataSource {
    suspend fun fetch(): AcademicInfoDto
    suspend fun setVisible(visible: List<String>): AcademicInfoDto
}

@Singleton
class RetrofitAcademicInfoRemoteDataSource @Inject constructor(
    private val api: AcademicInfoApi,
) : AcademicInfoRemoteDataSource {
    override suspend fun fetch(): AcademicInfoDto = api.info()

    override suspend fun setVisible(visible: List<String>): AcademicInfoDto =
        api.setVisibility(UpdateAcademicVisibilityRequest(visible))
}

private val ACADEMIC_INFO_FRESHNESS = 2.minutes

@Singleton
class AcademicInfoRepository @Inject constructor(
    private val remote: AcademicInfoRemoteDataSource,
    cache: DocumentCache,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = AcademicInfoDto.serializer(),
        keyPrefix = "academic_info",
        freshness = ACADEMIC_INFO_FRESHNESS,
        fetch = { remote.fetch() },
        toDomain = AcademicInfoDto::toDomain,
    )

    suspend fun refreshIfStale(userId: String) {
        if (!section.isFresh(userId)) runCatching { section.refresh(userId) }
    }

    suspend fun setVisible(userId: String, field: AcademicField, visible: Boolean) {
        val current = section.peek(userId) ?: return
        if (visible && current.values[field] == null) return
        if ((field in current.visibleFields) == visible) return

        section.editConfirmed(
            userId = userId,
            empty = AcademicInfoDto(),
            change = { document ->
                val stored = document.toDomain()
                val next = when {
                    !visible -> stored.visibleFields - field
                    stored.values[field] != null -> stored.visibleFields + field
                    else -> stored.visibleFields
                }
                val unknown = document.visible.filter { AcademicField.fromWire(it) == null }
                document.copy(visible = next.toWire() + unknown)
            },
            confirm = { next -> remote.setVisible(next.visible) },
        )
    }
}

@Singleton
class MockAcademicInfoRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
) : AcademicInfoRemoteDataSource {
    private val mutex = Mutex()
    private var visible: List<String>? = null

    override suspend fun fetch(): AcademicInfoDto {
        university.simulateNetworkLatency()
        return document()
    }

    override suspend fun setVisible(visible: List<String>): AcademicInfoDto {
        university.simulateNetworkLatency()
        mutex.withLock { this.visible = visible }
        return document()
    }

    suspend fun publicValues(): Map<String, String> {
        val document = document()
        return document.values
            .filterKeys { it in document.visible }
            .mapNotNull { (key, value) -> value?.let { key to it } }
            .toMap()
    }

    private suspend fun document(): AcademicInfoDto {
        val catalog = university.catalog()
        val student = catalog.demoStudent
        val shown = mutex.withLock {
            visible ?: AcademicField.entries
                .filter { it.wire in DEMO_INITIALLY_VISIBLE }
                .map { it.wire }
                .also { visible = it }
        }
        return AcademicInfoDto(
            values = catalog.studentAcademicValues(student),
            visible = shown,
            syncedAt = Instant.now().toString(),
        )
    }

    private companion object {
        val DEMO_INITIALLY_VISIBLE = setOf("group", "course")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AcademicInfoDataModule {
    @Provides
    @Singleton
    fun provideAcademicInfoApi(@SessionClient retrofit: Retrofit): AcademicInfoApi =
        retrofit.create(AcademicInfoApi::class.java)

    @Provides
    @Singleton
    fun provideAcademicInfoRemoteDataSource(
        mock: dagger.Lazy<MockAcademicInfoRemoteDataSource>,
        real: dagger.Lazy<RetrofitAcademicInfoRemoteDataSource>,
    ): AcademicInfoRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
