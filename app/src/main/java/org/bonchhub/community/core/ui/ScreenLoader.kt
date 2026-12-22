package org.bonchhub.community.core.ui

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.network.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

enum class LoadTrigger {
    INITIAL,

    BACKGROUND,

    USER,
    ;

    val showsBlockingLoader: Boolean get() = this == INITIAL
    val showsRefreshIndicator: Boolean get() = this == USER
    val surfacesErrors: Boolean get() = this != BACKGROUND
}

enum class LoadError { NETWORK, UNAUTHORIZED, UNKNOWN }

@Immutable
data class LoadStatus(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: LoadError? = null,
) {
    val hasFailed: Boolean get() = error != null
}

class ScreenLoader(private val scope: CoroutineScope) {
    private val _status = MutableStateFlow(LoadStatus())
    val status: StateFlow<LoadStatus> = _status.asStateFlow()

    private var inFlight: Job? = null

    private var reportsFailure = false

    fun load(
        trigger: LoadTrigger,
        hasContent: Boolean,
        block: suspend () -> Unit,
    ) {
        if (inFlight?.isActive == true) {
            if (trigger.showsRefreshIndicator) {
                reportsFailure = true
                _status.update { it.copy(isRefreshing = true) }
            }
            return
        }

        reportsFailure = trigger.surfacesErrors
        _status.value = LoadStatus(
            isLoading = trigger.showsBlockingLoader && !hasContent,
            isRefreshing = trigger.showsRefreshIndicator,
            error = null,
        )
        inFlight = scope.launch {
            try {
                block()
                _status.value = LoadStatus()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _status.value = LoadStatus(
                    error = if (reportsFailure) error.toLoadError() else null,
                )
            }
        }
    }

    fun clearError() {
        _status.update { it.copy(error = null) }
    }
}

fun Exception.toLoadError(): LoadError = when {
    this is ApiException && isUnauthorized -> LoadError.UNAUTHORIZED
    this is ApiException && isTransient -> LoadError.NETWORK
    this is ApiException -> LoadError.UNKNOWN
    this is IOException -> LoadError.NETWORK
    else -> LoadError.UNKNOWN
}
