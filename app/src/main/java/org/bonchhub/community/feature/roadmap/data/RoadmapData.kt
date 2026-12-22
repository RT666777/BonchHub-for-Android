package org.bonchhub.community.feature.roadmap.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.AuthClient
import org.bonchhub.community.feature.roadmap.domain.BundledRoadmap
import org.bonchhub.community.feature.roadmap.domain.Roadmap
import org.bonchhub.community.feature.roadmap.domain.RoadmapItem
import org.bonchhub.community.feature.roadmap.domain.RoadmapMilestone
import org.bonchhub.community.feature.roadmap.domain.RoadmapStage
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val FRESHNESS = 1.minutes

private const val MAXIMUM_BYTES = 1024L * 1024

private const val HTTP_NOT_MODIFIED = 304

@Serializable
data class RoadmapDocumentDto(
    val revision: Int = 0,
    val updatedAt: String? = null,
    val milestones: List<RoadmapMilestoneDto> = emptyList(),
)

@Serializable
data class RoadmapMilestoneDto(
    val id: String,
    val title: String,
    val stage: String,
    val progress: Int? = null,
    val date: String? = null,
    val hidden: Boolean = false,
    val items: List<RoadmapItemDto> = emptyList(),
)

@Serializable
data class RoadmapItemDto(
    val id: String,
    val symbol: String,
    val topic: String? = null,
    val title: String,
    val details: String = "",
    val link: String? = null,
    val hidden: Boolean = false,
)

@Serializable
data class RoadmapCacheDto(
    val etag: String? = null,
    val document: RoadmapDocumentDto,
)

interface RoadmapApi {
    @GET("roadmap")
    suspend fun roadmap(@Header("If-None-Match") etag: String?): Response<ResponseBody>
}

sealed interface RoadmapFetch {
    data object NotModified : RoadmapFetch

    data class Updated(val document: RoadmapDocumentDto, val etag: String?) : RoadmapFetch
}

interface RoadmapRemoteDataSource {
    suspend fun fetch(etag: String?): RoadmapFetch
}

@Singleton
class RetrofitRoadmapRemoteDataSource @Inject constructor(
    private val api: RoadmapApi,
    private val json: Json,
) : RoadmapRemoteDataSource {
    override suspend fun fetch(etag: String?): RoadmapFetch {
        val response = api.roadmap(etag?.takeIf(String::isNotEmpty))
        if (response.code() == HTTP_NOT_MODIFIED) return RoadmapFetch.NotModified
        val body = response.body() ?: throw IOException("Дорожная карта пришла без тела (${response.code()}).")
        if (body.contentLength() > MAXIMUM_BYTES) throw IOException("Дорожная карта слишком велика.")
        val text = body.string()
        if (text.length > MAXIMUM_BYTES) throw IOException("Дорожная карта слишком велика.")
        return RoadmapFetch.Updated(
            document = json.decodeFromString(RoadmapDocumentDto.serializer(), text),
            etag = response.headers()["ETag"],
        )
    }
}

@Singleton
class MockRoadmapRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
) : RoadmapRemoteDataSource {
    override suspend fun fetch(etag: String?): RoadmapFetch {
        university.simulateNetworkLatency()
        if (etag == MOCK_ETAG) return RoadmapFetch.NotModified
        return RoadmapFetch.Updated(BundledRoadmap.toDto().copy(revision = 1), MOCK_ETAG)
    }

    private companion object {
        const val MOCK_ETAG = "\"mock\""
    }
}

@Singleton
class RoadmapRepository @Inject constructor(
    private val remote: RoadmapRemoteDataSource,
    private val cache: DocumentCache,
) {
    val sharedKey: String = "all"

    val section = DocumentSection(
        cache = cache,
        serializer = RoadmapCacheDto.serializer(),
        keyPrefix = KEY_PREFIX,
        freshness = FRESHNESS,
        fetch = { key -> fetch(key) },
        toDomain = { it.document.toDomain() },
    )

    private suspend fun fetch(key: String): RoadmapCacheDto {
        val cached = cache.read("$KEY_PREFIX:$key", RoadmapCacheDto.serializer()) { it }
        return when (val answer = remote.fetch(cached?.etag)) {
            RoadmapFetch.NotModified -> cached ?: throw IOException("304 на дорожную карту, которой нет в кэше.")
            is RoadmapFetch.Updated -> RoadmapCacheDto(etag = answer.etag, document = answer.document)
        }
    }

    private companion object {
        const val KEY_PREFIX = "roadmap"
    }
}

internal fun RoadmapDocumentDto.toDomain() = Roadmap(
    revision = revision,
    milestones = milestones.filterNot { it.hidden }.map { milestone ->
        RoadmapMilestone(
            id = milestone.id,
            title = milestone.title,
            stage = RoadmapStage.ofWire(milestone.stage),
            progress = milestone.progress,
            date = milestone.date?.takeIf(String::isNotBlank),
            items = milestone.items.filterNot { it.hidden }.map { item ->
                RoadmapItem(
                    id = item.id,
                    symbol = item.symbol,
                    topic = RoadmapTopic.ofWire(item.topic),
                    title = item.title,
                    details = item.details,
                    link = item.link?.takeIf(String::isNotBlank),
                )
            },
        )
    },
)

private fun Roadmap.toDto() = RoadmapDocumentDto(
    revision = revision,
    milestones = milestones.map { milestone ->
        RoadmapMilestoneDto(
            id = milestone.id,
            title = milestone.title,
            stage = when (milestone.stage) {
                RoadmapStage.PLANNED -> "planned"
                RoadmapStage.IN_PROGRESS -> "in_progress"
                RoadmapStage.RELEASED -> "released"
            },
            progress = milestone.progress,
            date = milestone.date,
            items = milestone.items.map { item ->
                RoadmapItemDto(
                    id = item.id,
                    symbol = item.symbol,
                    topic = item.topic.name.lowercase(),
                    title = item.title,
                    details = item.details,
                    link = item.link,
                )
            },
        )
    },
)

@Module
@InstallIn(SingletonComponent::class)
object RoadmapDataModule {
    @Provides
    @Singleton
    fun provideRoadmapApi(@AuthClient retrofit: Retrofit): RoadmapApi =
        retrofit.create(RoadmapApi::class.java)

    @Provides
    @Singleton
    fun provideRoadmapRemoteDataSource(
        mock: dagger.Lazy<MockRoadmapRemoteDataSource>,
        real: dagger.Lazy<RetrofitRoadmapRemoteDataSource>,
    ): RoadmapRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
