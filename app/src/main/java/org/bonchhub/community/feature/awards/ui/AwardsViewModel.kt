package org.bonchhub.community.feature.awards.ui

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.awards.data.AwardsRepository
import org.bonchhub.community.feature.awards.domain.AwardsAudience
import org.bonchhub.community.feature.awards.domain.AwardsError
import org.bonchhub.community.feature.awards.domain.DEFAULT_AWARD_PIN_LIMIT
import org.bonchhub.community.feature.awards.domain.UserAward
import org.bonchhub.community.feature.awards.domain.visibleTo
import org.bonchhub.community.feature.username.domain.UsernameDirectory
import org.bonchhub.community.navigation.PublicProfileDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AwardsUiState(
    val audience: AwardsAudience = AwardsAudience.VISITOR,
    val awards: List<UserAward>? = null,
    val pinLimit: Int = DEFAULT_AWARD_PIN_LIMIT,
) {
    val canPin: Boolean get() = (awards?.count { it.isPinned } ?: 0) < pinLimit
}

abstract class AwardsViewModel : ViewModel() {
    abstract val uiState: StateFlow<AwardsUiState>

    private val _events = Channel<AwardsError>(Channel.BUFFERED)

    val events: Flow<AwardsError> = _events.receiveAsFlow()

    open fun onVisible() = Unit

    open fun setPinned(userAwardId: Int, pinned: Boolean) = Unit

    open fun setHidden(userAwardId: Int, hidden: Boolean) = Unit

    protected fun report(error: AwardsError) {
        _events.trySend(error)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OwnAwardsViewModel @Inject constructor(
    private val repository: AwardsRepository,
    private val accounts: AccountRepository,
) : AwardsViewModel() {
    private val ownerId: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    override val uiState: StateFlow<AwardsUiState> = ownerId
        .flatMapLatest { userId ->
            if (userId == null) {
                flowOf(AwardsUiState(audience = AwardsAudience.OWNER, awards = emptyList()))
            } else {
                repository.observeOwn(userId).map { profile ->
                    AwardsUiState(
                        audience = AwardsAudience.OWNER,
                        awards = profile?.awards?.visibleTo(AwardsAudience.OWNER),
                        pinLimit = profile?.pinLimit ?: DEFAULT_AWARD_PIN_LIMIT,
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AwardsUiState(audience = AwardsAudience.OWNER),
        )

    private var refresh: Job? = null

    init {
        viewModelScope.launch { ownerId.filterNotNull().collect { onVisible() } }
    }

    override fun onVisible() {
        if (refresh?.isActive == true) return
        refresh = viewModelScope.launch {
            val userId = ownerId.first() ?: return@launch
            try {
                repository.refreshOwn(userId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                Log.i(TAG, "own awards not refreshed: ${error.javaClass.simpleName}")
            }
        }
    }

    override fun setPinned(userAwardId: Int, pinned: Boolean) = write { ownerId ->
        repository.setPinned(ownerId, userAwardId, pinned)
    }

    override fun setHidden(userAwardId: Int, hidden: Boolean) = write { ownerId ->
        repository.setHidden(ownerId, userAwardId, hidden)
    }

    private fun write(block: suspend (ownerId: String) -> Unit) {
        viewModelScope.launch {
            val userId = ownerId.first() ?: return@launch
            try {
                block(userId)
            } catch (error: AwardsError) {
                report(error)
            } catch (error: Exception) {
                if (!error.isShownAsRateLimitAlert) throw error
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PublicAwardsViewModel @Inject constructor(
    private val repository: AwardsRepository,
    usernames: UsernameDirectory,
    savedStateHandle: SavedStateHandle,
) : AwardsViewModel() {
    private val route = savedStateHandle.toRoute<PublicProfileDestination>()

    private val userId = MutableStateFlow(
        route.userId.ifEmpty { usernames.peek(route.username)?.userId.orEmpty() },
    )

    override val uiState: StateFlow<AwardsUiState> = userId
        .flatMapLatest { id -> if (id.isEmpty()) flowOf(null) else repository.observeVisitor(id) }
        .map { profile ->
            AwardsUiState(
                audience = AwardsAudience.VISITOR,
                awards = profile?.awards?.visibleTo(AwardsAudience.VISITOR),
                pinLimit = profile?.pinLimit ?: DEFAULT_AWARD_PIN_LIMIT,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AwardsUiState(),
        )

    init {
        viewModelScope.launch {
            try {
                val id = userId.value.ifEmpty { usernames.profile(route.username)?.userId.orEmpty() }
                if (id.isEmpty()) return@launch
                userId.value = id
                repository.refreshVisitor(id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                Log.i(TAG, "public awards not loaded: ${error.javaClass.simpleName}")
            }
        }
    }
}

private const val TAG = "Awards"
