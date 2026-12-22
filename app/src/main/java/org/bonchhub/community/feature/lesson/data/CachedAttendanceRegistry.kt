package org.bonchhub.community.feature.lesson.data

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.feature.lesson.domain.AttendanceRegister
import org.bonchhub.community.feature.lesson.domain.AttendanceRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class CachedAttendanceRegistry @Inject constructor(
    private val accounts: AccountRepository,
    private val attendance: AttendanceRepository,
) : AttendanceRegistry {
    private val userId: Flow<String?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()

    override fun observe(weeks: List<LocalDate>): Flow<AttendanceRegister> =
        userId.flatMapLatest { user ->
            if (user == null || weeks.isEmpty()) {
                flowOf(AttendanceRegister.SignedOut)
            } else {
                combine(
                    attendance.availableSection.observe(user),
                    combine(weeks.map { attendance.marksSection(it).observe(user) }) { it.toList() },
                ) { available, weekly ->
                    AttendanceRegister(
                        available = available,
                        marks = weekly.filterNotNull().flatten(),
                    )
                }
            }
        }

    override suspend fun refresh(weekStart: LocalDate, includeOpenButton: Boolean, force: Boolean) {
        val user = userId.first() ?: return

        val marks = attendance.marksSection(weekStart)
        if (force || !marks.isFresh(user)) marks.refresh(user)

        if (!includeOpenButton) return
        val available = attendance.availableSection
        if (force || !available.isFresh(user)) available.refresh(user)
    }
}
