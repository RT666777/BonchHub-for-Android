package org.bonchhub.community.core.video.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface VideoUploadApi {
    @POST("media/videos/uploads")
    suspend fun start(@Body request: StartVideoUploadRequest): VideoUploadStartDto

    @GET("media/videos/uploads/{uploadId}")
    suspend fun status(@Path("uploadId") uploadId: String): VideoUploadStatusDto

    @PUT("media/videos/uploads/{uploadId}")
    suspend fun sendPart(
        @Path("uploadId") uploadId: String,
        @Query("offset") offset: Long,
        @Body part: RequestBody,
    ): VideoUploadPartDto

    @POST("media/videos/uploads/{uploadId}/complete")
    suspend fun complete(@Path("uploadId") uploadId: String): VideoUploadCompleteDto

    @DELETE("media/videos/uploads/{uploadId}")
    suspend fun cancel(@Path("uploadId") uploadId: String)
}

enum class VideoUploadScope(val wireName: String) {
    FEED("feed"),
    MESSAGING("messaging"),

    SUGGESTION("suggestion"),
}

@Serializable
data class StartVideoUploadRequest(
    @SerialName("scope") val scope: String,
    @SerialName("sizeBytes") val sizeBytes: Long,
    @SerialName("sha256") val sha256: String,
)

@Serializable
data class VideoUploadStartDto(
    @SerialName("uploadId") val uploadId: String,
    @SerialName("videoId") val videoId: Long,
)

@Serializable
data class VideoUploadStatusDto(
    @SerialName("status") val status: String = "",
    @SerialName("receivedBytes") val receivedBytes: Long = 0,
    @SerialName("video") val video: VideoMediaDto? = null,
)

@Serializable
data class VideoUploadPartDto(@SerialName("receivedBytes") val receivedBytes: Long)

@Serializable
data class VideoUploadCompleteDto(@SerialName("video") val video: VideoMediaDto)

@Serializable
data class VideoMediaDto(
    @SerialName("id") val id: Long,
    @SerialName("width") val width: Int = 0,
    @SerialName("height") val height: Int = 0,
    @SerialName("durationMs") val durationMs: Long? = null,
    @SerialName("hasAudio") val hasAudio: Boolean? = null,
    @SerialName("sizeBytes") val sizeBytes: Long? = null,
    @SerialName("placeholder") val placeholder: String? = null,
    @SerialName("posterUrl") val posterUrl: String? = null,
    @SerialName("thumbnailUrl") val thumbnailUrl: String? = null,
    @SerialName("url") val url: String? = null,
)

data class VideoUploadState(
    val uploadId: String,
    val videoId: Long,
    val sizeBytes: Long,
    val sha256: String,
)
