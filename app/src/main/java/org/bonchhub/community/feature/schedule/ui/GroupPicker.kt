package org.bonchhub.community.feature.schedule.ui

import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import org.bonchhub.community.feature.schedule.domain.model.Faculty
import org.bonchhub.community.feature.schedule.domain.model.StudyGroup

const val VISIBLE_RECENT_GROUPS = 3

fun groupPickerState(
    faculties: List<Faculty>,
    favoriteGroups: List<StudyGroup>,
    recentGroups: List<StudyGroup>,
    selectedGroupId: String?,
    query: String,
): GroupPickerUiState {
    val search = SearchQuery.of(query)
    val favoriteIds = favoriteGroups.mapTo(LinkedHashSet()) { it.id }
    val isSearching = !search.isEmpty
    return GroupPickerUiState(
        query = query,
        faculties = if (!isSearching) {
            faculties
        } else {
            val found = faculties
                .flatMapIndexed { index, faculty -> faculty.groups.map { index to it } }
                .filterBySearch(search, ranked = true) { (_, group) -> listOf(group.name) }
                .groupBy({ it.first }, { it.second })
            faculties.mapIndexedNotNull { index, faculty ->
                found[index]?.let { faculty.copy(groups = it) }
            }
        },
        favoriteGroups = if (isSearching) emptyList() else favoriteGroups.distinctBy { it.id },
        recentGroups = if (isSearching) {
            emptyList()
        } else {
            recentGroups
                .distinctBy { it.id }
                .filterNot { it.id in favoriteIds }
                .take(VISIBLE_RECENT_GROUPS)
        },
        favoriteIds = favoriteIds,
        selectedGroupId = selectedGroupId,
        isLoading = faculties.isEmpty() && !isSearching,
    )
}
