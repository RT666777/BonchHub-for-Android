package org.bonchhub.community.feature.diary.data

import retrofit2.http.GET
import retrofit2.http.Path
import javax.inject.Inject
import javax.inject.Singleton

interface LeaderboardApi {
    @GET("leaderboard/absences")
    suspend fun leaderboard(): LeaderboardDto

    @GET("leaderboard/seasons")
    suspend fun seasons(): LeaderboardSeasonsDto

    @GET("leaderboard/seasons/{seasonKey}")
    suspend fun season(@Path("seasonKey") seasonKey: String): LeaderboardDto
}

@Singleton
class RetrofitLeaderboardRemoteDataSource @Inject constructor(
    private val api: LeaderboardApi,
) : LeaderboardRemoteDataSource {
    override suspend fun fetchLeaderboard(): LeaderboardDto = api.leaderboard()

    override suspend fun fetchSeason(seasonKey: String): LeaderboardDto = api.season(seasonKey)

    override suspend fun fetchSeasons(): LeaderboardSeasonsDto = api.seasons()
}
