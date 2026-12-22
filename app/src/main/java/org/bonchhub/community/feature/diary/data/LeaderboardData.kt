package org.bonchhub.community.feature.diary.data

import androidx.compose.runtime.Immutable
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.core.media.UserBadgeDto
import org.bonchhub.community.core.media.statusEmojiOf
import org.bonchhub.community.core.media.toUserBadges
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

private val LIVE_FRESHNESS = 15.minutes
private val ARCHIVE_FRESHNESS = 365.days
private const val LEADERBOARD_SIZE = 30

@Immutable
data class LeaderboardEntry(
    val rank: Int,
    val userId: String,
    val name: String,
    val avatarUrl: String?,
    val emoji: StatusEmoji?,
    val badges: List<UserBadge>,
    val absences: Int,
) {
    val isIdentified: Boolean get() = userId.isNotEmpty()
}

@Immutable
data class LeaderboardSeason(
    val key: String,
    val title: String,
    val startsOn: LocalDate?,
    val endsOn: LocalDate?,
    val isCurrent: Boolean,
    val isClosed: Boolean,
)

@Immutable
data class LeaderboardBoard(
    val entries: List<LeaderboardEntry>,
    val season: LeaderboardSeason?,
)

@Immutable
data class LeaderboardSeasonSummary(
    val season: LeaderboardSeason,
    val champion: LeaderboardEntry?,
)

@Serializable
data class LeaderboardDto(
    val leaderboard: List<LeaderboardEntryDto> = emptyList(),
    val season: LeaderboardSeasonDto? = null,
)

@Serializable
data class LeaderboardEntryDto(
    val rank: Int,
    @SerialName("user_id") val userId: String = "",
    @SerialName("first_name") val firstName: String = "",
    @SerialName("last_name") val lastName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("emoji_id") val emojiId: String? = null,
    val badges: List<UserBadgeDto> = emptyList(),
    @SerialName("absences_count") val absencesCount: Int = 0,
)

@Serializable
data class LeaderboardSeasonDto(
    val key: String = "",
    val title: String = "",
    @SerialName("starts_on") val startsOn: String = "",
    @SerialName("ends_on") val endsOn: String = "",
    @SerialName("is_current") val isCurrent: Boolean = false,
    @SerialName("is_closed") val isClosed: Boolean = false,
)

@Serializable
data class LeaderboardSeasonsDto(val seasons: List<LeaderboardSeasonSummaryDto> = emptyList())

@Serializable
data class LeaderboardSeasonSummaryDto(
    val season: LeaderboardSeasonDto,
    val champion: LeaderboardEntryDto? = null,
)

interface LeaderboardRemoteDataSource {
    suspend fun fetchLeaderboard(): LeaderboardDto
    suspend fun fetchSeason(seasonKey: String): LeaderboardDto
    suspend fun fetchSeasons(): LeaderboardSeasonsDto
}

@Singleton
class MockLeaderboardRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : LeaderboardRemoteDataSource {
    override suspend fun fetchLeaderboard(): LeaderboardDto {
        university.simulateNetworkLatency()
        return board(currentSeason().copy(isCurrent = true))
    }

    override suspend fun fetchSeason(seasonKey: String): LeaderboardDto {
        university.simulateNetworkLatency()
        val current = currentSeason()
        if (seasonKey == current.key) return board(current.copy(isCurrent = true))
        return board(seasonOf(seasonKey).copy(isClosed = true))
    }

    override suspend fun fetchSeasons(): LeaderboardSeasonsDto {
        university.simulateNetworkLatency()
        val current = currentSeason()
        val previous = seasonOf(previousKey(current.key)).copy(isClosed = true)
        return LeaderboardSeasonsDto(
            seasons = listOf(
                LeaderboardSeasonSummaryDto(season = current.copy(isCurrent = true)),
                LeaderboardSeasonSummaryDto(
                    season = previous,
                    champion = board(previous).leaderboard.firstOrNull(),
                ),
            ),
        )
    }

    private suspend fun board(season: LeaderboardSeasonDto): LeaderboardDto {
        val catalog = university.catalog()
        val random = seededRandom("leaderboard", season.key)

        val entries = catalog.students
            .shuffled(random)
            .take(LEADERBOARD_SIZE)
            .map { name -> name to random.nextInt(6, 64) }
            .sortedByDescending { (_, absences) -> absences }
            .mapIndexed { index, (name, absences) ->
                val parts = name.split(' ', limit = 2)
                LeaderboardEntryDto(
                    rank = index + 1,
                    userId = catalog.studentIdOf(name),
                    firstName = parts.firstOrNull().orEmpty(),
                    lastName = parts.getOrNull(1).orEmpty(),
                    emojiId = if (index % 4 == 0) MOCK_EMOJI[index % MOCK_EMOJI.size] else null,
                    badges = if (season.isClosed && index == 0) listOf(CHAMPION_BADGE) else emptyList(),
                    absencesCount = absences,
                )
            }

        return LeaderboardDto(leaderboard = entries, season = season)
    }

    private fun currentSeason(): LeaderboardSeasonDto {
        val today = clock.today()
        val startYear = if (today.monthValue >= SEASON_START_MONTH) today.year else today.year - 1
        return seasonOf("$startYear-${startYear + 1}")
    }

    private fun seasonOf(key: String): LeaderboardSeasonDto {
        val startYear = key.substringBefore('-').toInt()
        return LeaderboardSeasonDto(
            key = key,
            title = "$startYear/${(startYear + 1) % 100}",
            startsOn = "$startYear-09-01",
            endsOn = "${startYear + 1}-08-31",
        )
    }

    private fun previousKey(key: String): String {
        val startYear = key.substringBefore('-').toInt() - 1
        return "$startYear-${startYear + 1}"
    }

    private companion object {
        const val SEASON_START_MONTH = 9
        val MOCK_EMOJI = listOf("🔥", "😴", "🎧", "🛌")

        val CHAMPION_BADGE = UserBadgeDto(
            id = "absence_champion",
            emojiId = "👑",
            title = "Топ-1 по прогулам",
            description = "Первое место в лидерборде по пропускам. Значок остаётся до конца текущего сезона.",
        )
    }
}

@Singleton
class LeaderboardRepository @Inject constructor(
    private val remote: LeaderboardRemoteDataSource,
    cache: DocumentCache,
) {
    private val live = DocumentSection(
        cache = cache,
        serializer = LeaderboardDto.serializer(),
        keyPrefix = "leaderboard",
        freshness = LIVE_FRESHNESS,
        fetch = { remote.fetchLeaderboard() },
        toDomain = LeaderboardDto::toDomain,
    )

    private val archive = DocumentSection(
        cache = cache,
        serializer = LeaderboardDto.serializer(),
        keyPrefix = "leaderboard_season",
        freshness = ARCHIVE_FRESHNESS,
        fetch = { seasonKey -> remote.fetchSeason(seasonKey) },
        toDomain = LeaderboardDto::toDomain,
    )

    private val seasons = DocumentSection(
        cache = cache,
        serializer = LeaderboardSeasonsDto.serializer(),
        keyPrefix = "leaderboard_seasons",
        freshness = LIVE_FRESHNESS,
        fetch = { remote.fetchSeasons() },
        toDomain = LeaderboardSeasonsDto::toDomain,
    )

    fun observeBoard(seasonKey: String?): Flow<LeaderboardBoard?> =
        section(seasonKey).observe(key(seasonKey))

    suspend fun peekBoard(seasonKey: String?): LeaderboardBoard? =
        section(seasonKey).peek(key(seasonKey))

    suspend fun isBoardFresh(seasonKey: String?): Boolean =
        section(seasonKey).isFresh(key(seasonKey))

    suspend fun refreshBoard(seasonKey: String?) = section(seasonKey).refresh(key(seasonKey))

    fun observeSeasons(): Flow<List<LeaderboardSeasonSummary>?> = seasons.observe(SHARED_KEY)

    suspend fun peekSeasons(): List<LeaderboardSeasonSummary>? = seasons.peek(SHARED_KEY)

    suspend fun refreshSeasons() = seasons.refresh(SHARED_KEY)

    private fun section(seasonKey: String?) = if (seasonKey == null) live else archive

    private fun key(seasonKey: String?) = seasonKey ?: SHARED_KEY

    private companion object {
        const val SHARED_KEY = "all"
    }
}

internal fun LeaderboardDto.toDomain() = LeaderboardBoard(
    entries = leaderboard.map(LeaderboardEntryDto::toDomain),
    season = season?.toDomain(),
)

internal fun LeaderboardSeasonsDto.toDomain(): List<LeaderboardSeasonSummary> =
    seasons.map { summary ->
        LeaderboardSeasonSummary(
            season = summary.season.toDomain(),
            champion = summary.champion?.toDomain(),
        )
    }

private fun LeaderboardEntryDto.toDomain() = LeaderboardEntry(
    rank = rank,
    userId = userId,
    name = "$firstName $lastName".trim(),
    avatarUrl = avatarUrl?.takeIf(String::isNotBlank),
    emoji = statusEmojiOf(emojiId),
    badges = badges.toUserBadges(),
    absences = absencesCount,
)

private fun LeaderboardSeasonDto.toDomain() = LeaderboardSeason(
    key = key,
    title = title,
    startsOn = startsOn.toLocalDateOrNull(),
    endsOn = endsOn.toLocalDateOrNull(),
    isCurrent = isCurrent,
    isClosed = isClosed,
)

private fun String.toLocalDateOrNull(): LocalDate? = try {
    LocalDate.parse(this)
} catch (_: DateTimeParseException) {
    null
}

@Module
@InstallIn(SingletonComponent::class)
object LeaderboardDataModule {
    @Provides
    @Singleton
    fun provideLeaderboardApi(@SessionClient retrofit: Retrofit): LeaderboardApi =
        retrofit.create(LeaderboardApi::class.java)

    @Provides
    @Singleton
    fun provideLeaderboardRemoteDataSource(
        mock: dagger.Lazy<MockLeaderboardRemoteDataSource>,
        real: dagger.Lazy<RetrofitLeaderboardRemoteDataSource>,
    ): LeaderboardRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
