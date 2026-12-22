package org.bonchhub.community.feature.social.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.social.domain.SOCIAL_PAGE_LIMIT
import org.bonchhub.community.feature.social.domain.SOCIAL_PAGE_SIZE
import org.bonchhub.community.feature.social.domain.SOCIAL_SEARCH_CAP
import org.bonchhub.community.feature.social.domain.SocialPeoplePage
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.SocialRelation
import org.bonchhub.community.feature.social.domain.appendPeoplePage
import org.bonchhub.community.feature.social.domain.mergeReloadedPeople
import org.bonchhub.community.feature.social.domain.socialReloadLimit
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PeoplePhase { IDLE, LOADING, LOADED, FAILED }

private fun loadErrorOf(error: Exception): LoadError = when (error) {
    is WallException.Unavailable -> (error.cause as? Exception)?.toLoadError() ?: LoadError.UNKNOWN
    is WallException.SignInRequired -> LoadError.UNAUTHORIZED
    else -> error.toLoadError()
}

@Immutable
data class PeopleListState(
    val people: List<SocialPerson> = emptyList(),
    val phase: PeoplePhase = PeoplePhase.IDLE,
    val error: LoadError? = null,
    val hasMore: Boolean = false,
) {
    val isLoaded: Boolean get() = phase == PeoplePhase.LOADED
}

class SocialPeopleList(
    private val scope: CoroutineScope,
    private val fetch: suspend (offset: Int, limit: Int) -> SocialPeoplePage,
) {
    private val _state = MutableStateFlow(PeopleListState())
    val state: StateFlow<PeopleListState> = _state.asStateFlow()

    var retained: Set<String> = emptySet()

    private var nextOffset: Int? = null
    private var job: Job? = null
    private var generation = 0

    fun loadIfNeeded() {
        val phase = _state.value.phase
        if (phase == PeoplePhase.IDLE || phase == PeoplePhase.FAILED) reload()
    }

    fun reload(): Job {
        val current = ++generation
        job?.cancel()
        if (_state.value.people.isEmpty()) {
            _state.update { it.copy(phase = PeoplePhase.LOADING, error = null) }
        }
        val limit = socialReloadLimit(_state.value.people.size)
        return scope.launch {
            try {
                val page = fetch(0, limit)
                if (generation != current) return@launch
                _state.update {
                    PeopleListState(
                        people = mergeReloadedPeople(it.people, page.people, retained),
                        phase = PeoplePhase.LOADED,
                        hasMore = page.hasMore,
                    )
                }
                nextOffset = page.nextOffset
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (generation != current) return@launch
                _state.update {
                    when {
                        it.people.isNotEmpty() -> it.copy(phase = PeoplePhase.LOADED)
                        else -> it.copy(phase = PeoplePhase.FAILED, error = loadErrorOf(error))
                    }
                }
            }
        }.also { job = it }
    }

    fun loadMore() {
        if (!_state.value.hasMore || job?.isActive == true) return
        val offset = nextOffset ?: return
        val current = generation
        job = scope.launch {
            val page = pageOrNull(offset, SOCIAL_PAGE_SIZE) ?: return@launch
            if (generation == current) append(page)
        }
    }

    fun loadAll(cap: Int = SOCIAL_SEARCH_CAP) {
        if (!_state.value.hasMore || job?.isActive == true) return
        val current = generation
        job = scope.launch {
            while (_state.value.hasMore && _state.value.people.size < cap) {
                val offset = nextOffset ?: return@launch
                val page = pageOrNull(offset, SOCIAL_PAGE_LIMIT) ?: return@launch
                if (generation != current) return@launch
                append(page)
            }
        }
    }

    private suspend fun pageOrNull(offset: Int, limit: Int): SocialPeoplePage? =
        try {
            fetch(offset, limit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }

    private fun append(page: SocialPeoplePage) {
        _state.update { it.copy(people = appendPeoplePage(it.people, page.people), hasMore = page.hasMore) }
        nextOffset = page.nextOffset
    }

    fun update(userId: String, relation: SocialRelation) {
        _state.update { state ->
            if (state.people.none { it.userId == userId && it.relation != relation }) return@update state
            state.copy(people = state.people.map { if (it.userId == userId) it.copy(relation = relation) else it })
        }
    }

    fun remove(userId: String): Pair<SocialPerson, Int>? {
        val people = _state.value.people
        val index = people.indexOfFirst { it.userId == userId }
        if (index < 0) return null
        _state.update { it.copy(people = it.people.filterNot { person -> person.userId == userId }) }
        return people[index] to index
    }

    fun restore(person: SocialPerson, index: Int) {
        _state.update { state ->
            if (state.people.any { it.userId == person.userId }) return@update state
            state.copy(people = state.people.toMutableList().apply { add(index.coerceAtMost(size), person) })
        }
    }

    operator fun contains(userId: String): Boolean = _state.value.people.any { it.userId == userId }
}
