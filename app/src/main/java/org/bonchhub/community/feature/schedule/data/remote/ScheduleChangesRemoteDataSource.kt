package org.bonchhub.community.feature.schedule.data.remote

interface ScheduleChangesRemoteDataSource {
    suspend fun fetchChanges(groupId: String): ScheduleChangesDto
}
