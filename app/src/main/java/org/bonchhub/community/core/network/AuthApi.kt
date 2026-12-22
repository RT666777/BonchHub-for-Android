package org.bonchhub.community.core.network

import org.bonchhub.community.core.media.UserBadgeDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface AuthApi {
    @POST("auth/lk/login")
    suspend fun signIn(@Body request: LkLoginRequest): AuthSessionDto

    @POST("auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): AuthSessionDto
}

interface AccountApi {
    @GET("auth/me")
    suspend fun profile(): UserProfileDto

    @POST("auth/logout")
    suspend fun signOut(@Body request: SignOutRequest)

    @POST("set_user_group")
    suspend fun setGroup(@Body request: SetGroupRequest)

    @POST("update_profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): UserProfileDto

    @Multipart
    @POST("upload_avatar")
    suspend fun uploadAvatar(
        @Part("user_id") userId: RequestBody,
        @Part file: MultipartBody.Part,
    ): AvatarUploadDto

    @POST("delete_avatar")
    suspend fun deleteAvatar(@Body request: DeleteAvatarRequest)
}

@Serializable
data class DeleteAvatarRequest(@SerialName("user_id") val userId: String)

@Serializable
data class LkLoginRequest(
    val login: String,
    val password: String,
    @SerialName("device_label") val deviceLabel: String? = null,
    val platform: String,
)

@Serializable
data class RefreshRequest(
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("device_token") val deviceToken: String? = null,
)

@Serializable
data class SignOutRequest(
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("device_token") val deviceToken: String? = null,
)

@Serializable
data class SetGroupRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("group_id") val groupId: Int,
)

@Serializable
data class AuthSessionDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("user_id") val userId: String,
    @SerialName("expires_in") val expiresIn: Long? = null,
)

@Serializable
data class UpdateProfileRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    val status: String? = null,
    val description: String? = null,
)

@Serializable
data class AvatarUploadDto(
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class UserProfileDto(
    @SerialName("userId") val userId: String,
    @SerialName("firstName") val firstName: String? = null,
    @SerialName("lastName") val lastName: String? = null,
    val email: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val description: String? = null,
    val status: String? = null,
    val username: String? = null,
    @SerialName("emoji_id") val emojiId: String? = null,
    val roles: List<AccountRoleDto>? = null,
    val badges: List<UserBadgeDto>? = null,
)

@Serializable
data class AccountRoleDto(
    val id: String = "",
    val name: String? = null,
    val emoji: String? = null,
)
