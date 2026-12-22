package org.bonchhub.community.feature.identitylink.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import javax.inject.Inject
import javax.inject.Singleton

interface IdentityLinkApi {
    @GET("identity/link/requests/{code}")
    suspend fun request(@Path("code") code: String): IdentityLinkRequestDto

    @POST("identity/link/requests/{code}/approve")
    suspend fun approve(@Path("code") code: String): IdentityLinkRequestDto

    @POST("identity/link/requests/{code}/decline")
    suspend fun decline(@Path("code") code: String)
}

@Serializable
data class IdentityLinkRequestDto(
    @SerialName("client_title") val clientTitle: String,
    @SerialName("scope_summary") val scopeSummary: String,
    @SerialName("subject_label") val subjectLabel: String? = null,
    @SerialName("return_url") val returnUrl: String? = null,
    val student: IdentityLinkStudentDto = IdentityLinkStudentDto(),
    @SerialName("is_relink") val isRelink: Boolean = false,
)

@Serializable
data class IdentityLinkStudentDto(
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("group_name") val groupName: String? = null,
)

interface IdentityLinkRemoteDataSource {
    suspend fun request(code: String): IdentityLinkRequestDto

    suspend fun approve(code: String): IdentityLinkRequestDto

    suspend fun decline(code: String)
}

@Singleton
class RetrofitIdentityLinkRemoteDataSource @Inject constructor(
    private val api: IdentityLinkApi,
) : IdentityLinkRemoteDataSource {
    override suspend fun request(code: String): IdentityLinkRequestDto = api.request(code)

    override suspend fun approve(code: String): IdentityLinkRequestDto = api.approve(code)

    override suspend fun decline(code: String) = api.decline(code)
}
