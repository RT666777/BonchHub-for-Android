package org.bonchhub.community.feature.dating.data

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface DatingApi {
    @GET("dating/me")
    suspend fun me(): DatingOwnEnvelopeDto

    @PUT("dating/me")
    suspend fun save(@Body body: DatingProfileRequest): DatingOwnEnvelopeDto

    @PUT("dating/me/paused")
    suspend fun setPaused(@Body body: DatingPausedRequest): DatingOwnEnvelopeDto

    @DELETE("dating/me")
    suspend fun deleteProfile()

    @Multipart
    @POST("dating/photos")
    suspend fun uploadPhoto(@Part file: MultipartBody.Part): DatingPhotoDto

    @GET("dating/deck")
    suspend fun deck(
        @Query("mode") mode: String?,
        @Query("ageMin") ageMin: Int,
        @Query("ageMax") ageMax: Int,
        @Query("verifiedOnly") verifiedOnly: String?,
        @Query("courses") courses: String?,
        @Query("cursor") cursor: String?,
    ): DatingDeckDto

    @POST("dating/likes")
    suspend fun like(@Body body: DatingLikeRequest): DatingLikeResultDto

    @POST("dating/skips")
    suspend fun skip(@Body body: DatingSkipRequest)

    @DELETE("dating/skips/{userId}")
    suspend fun undoSkip(@Path("userId") userId: String)

    @DELETE("dating/skips")
    suspend fun resetSkipped()

    @GET("dating/likes/incoming")
    suspend fun incomingLikes(@Query("cursor") cursor: String?): DatingIncomingPageDto

    @POST("dating/likes/incoming/seen")
    suspend fun markLikesSeen(@Body body: DatingSeenRequest)

    @DELETE("dating/likes/incoming/{id}")
    suspend fun dismissLike(@Path("id") id: String)

    @GET("dating/matches")
    suspend fun matches(): DatingMatchesDto

    @GET("dating/likes/sent")
    suspend fun sentLikes(): DatingSentLikesDto

    @DELETE("dating/likes/sent/{userId}")
    suspend fun withdrawLike(@Path("userId") userId: String)

    @PUT("dating/blocks/{userId}")
    suspend fun block(@Path("userId") userId: String)

    @DELETE("dating/blocks/{userId}")
    suspend fun unblock(@Path("userId") userId: String)

    @GET("dating/blocks")
    suspend fun blocked(): DatingBlockedDto
}
