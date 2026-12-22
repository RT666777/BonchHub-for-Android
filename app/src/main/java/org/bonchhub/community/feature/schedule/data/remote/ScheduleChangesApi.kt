package org.bonchhub.community.feature.schedule.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

interface ScheduleChangesApi {
    @POST("get_schedule_changes")
    suspend fun scheduleChanges(
        @Body request: ScheduleChangesRequest,
    ): List<ScheduleChangeResponse>
}

@Serializable
data class ScheduleChangesRequest(val group: Int)

@Serializable
data class ScheduleChangeResponse(
    @SerialName("week_date") val weekDate: String = "",
    @SerialName("day_index") val dayIndex: Int = 0,
    @SerialName("change_type") val changeType: String = "",
    @SerialName("pair_number") val pairNumber: String = "",
    @SerialName("time_start") val timeStart: String = "",
    @SerialName("time_end") val timeEnd: String = "",
    @SerialName("old_subject") val oldSubject: String? = null,
    @SerialName("old_teacher") val oldTeacher: String? = null,
    @SerialName("old_room") val oldRoom: String? = null,
    @SerialName("old_type") val oldType: String? = null,
    @SerialName("new_subject") val newSubject: String? = null,
    @SerialName("new_teacher") val newTeacher: String? = null,
    @SerialName("new_room") val newRoom: String? = null,
    @SerialName("new_type") val newType: String? = null,
    @SerialName("detected_at") val detectedAt: String = "",
)

@Serializable
data class ScheduleChangesDto(val changes: List<ScheduleChangeResponse> = emptyList())
