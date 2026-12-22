package org.bonchhub.community.feature.cabinet.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.feature.cabinet.data.CabinetServicesRepository
import org.bonchhub.community.feature.cabinet.domain.Certificates
import org.bonchhub.community.feature.cabinet.domain.ServiceAccess
import org.bonchhub.community.feature.cabinet.domain.TeacherSurvey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
data class CabinetUiState<T : Any>(
    val content: T? = null,
    val status: LoadStatus = LoadStatus(),
)

abstract class CabinetSectionViewModel<T : Any>(
    accounts: AccountRepository,
    document: DocumentSection<*, T>,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, document)

    val uiState: StateFlow<CabinetUiState<T>> = combine(section.content, section.status) { content, status ->
        CabinetUiState(content = content, status = status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CabinetUiState())

    init {
        section.onOpened()
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()
}

@HiltViewModel
class TeacherSurveyViewModel @Inject constructor(
    accounts: AccountRepository,
    repository: CabinetServicesRepository,
) : CabinetSectionViewModel<TeacherSurvey>(accounts, repository.teacherSurvey)

@HiltViewModel
class CertificatesViewModel @Inject constructor(
    accounts: AccountRepository,
    repository: CabinetServicesRepository,
) : CabinetSectionViewModel<Certificates>(accounts, repository.certificates)

@HiltViewModel
class ServiceAccessViewModel @Inject constructor(
    accounts: AccountRepository,
    repository: CabinetServicesRepository,
) : CabinetSectionViewModel<ServiceAccess>(accounts, repository.serviceAccess)
