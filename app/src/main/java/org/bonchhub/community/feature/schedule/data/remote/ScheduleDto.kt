package org.bonchhub.community.feature.schedule.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PairDto(
    @SerialName("pair_number") val pairNumber: String,
    @SerialName("time_start") val timeStart: String,
    @SerialName("time_end") val timeEnd: String,
    val subject: String,
    val teacher: String,
    val room: String,
    val type: String,
)

@Serializable
data class ScheduleDayDto(
    val date: String,
    val pairs: List<PairDto>,
)

@Serializable
data class GroupDto(
    @SerialName("group_id") val id: String,
    @SerialName("group_name") val name: String,
)

@Serializable
data class FacultyDto(
    @SerialName("faculty_name") val name: String,
    val groups: List<GroupDto>,
)
