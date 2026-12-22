package org.bonchhub.community.feature.schedule.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface ScheduleApi {
    @POST("get_schedule")
    suspend fun schedule(@Body request: ScheduleWeekRequest): List<ScheduleDayResponse>

    @GET("get_faculty_groups")
    suspend fun facultyGroups(): List<FacultyGroupsResponse>

    @POST("get_exams")
    suspend fun exams(@Body request: AssessmentRequest): List<AssessmentResponse>

    @POST("get_session")
    suspend fun session(@Body request: AssessmentRequest): List<AssessmentResponse>
}

@Serializable
data class AssessmentRequest(val group: Int)

@Serializable
data class AssessmentResponse(
    val date: String? = null,
    @SerialName("pair_number") val pairNumber: String? = null,
    @SerialName("time_start") val timeStart: String? = null,
    @SerialName("time_end") val timeEnd: String? = null,
    val subject: String? = null,
    val teacher: String? = null,
    val room: String? = null,
    val type: String? = null,
)

@Serializable
data class ScheduleWeekRequest(
    val group: Int,
    val date: String,
)

@Serializable
data class ScheduleDayResponse(
    val day: Int = 0,
    @SerialName("day_name") val dayName: Int = 0,
    val pairs: List<PairResponse> = emptyList(),
)

@Serializable
data class PairResponse(
    @SerialName("pair_number") val pairNumber: String? = null,
    @SerialName("time_start") val timeStart: String? = null,
    @SerialName("time_end") val timeEnd: String? = null,
    val subject: String? = null,
    val teacher: String? = null,
    val room: String? = null,
    val type: String? = null,
)

@Serializable
data class FacultyGroupsResponse(
    @SerialName("faculty_name") val facultyName: String = "",
    val groups: List<GroupResponse> = emptyList(),
)

@Serializable
data class GroupResponse(
    @SerialName("group_name") val groupName: String = "",
    @SerialName("group_id") val groupId: Int = 0,
)
