package org.bonchhub.community.core.appentry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

interface AppEntryApi {
    @POST("app_entry")
    suspend fun register(@Body request: AppEntryRequest)
}

@Serializable
data class AppEntryRequest(
    @SerialName("installation_id") val installationId: String,
    @SerialName("user_id") val userId: String? = null,
    val platform: String,
    @SerialName("app_version") val appVersion: String,
)
