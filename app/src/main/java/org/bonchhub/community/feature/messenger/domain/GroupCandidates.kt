package org.bonchhub.community.feature.messenger.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch

@Immutable
data class GroupCandidate(
    val userId: String,
    val name: String,
    val avatarUrl: String?,
    val subtitle: String?,
    val username: String? = null,
) {
    val shortName: String get() = shortNameOf(name)
}

enum class CandidateSource { FRIENDS, RECENTS, LOCAL_MATCHES, DIRECTORY }

@Immutable
data class CandidateSection(val source: CandidateSource, val people: List<GroupCandidate>)

fun candidateSections(
    query: String,
    friends: List<GroupCandidate>,
    recents: List<GroupCandidate>,
    directory: List<GroupCandidate>,
): List<CandidateSection> {
    val search = SearchQuery.of(query)
    if (search.isEmpty) {
        val friendIds = friends.mapTo(HashSet()) { it.userId }
        return listOfNotNull(
            friends.takeIf { it.isNotEmpty() }?.let { CandidateSection(CandidateSource.FRIENDS, it) },
            recents.filter { it.userId !in friendIds }
                .takeIf { it.isNotEmpty() }
                ?.let { CandidateSection(CandidateSource.RECENTS, it) },
        )
    }
    val seen = HashSet<String>()
    val local = (friends + recents)
        .filterBySearch(search) { listOf(it.name, it.username) }
        .filter { seen.add(it.userId) }
    val global = directory.filter { seen.add(it.userId) }
    return listOfNotNull(
        local.takeIf { it.isNotEmpty() }?.let { CandidateSection(CandidateSource.LOCAL_MATCHES, it) },
        global.takeIf { it.isNotEmpty() }?.let { CandidateSection(CandidateSource.DIRECTORY, it) },
    )
}

fun List<GroupCandidate>.toggled(candidate: GroupCandidate, existingMemberIds: Set<String>): List<GroupCandidate> =
    when {
        candidate.userId in existingMemberIds -> this
        any { it.userId == candidate.userId } -> filterNot { it.userId == candidate.userId }
        else -> this + candidate
    }
