package org.bonchhub.community.feature.feedback.data

import android.net.Uri
import android.os.Build
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.CLIENT_PLATFORM
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerialName
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import org.bonchhub.community.core.video.domain.VideoStream
import kotlinx.coroutines.CancellationException
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val MINE_FRESHNESS = 2.minutes

interface SuggestionApi {
    @POST("suggest_improvment")
    suspend fun send(@Body request: SuggestionRequest)

    @GET("suggestions/videos/{videoId}/playback")
    suspend fun videoPlayback(@Path("videoId") videoId: Long): SuggestionVideoPlaybackDto
}

@Serializable
data class SuggestionVideoPlaybackDto(val url: String = "")

@Serializable
data class SuggestionRequest(
    @SerialName("user_id") val userId: String,
    val text: String,
    val images: List<String> = emptyList(),
    val videos: List<Long> = emptyList(),
    val client: SuggestionClientInfo? = null,
)

@Serializable
data class SuggestionClientInfo(
    val platform: String,
    @SerialName("app_version") val appVersion: String,
    @SerialName("app_build") val appBuild: String,
    @SerialName("os_version") val osVersion: String,
    @SerialName("device_model") val deviceModel: String,
) {
    companion object {
        fun current(): SuggestionClientInfo = SuggestionClientInfo(
            platform = CLIENT_PLATFORM,
            appVersion = BuildConfig.VERSION_NAME,
            appBuild = BuildConfig.VERSION_CODE.toString(),
            osVersion = Build.VERSION.RELEASE,
            deviceModel = listOf(Build.MANUFACTURER, Build.MODEL)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" ")
                .replaceFirstChar { it.uppercase() },
        )
    }
}

interface SuggestionRemoteDataSource {
    suspend fun send(userId: String, text: String, images: List<String>, videoIds: List<Long>)

    suspend fun videoPlaybackUrl(videoId: Long): String?

    suspend fun fetchMine(): List<MySuggestionDto>
}

@Singleton
class RetrofitSuggestionRemoteDataSource @Inject constructor(
    private val api: SuggestionApi,
    private val mine: MySuggestionsApi,
) : SuggestionRemoteDataSource {
    override suspend fun send(userId: String, text: String, images: List<String>, videoIds: List<Long>) {
        api.send(
            SuggestionRequest(
                userId = userId,
                text = text,
                images = images,
                videos = videoIds,
                client = SuggestionClientInfo.current(),
            ),
        )
    }

    override suspend fun videoPlaybackUrl(videoId: Long): String? =
        api.videoPlayback(videoId).url.takeIf(String::isNotBlank)

    override suspend fun fetchMine(): List<MySuggestionDto> = mine.mySuggestions()
}

@Singleton
class MockSuggestionRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : SuggestionRemoteDataSource {
    override suspend fun send(userId: String, text: String, images: List<String>, videoIds: List<Long>) {
        university.simulateNetworkLatency()
    }

    override suspend fun videoPlaybackUrl(videoId: Long): String? = null

    override suspend fun fetchMine(): List<MySuggestionDto> {
        university.simulateNetworkLatency()
        return mockSuggestions { daysAgo ->
            LocalDateTime.ofInstant(clock.instant(), UniversityZone)
                .minusDays(daysAgo)
                .format(ServerTimestampFormat)
        }
    }

    private companion object {
        val ServerTimestampFormat: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}

fun interface SuggestionAuthor {
    suspend fun userId(): String?
}

@Singleton
class SuggestionRepository @Inject constructor(
    private val remote: SuggestionRemoteDataSource,
    private val author: SuggestionAuthor,
    private val encoder: SuggestionImageEncoder,
    cache: DocumentCache,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = ListSerializer(MySuggestionDto.serializer()),
        keyPrefix = "my_suggestions",
        freshness = MINE_FRESHNESS,
        fetch = { remote.fetchMine() },
        toDomain = List<MySuggestionDto>::toDomain,
    )

    suspend fun send(text: String, images: List<Uri>, videoIds: List<Long> = emptyList()) {
        val userId = checkNotNull(author.userId()) { "a suggestion needs an account to sign it" }
        remote.send(
            userId = userId,
            text = text.trim(),
            images = images.map { encoder.encode(it) },
            videoIds = videoIds,
        )

        runCatching { section.refresh(userId) }
    }

    suspend fun videoPlaybackUrl(videoId: Long): String? = try {
        remote.videoPlaybackUrl(videoId)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }
}

fun SuggestionRepository.videoStream(videoId: Long): VideoStream =
    VideoStream.OnDemand("suggestion-video-$videoId") { videoPlaybackUrl(videoId) }

@Module
@InstallIn(SingletonComponent::class)
object FeedbackDataModule {
    @Provides
    @Singleton
    fun provideSuggestionApi(@SessionClient retrofit: Retrofit): SuggestionApi =
        retrofit.create(SuggestionApi::class.java)

    @Provides
    @Singleton
    fun provideMySuggestionsApi(@SessionClient retrofit: Retrofit): MySuggestionsApi =
        retrofit.create(MySuggestionsApi::class.java)

    @Provides
    @Singleton
    fun provideSuggestionAuthor(accounts: AccountRepository): SuggestionAuthor =
        SuggestionAuthor { accounts.account.first()?.userId }

    @Provides
    @Singleton
    fun provideSuggestionRemoteDataSource(
        mock: dagger.Lazy<MockSuggestionRemoteDataSource>,
        real: dagger.Lazy<RetrofitSuggestionRemoteDataSource>,
    ): SuggestionRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
