package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.lkdirect.LkCertificates
import org.bonchhub.community.core.lkdirect.LkElectives
import org.bonchhub.community.core.lkdirect.LkServiceAccess
import org.bonchhub.community.core.lkdirect.LkSurvey
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.LoadTrigger
import org.bonchhub.community.core.ui.ScreenLoader
import org.bonchhub.community.feature.cabinet.data.CabinetServicesRepository
import org.bonchhub.community.feature.cabinet.domain.ElectivesPhase
import org.bonchhub.community.feature.cabinet.domain.phase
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

@Immutable
data class CabinetUiState<T : Any>(
    val content: T? = null,
    val status: LoadStatus = LoadStatus(),
    val needsPassword: Boolean = false,
)

abstract class CabinetSectionViewModel<T : Any>(
    accounts: AccountRepository,
    repository: CabinetServicesRepository,
    document: DocumentSection<*, T>,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, document)

    val uiState: StateFlow<CabinetUiState<T>> = combine(
        section.content,
        section.status,
        repository.needsPassword,
        ::CabinetUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CabinetUiState())

    init {
        viewModelScope.launch { repository.needsPassword.collect { section.onOpened() } }
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()
}

@HiltViewModel
class TeacherSurveyViewModel @Inject constructor(
    accounts: AccountRepository,
    repository: CabinetServicesRepository,
) : CabinetSectionViewModel<LkSurvey>(accounts, repository, repository.survey)

@HiltViewModel
class CertificatesViewModel @Inject constructor(
    accounts: AccountRepository,
    repository: CabinetServicesRepository,
) : CabinetSectionViewModel<LkCertificates>(accounts, repository, repository.certificates)

@HiltViewModel
class ServiceAccessViewModel @Inject constructor(
    accounts: AccountRepository,
    repository: CabinetServicesRepository,
) : CabinetSectionViewModel<LkServiceAccess>(accounts, repository, repository.serviceAccess)

@HiltViewModel
class ElectivesViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val repository: CabinetServicesRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val loaders = HashMap<String, ScreenLoader>()
    private val term = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: Flow<LkElectives?> = combine(
        accounts.account.map { it?.userId }.distinctUntilChanged(),
        term,
        ::Pair,
    ).flatMapLatest { (userId, term) ->
        if (userId == null) flowOf(null) else repository.electives(term).observe(userId).onStart { emit(null) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CabinetUiState<LkElectives>> = combine(
        content,
        term.flatMapLatest { loaderFor(it).status },
        repository.needsPassword,
        ::CabinetUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CabinetUiState())

    init {
        viewModelScope.launch {
            combine(
                accounts.account.map { it?.userId }.distinctUntilChanged(),
                term,
                repository.needsPassword,
            ) { userId, term, _ -> userId to term }.collect { (userId, term) ->
                if (userId != null) loadIfNeeded(userId, term)
            }
        }
    }

    fun phaseOf(electives: LkElectives): ElectivesPhase = electives.phase(clock.now())

    fun onTermSelected(value: String) {
        term.value = value
    }

    fun onRefresh() = load(term.value, LoadTrigger.USER)

    fun onRetry() = load(term.value, LoadTrigger.INITIAL)

    private fun loaderFor(term: String): ScreenLoader = loaders.getOrPut(term) { ScreenLoader(viewModelScope) }

    private suspend fun loadIfNeeded(userId: String, term: String) {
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
}
