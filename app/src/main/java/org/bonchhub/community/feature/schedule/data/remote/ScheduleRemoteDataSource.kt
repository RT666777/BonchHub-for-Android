package org.bonchhub.community.feature.schedule.data.remote

import java.time.LocalDate

interface ScheduleRemoteDataSource {
    suspend fun fetchWeek(groupId: String, weekStart: LocalDate): List<ScheduleDayDto>

    suspend fun fetchFaculties(): List<FacultyDto>
}
