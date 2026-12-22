package org.bonchhub.community.core.appentry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

interface AppPresenceApi {
    @POST("app_presence")
    suspend fun report(@Body request: AppPresenceRequest): AppPresenceResponse
}

@Serializable
data class AppPresenceRequest(
    @SerialName("installationId") val installationId: String,
    val state: String,
)

@Serializable
data class AppPresenceResponse(
    val onlineDevices: Int = 0,
    val heartbeatIntervalSeconds: Int = 0,
)
