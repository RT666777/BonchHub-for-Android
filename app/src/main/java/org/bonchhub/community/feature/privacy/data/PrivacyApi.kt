package org.bonchhub.community.feature.privacy.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import javax.inject.Inject
import javax.inject.Singleton

interface PrivacyApi {
    @GET("auth/me")
    suspend fun settings(): PrivacySettingsDto

    @POST("update_public_status")
    suspend fun updatePublicStatus(@Body request: UpdatePublicStatusRequest): PublicStatusDto

    @POST("update_leaderboard_setting")
    suspend fun updateLeaderboardSetting(@Body request: UpdateLeaderboardSettingRequest)
}

@Serializable
data class PrivacySettingsDto(
    @SerialName("is_public") val isPublic: Boolean? = null,
    @SerialName("show_in_leaderboards") val showInLeaderboards: Boolean? = null,
)

@Serializable
data class UpdatePublicStatusRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("is_public") val isPublic: Boolean,
)

@Serializable
data class PublicStatusDto(
    @SerialName("released_username") val releasedUsername: String? = null,
)

@Serializable
data class UpdateLeaderboardSettingRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("show_in_leaderboards") val showInLeaderboards: Boolean,
)

interface PrivacyRemoteDataSource {
    suspend fun fetchSettings(): PrivacySettingsDto

    suspend fun updateProfileVisibility(userId: String, isPublic: Boolean): String?

    suspend fun updateLeaderboardVisibility(userId: String, isListed: Boolean)
}

@Singleton
class RetrofitPrivacyRemoteDataSource @Inject constructor(
    private val api: PrivacyApi,
) : PrivacyRemoteDataSource {
    override suspend fun fetchSettings(): PrivacySettingsDto = api.settings()

    override suspend fun updateProfileVisibility(userId: String, isPublic: Boolean): String? =
        api.updatePublicStatus(UpdatePublicStatusRequest(userId = userId, isPublic = isPublic))
            .releasedUsername
            ?.takeIf { it.isNotBlank() }

    override suspend fun updateLeaderboardVisibility(userId: String, isListed: Boolean) =
        api.updateLeaderboardSetting(
            UpdateLeaderboardSettingRequest(userId = userId, showInLeaderboards = isListed),
        )
}
