package org.bonchhub.community.feature.username.data

import org.bonchhub.community.core.network.UserProfileDto
import org.bonchhub.community.feature.users.data.PublicUserDto
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.POST
import retrofit2.http.PUT

interface UsernameApi {
    @POST("username/check")
    suspend fun check(@Body request: UsernameRequest): UsernameAvailabilityDto

    @PUT("me/username")
    suspend fun set(@Body request: UsernameRequest): UserProfileDto

    @DELETE("me/username")
    suspend fun clear(): UserProfileDto

    @POST("resolve_username")
    suspend fun resolve(@Body request: UsernameRequest): PublicUserDto
}

@Serializable
data class UsernameRequest(val username: String)

@Serializable
data class UsernameAvailabilityDto(
    val status: String? = null,
    val username: String? = null,
    val message: String? = null,
)
