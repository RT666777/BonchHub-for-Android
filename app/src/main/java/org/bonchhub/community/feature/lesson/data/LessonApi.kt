package org.bonchhub.community.feature.lesson.data

import org.bonchhub.community.core.network.CabinetRequest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

interface LessonApi {
    @POST("get_available_attendance")
    suspend fun availableAttendance(@Body request: CabinetRequest): AvailableAttendanceDto

    @POST("mark_attendance_manual")
    suspend fun markAttendance(@Body request: MarkAttendanceRequest): MarkAttendanceResponse

    @POST("get_attendance_marks_week")
    suspend fun attendanceMarks(@Body request: AttendanceMarksRequest): AttendanceMarksDto

    @GET("rooms/{room_name}/photos")
    suspend fun roomPhotos(@Path("room_name") roomName: String): List<RoomPhotoDto>

    @Multipart
    @POST("rooms/photos/suggest")
    suspend fun suggestRoomPhoto(
        @Part("user_id") userId: RequestBody,
        @Part("room_name") roomName: RequestBody,
        @Part file: MultipartBody.Part,
    )
}

@Serializable
data class AvailableAttendanceDto(
    val lessons: List<AvailableLessonDto> = emptyList(),
)

@Serializable
data class AvailableLessonDto(
    @SerialName("rasp_id") val raspId: String = "",
    @SerialName("week_id") val weekId: String = "",
    val subject: String = "",
    val time: String = "",
    val type: String? = null,
)

@Serializable
data class MarkAttendanceRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("rasp_id") val raspId: String,
    @SerialName("week_id") val weekId: String,
    val subject: String? = null,
    val time: String? = null,
)

@Serializable
data class MarkAttendanceResponse(
    val success: Boolean = false,
    val message: String = "",
    val time: String? = null,
)

@Serializable
data class AttendanceMarksRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("week_start") val weekStart: String,
)

@Serializable
data class AttendanceMarksDto(
    @SerialName("week_start") val weekStart: String = "",
    val marks: List<AttendanceMarkDto> = emptyList(),
)

@Serializable
data class AttendanceMarkDto(
    @SerialName("rasp_id") val raspId: String = "",
    @SerialName("week_id") val weekId: String = "",
    val subject: String? = null,
    @SerialName("lesson_time") val lessonTime: String? = null,
    @SerialName("lesson_date") val lessonDate: String? = null,
    @SerialName("mark_type") val markType: String = "",
    @SerialName("marked_at") val markedAt: String? = null,
)

@Serializable
data class RoomPhotoDto(
    val id: Int = 0,
    @SerialName("room_name") val roomName: String = "",
    @SerialName("photo_url") val photoUrl: String = "",
    val status: String = "",
)

@Serializable
data class RoomPhotosDto(val photos: List<RoomPhotoDto> = emptyList())
