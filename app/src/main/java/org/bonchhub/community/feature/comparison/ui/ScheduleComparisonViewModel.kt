package org.bonchhub.community.feature.comparison.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.comparison.domain.toComparedPair
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes

private val COMPARED_WEEK_FRESHNESS = 15.minutes

@HiltViewModel
class ScheduleComparisonViewModel @Inject constructor(
    private val schedule: ScheduleRepository,
    private val preferences: UserPreferencesRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val shownWeek = MutableStateFlow<LocalDate?>(null)

    private val inFlight = MutableStateFlow(emptySet<GroupWeek>())
    private val failed = MutableStateFlow(emptySet<GroupWeek>())

    private val comparedIds: Flow<List<String>> =
        preferences.comparedGroups.map { groups -> groups.map { it.id } }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val caches: Flow<Map<String, ComparedGroupCache>> =
        combine(comparedIds, shownWeek.filterNotNull(), ::Pair)
            .distinctUntilChanged()
            .flatMapLatest { (ids, week) ->
                if (ids.isEmpty()) return@flatMapLatest flowOf(emptyMap())
                val from = week.minusWeeks(1)
                val to = week.plusWeeks(1).plusDays((STUDY_DAYS_PER_WEEK - 1).toLong())
                combine(
                    ids.map { id ->
                        combine(
                            schedule.observeLessons(id, from, to),
                            schedule.observeWeekFreshness(id),
                        ) { lessons, freshness ->
                            id to ComparedGroupCache(
                                days = lessons.groupBy({ it.date }, { it.toComparedPair() }),
                                syncedWeeks = freshness.keys,
                            )
                        }
                    },
                ) { it.toMap() }
            }

    val uiState: StateFlow<ComparisonUiState> = combine(
        preferences.selectedGroup,
        preferences.comparedGroups,
        preferences.hiddenComparedGroupIds,
        caches,
        combine(shownWeek, failed, ::Pair),
    ) { own, compared, hidden, caches, (week, failed) ->
        ComparisonUiState(
            ownGroup = own,
            groups = compared.mapIndexed { index, group ->
                ComparedGroup(
                    id = group.id,
                    name = group.name,
                    colorIndex = index,
                    isHidden = group.id in hidden,
                    hasFailed = week != null &&
                        GroupWeek(group.id, week) in failed &&
                        week !in caches[group.id]?.syncedWeeks.orEmpty(),
                )
            },
            caches = caches,
            failed = failed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ComparisonUiState(),
    )

    init {
        viewModelScope.launch {
            combine(comparedIds, shownWeek.filterNotNull(), ::Pair)
                .distinctUntilChanged()
                .collect { (ids, week) -> ids.forEach { refresh(it, week, force = false) } }
        }
    }

    fun onDateShown(date: LocalDate) {
        shownWeek.value = date.startOfStudyWeek()
    }

    fun onScreenResumed() = refreshShown(force = false)

    fun onRefresh() = refreshShown(force = true)

    fun onRetryFailed() {
        val week = shownWeek.value ?: return
        val retried = failed.value.filter { it.weekStart == week }
        failed.update { it - retried.toSet() }
        retried.forEach { refresh(it.groupId, week, force = true) }
    }

    fun onAddGroup(group: StudyGroup) {
        viewModelScope.launch { preferences.addComparedGroup(group) }
    }

    fun onRemoveGroup(groupId: String) {
        viewModelScope.launch { preferences.removeComparedGroup(groupId) }
    }

    fun onToggleGroup(group: StudyGroup) {
        viewModelScope.launch {
            if (preferences.comparedGroups.first().any { it.id == group.id }) {
                preferences.removeComparedGroup(group.id)
            } else {
                preferences.addComparedGroup(group)
            }
        }
    }

    fun onToggleHidden(groupId: String) {
        viewModelScope.launch { preferences.toggleComparedGroupHidden(groupId) }
    }

    fun onEndComparison() {
        viewModelScope.launch { preferences.clearComparedGroups() }
    }

    private fun refreshShown(force: Boolean) {
        val week = shownWeek.value ?: return
        viewModelScope.launch {
            preferences.comparedGroups.first().forEach { refresh(it.id, week, force) }
        }
    }

    private fun refresh(groupId: String, weekStart: LocalDate, force: Boolean) {
        val key = GroupWeek(groupId, weekStart)
        if (key in inFlight.value) return
        inFlight.update { it + key }
        viewModelScope.launch {
            try {
                val fetchedAt = schedule.observeWeekFreshness(groupId).first()[weekStart]
                val isFresh = fetchedAt != null &&
                    fetchedAt.isAfter(clock.instant().minusSeconds(COMPARED_WEEK_FRESHNESS.inWholeSeconds))
                if (force || !isFresh) {
                    schedule.refreshWeek(groupId, weekStart)
                    failed.update { it - key }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                failed.update { it + key }
            } finally {
                inFlight.update { it - key }
            }
        }
    }
}

data class GroupWeek(val groupId: String, val weekStart: LocalDate)
