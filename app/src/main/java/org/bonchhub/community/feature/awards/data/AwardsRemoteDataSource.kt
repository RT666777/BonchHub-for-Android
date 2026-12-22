package org.bonchhub.community.feature.awards.data

import org.bonchhub.community.core.network.ApiException
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path
import javax.inject.Inject
import javax.inject.Singleton

interface AwardsApi {
    @GET("awards/me")
    suspend fun own(): AwardsProfileDto

    @GET("awards/users/{userId}")
    suspend fun user(@Path("userId") userId: String): AwardsProfileDto

    @PUT("awards/me/{userAwardId}/pinned")
    suspend fun setPinned(
        @Path("userAwardId") userAwardId: Int,
        @Body request: AwardPinnedRequest,
    ): AwardOwnerChangeDto

    @PUT("awards/me/{userAwardId}/hidden")
    suspend fun setHidden(
        @Path("userAwardId") userAwardId: Int,
        @Body request: AwardHiddenRequest,
    ): AwardOwnerChangeDto

    @PUT("awards/me/card-stickers")
    suspend fun setCardStickers(@Body request: AwardCardStickersRequest): AwardsProfileDto
}

interface AwardsRemoteDataSource {
    suspend fun fetchOwn(): AwardsProfileDto

    suspend fun fetchUser(userId: String): AwardsProfileDto?

    suspend fun setPinned(userAwardId: Int, pinned: Boolean): AwardOwnerChangeDto

    suspend fun setHidden(userAwardId: Int, hidden: Boolean): AwardOwnerChangeDto

    suspend fun setCardStickers(request: AwardCardStickersRequest): AwardsProfileDto
}

@Singleton
class RetrofitAwardsRemoteDataSource @Inject constructor(
    private val api: AwardsApi,
) : AwardsRemoteDataSource {
    override suspend fun fetchOwn(): AwardsProfileDto = api.own()

    override suspend fun fetchUser(userId: String): AwardsProfileDto? = try {
        api.user(userId)
    } catch (error: ApiException) {
        if (error.statusCode == HTTP_NOT_FOUND) null else throw error
    }

    override suspend fun setPinned(userAwardId: Int, pinned: Boolean) =
        api.setPinned(userAwardId, AwardPinnedRequest(pinned))

    override suspend fun setHidden(userAwardId: Int, hidden: Boolean) =
        api.setHidden(userAwardId, AwardHiddenRequest(hidden))

    override suspend fun setCardStickers(request: AwardCardStickersRequest) = api.setCardStickers(request)

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
