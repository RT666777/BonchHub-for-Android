package org.bonchhub.community.feature.schedule.data.remote

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RetrofitScheduleChangesRemoteDataSource @Inject constructor(
    private val api: ScheduleChangesApi,
) : ScheduleChangesRemoteDataSource {
    override suspend fun fetchChanges(groupId: String): ScheduleChangesDto {
        val numericGroupId = requireNotNull(groupId.toIntOrNull()) {
            "Group id must be numeric to be asked for over the network, was \"$groupId\""
        }

        return ScheduleChangesDto(
            changes = api.scheduleChanges(ScheduleChangesRequest(group = numericGroupId)),
        )
    }
}
