package org.bonchhub.community.feature.cabinet.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.cabinet.data.CabinetServicesRepository
import org.bonchhub.community.feature.cabinet.domain.Electives
import org.bonchhub.community.feature.cabinet.domain.ElectivesStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ElectivesViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val repository: CabinetServicesRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val loaders = HashMap<String, ScreenLoader>()
    private val term = MutableStateFlow(DEFAULT_TERM)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: Flow<Electives?> = combine(
        accounts.account.map { it?.userId }.distinctUntilChanged(),
        term,
        ::Pair,
    ).flatMapLatest { (userId, term) ->
        if (userId == null) flowOf(null) else repository.electives(term).observe(userId).onStart { emit(null) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CabinetUiState<Electives>> = combine(
        content,
        term.flatMapLatest { loaderFor(it).status },
    ) { electives, status ->
        CabinetUiState(content = electives, status = status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CabinetUiState())

    val isDefaultTerm: StateFlow<Boolean> = term
        .map { it == DEFAULT_TERM }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    init {
        viewModelScope.launch {
            term.collect { loadIfNeeded(it) }
        }
    }

    fun statusOf(electives: Electives): ElectivesStatus = electives.statusAt(clock.now())

    fun onTermSelected(value: String) {
        term.value = value
    }

    fun onDefaultTermSelected() = onTermSelected(DEFAULT_TERM)

    fun onRefresh() = load(term.value, LoadTrigger.USER)

    fun onRetry() = load(term.value, LoadTrigger.INITIAL)

    private fun loaderFor(term: String): ScreenLoader = loaders.getOrPut(term) { ScreenLoader(viewModelScope) }

    private suspend fun loadIfNeeded(term: String) {
        val userId = accounts.account.first()?.userId ?: return
        val section = repository.electives(term)
        when {
            section.peek(userId) == null -> load(term, LoadTrigger.INITIAL)
            !section.isFresh(userId) -> load(term, LoadTrigger.BACKGROUND)
        }
    }

    private fun load(term: String, trigger: LoadTrigger) {
        viewModelScope.launch {
            val userId = accounts.account.first()?.userId ?: return@launch
            val section = repository.electives(term)
            loaderFor(term).load(trigger, hasContent = section.peek(userId) != null) { section.refresh(userId) }
        }
    }

    private companion object {
        const val DEFAULT_TERM = ""
    }
}
