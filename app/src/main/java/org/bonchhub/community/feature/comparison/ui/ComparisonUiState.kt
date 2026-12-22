package org.bonchhub.community.feature.comparison.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.time.startOfStudyWeek
import org.bonchhub.community.feature.comparison.domain.COMPARISON_GROUP_LIMIT
import org.bonchhub.community.feature.comparison.domain.ComparedGroupDay
import org.bonchhub.community.feature.comparison.domain.ComparedPair
import org.bonchhub.community.feature.comparison.domain.ComparisonDaySlots
import org.bonchhub.community.feature.comparison.domain.ComparisonDaySummary
import org.bonchhub.community.feature.comparison.domain.ConcurrentGroup
import org.bonchhub.community.feature.comparison.domain.GroupDay
import org.bonchhub.community.feature.comparison.domain.comparisonDaySlots
import org.bonchhub.community.feature.comparison.domain.comparisonDaySummary
import org.bonchhub.community.feature.comparison.domain.concurrentWith
import org.bonchhub.community.feature.comparison.domain.toComparedPair
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup
import java.time.LocalDate

@Immutable
data class ComparedGroup(
    val id: String,
    val name: String,
    val colorIndex: Int,
    val isHidden: Boolean,
    val hasFailed: Boolean,
)

@Immutable
data class ComparedGroupCache(
    val days: Map<LocalDate, List<ComparedPair>>,
    val syncedWeeks: Set<LocalDate>,
)

@Immutable
data class ComparisonUiState(
    val ownGroup: StudyGroup? = null,
    val groups: List<ComparedGroup> = emptyList(),
    val caches: Map<String, ComparedGroupCache> = emptyMap(),
    val failed: Set<GroupWeek> = emptySet(),
) {
    val isActive: Boolean get() = ownGroup != null && groups.isNotEmpty()

    val visibleGroups: List<ComparedGroup> get() = groups.filterNot { it.isHidden }

    val isFull: Boolean get() = groups.size >= COMPARISON_GROUP_LIMIT

    val failedGroups: List<ComparedGroup> get() = groups.filter { it.hasFailed }

    fun group(id: String): ComparedGroup? = groups.firstOrNull { it.id == id }

    fun dayFor(date: LocalDate): List<ComparedGroupDay>? {
        if (ownGroup == null) return null
        val visible = visibleGroups
        if (visible.isEmpty()) return null
        val week = date.startOfStudyWeek()
        return visible.map { group ->
            val cache = caches[group.id]
            val day = when {
                cache != null && week in cache.syncedWeeks -> GroupDay.Loaded(cache.days[date].orEmpty())
                GroupWeek(group.id, week) in failed -> GroupDay.Failed
                else -> GroupDay.Loading
            }
            ComparedGroupDay(group.id, group.name, day)
        }
    }

    fun slotsFor(date: LocalDate, ownLessons: List<Lesson>): ComparisonDaySlots? {
        val own = ownGroup ?: return null
        val groups = dayFor(date) ?: return null
        return comparisonDaySlots(own.id, ownLessons.map { it.toComparedPair() }, groups)
    }

    fun summaryFor(date: LocalDate, ownLessons: List<Lesson>): ComparisonDaySummary? {
        val own = ownGroup ?: return null
        val groups = dayFor(date) ?: return null
        return comparisonDaySummary(own.id, ownLessons.map { it.toComparedPair() }, groups)
    }

    fun concurrentFor(lesson: Lesson): List<ConcurrentGroup>? {
        val own = lesson.toComparedPair()
        if (own.span == null) return null
        val groups = dayFor(lesson.date) ?: return null
        return groups.map { concurrentWith(it, own) }
    }
}
