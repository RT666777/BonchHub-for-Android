package org.bonchhub.community.feature.studyplan.data

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.schedule.domain.AssessmentForms
import org.bonchhub.community.feature.studyplan.domain.gradedCreditSubjects
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class StudyPlanAssessmentForms @Inject constructor(
    accounts: AccountRepository,
    private val plans: StudyPlanRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AssessmentForms {
    private val userId: Flow<String?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()

    private val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun gradedCredits(groupId: String): Flow<Set<String>> =
        userId.flatMapLatest { user ->
            if (user == null) {
                flowOf(emptySet())
            } else {
                plans.section.observe(user)
                    .onStart { refreshOnce(user) }
                    .map { plan -> if (plan?.groupId == groupId) plan.gradedCreditSubjects() else emptySet() }
            }
        }.distinctUntilChanged()

    private fun refreshOnce(user: String) {
        if (!asked.add(user)) return
        scope.launch {
            try {
                if (!plans.section.isFresh(user)) plans.section.refresh(user)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class StudyPlanAssessmentFormsModule {
    @Binds
    abstract fun bindAssessmentForms(impl: StudyPlanAssessmentForms): AssessmentForms
}
