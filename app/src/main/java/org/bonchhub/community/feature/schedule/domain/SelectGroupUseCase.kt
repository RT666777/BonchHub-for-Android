package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import javax.inject.Inject
import javax.inject.Singleton

fun interface GroupSync {
    suspend fun push(groupId: String)
}

@Singleton
class SelectGroupUseCase @Inject constructor(
    private val userPreferences: UserPreferencesRepository,
    private val groupSync: GroupSync,
) {
    suspend operator fun invoke(group: StudyGroup) {
        userPreferences.selectGroup(group)
        groupSync.push(group.id)
    }
}
