package org.bonchhub.community.core.mock

import kotlinx.coroutines.flow.first
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.DEMO_LOGIN
import org.bonchhub.community.core.account.DEMO_PASSWORD
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.feature.onboarding.data.OnboardingStore
import org.bonchhub.community.feature.onboarding.domain.CurrentOnboardingRelease
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import javax.inject.Inject

class DemoFirstLaunch @Inject constructor(
    private val university: MockUniversitySource,
    private val preferences: UserPreferencesRepository,
    private val accounts: AccountRepository,
    private val onboarding: OnboardingStore,
) {
    suspend fun prepare() {
        if (!BuildConfig.USE_MOCK_DATA || preferences.selectedGroup.first() != null) return

        val catalog = university.catalog()
        val groupName = catalog.studentAcademicValues(catalog.demoStudent)["group"]
        val groups = catalog.faculties.flatMap { it.groups }
        val group = groups.firstOrNull { it.groupName == groupName } ?: groups.first()

        accounts.signIn(DEMO_LOGIN, DEMO_PASSWORD)
        onboarding.markCompleted(CurrentOnboardingRelease.key)
        preferences.selectGroup(StudyGroup(group.groupId, group.groupName))
    }
}
