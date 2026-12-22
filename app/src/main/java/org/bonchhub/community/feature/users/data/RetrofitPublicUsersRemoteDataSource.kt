package org.bonchhub.community.feature.users.data

import org.bonchhub.community.core.network.ApiException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST
import javax.inject.Inject
import javax.inject.Singleton

interface PublicUsersApi {
    @POST("get_public_users")
    suspend fun list(@Body request: PublicUsersRequest): PublicUsersPageDto

    @POST("get_public_user")
    suspend fun profile(@Body request: PublicUserRequest): PublicUserDto
}

@Serializable
data class PublicUsersRequest(
    val page: Int,
    @SerialName("page_size") val pageSize: Int,
    val query: String? = null,
)

@Serializable
data class PublicUserRequest(val userId: String)

@Singleton
class RetrofitPublicUsersRemoteDataSource @Inject constructor(
    private val api: PublicUsersApi,
) : PublicUsersRemoteDataSource {
    override suspend fun fetchPage(page: Int, pageSize: Int, query: String?): PublicUsersPageDto =
        api.list(PublicUsersRequest(page = page, pageSize = pageSize, query = query))

    override suspend fun fetchProfile(userId: String): PublicUserDto? = try {
        api.profile(PublicUserRequest(userId))
    } catch (error: ApiException) {
        if (error.statusCode == HTTP_NOT_FOUND) null else throw error
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
