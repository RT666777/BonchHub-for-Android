package org.bonchhub.community.feature.teachers.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.feature.teacherchats.data.TeacherChatsRepository
import org.bonchhub.community.feature.teacherchats.domain.TeacherMessagingRoute
import org.bonchhub.community.feature.teacherchats.domain.teacherMessagingRoute
import org.bonchhub.community.feature.teachers.data.TeachersRepository
import org.bonchhub.community.navigation.TeacherDetailDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@Immutable
data class TeacherContactState(
    val isSignedIn: Boolean? = null,
    val fullName: String? = null,
    val route: TeacherMessagingRoute = TeacherMessagingRoute.Unknown,
    val isResolving: Boolean = false,
) {
    val canWrite: Boolean get() = isSignedIn != true || route != TeacherMessagingRoute.Unavailable
}

sealed interface TeacherContactEvent {
    data class OpenThread(val threadId: String) : TeacherContactEvent

    data class Compose(val recipientId: String) : TeacherContactEvent

    data object Unavailable : TeacherContactEvent

    data object CheckFailed : TeacherContactEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TeacherContactViewModel @Inject constructor(
    teachers: TeachersRepository,
    private val chats: TeacherChatsRepository,
    accounts: AccountRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val teacherId = savedStateHandle.toRoute<TeacherDetailDestination>().teacherId

    private val userId: StateFlow<String?> = accounts.account
        .map { it?.userId }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val signedIn: Flow<Boolean> = accounts.isLinked

    private val fullName: Flow<String?> = teachers.details(teacherId).observe(teachers.sharedKey)
        .map { it?.profile?.fullName?.takeIf(String::isNotBlank) }
        .distinctUntilChanged()

    private val route: Flow<TeacherMessagingRoute> = combine(userId, fullName) { user, name -> user to name }
        .flatMapLatest { (user, name) ->
            if (user == null || name == null) {
                flowOf(TeacherMessagingRoute.Unknown)
            } else {
                combine(chats.observeThreads(user), chats.mailbox.observe(user)) { threads, mailbox ->
                    teacherMessagingRoute(teacherId, name, threads.orEmpty(), mailbox?.recipients)
                }
            }
        }

    private val isResolving = MutableStateFlow(false)

    val state: StateFlow<TeacherContactState> = combine(signedIn, fullName, route, isResolving) {
            signedIn, name, route, resolving ->
        TeacherContactState(isSignedIn = signedIn, fullName = name, route = route, isResolving = resolving)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), TeacherContactState())

    private val eventChannel = Channel<TeacherContactEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<TeacherContactEvent> = eventChannel.receiveAsFlow()

    fun onWrite() {
        if (isResolving.value) return
        val current = state.value.route
        if (current != TeacherMessagingRoute.Unknown) {
            follow(current)
            return
        }
        val user = userId.value ?: return
        isResolving.value = true
        viewModelScope.launch {
            try {
                chats.refresh(user)
                when (val resolved = route.first()) {
                    TeacherMessagingRoute.Unknown -> eventChannel.trySend(TeacherContactEvent.Compose(""))
                    else -> follow(resolved)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                eventChannel.trySend(TeacherContactEvent.CheckFailed)
            } finally {
                isResolving.value = false
            }
        }
    }

    private fun follow(route: TeacherMessagingRoute) {
        val event = when (route) {
            is TeacherMessagingRoute.Thread -> TeacherContactEvent.OpenThread(route.threadId)
            is TeacherMessagingRoute.Compose -> TeacherContactEvent.Compose(route.recipient.id)
            TeacherMessagingRoute.Unavailable -> TeacherContactEvent.Unavailable
            TeacherMessagingRoute.Unknown -> return
        }
        eventChannel.trySend(event)
    }
}

private const val STOP_TIMEOUT_MILLIS = 5_000L
