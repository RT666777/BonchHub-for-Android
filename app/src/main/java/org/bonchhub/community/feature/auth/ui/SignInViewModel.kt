package org.bonchhub.community.feature.auth.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

enum class SignInError {
    INVALID_CREDENTIALS,
    CABINET_UNAVAILABLE,
    TOO_MANY_ATTEMPTS,
    NETWORK,
    UNKNOWN,
}

@Immutable
data class SignInUiState(
    val login: String = "",
    val password: String = "",
    val isSubmitting: Boolean = false,
    val error: SignInError? = null,
    val isSignedIn: Boolean = false,
) {
    val canSubmit: Boolean
        get() = !isSubmitting && login.isNotBlank() && password.isNotEmpty()
}

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val accounts: AccountRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    fun onLoginChange(value: String) {
        _uiState.update { it.copy(login = value, error = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, error = null) }
    }

    fun onSubmit() {
        val state = _uiState.value
        if (!state.canSubmit) return

        _uiState.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            accounts.signIn(state.login, state.password)
                .onSuccess {
                    _uiState.update { it.copy(isSubmitting = false, isSignedIn = true) }
                }
                .onFailure { failure ->
                    val error = if (failure.isShownAsRateLimitAlert) null else failure.toSignInError()
                    _uiState.update { it.copy(isSubmitting = false, error = error) }
                }
        }
    }
}

private fun Throwable.toSignInError(): SignInError = when {
    this is ApiException -> when {
        code == "invalid_credentials" -> SignInError.INVALID_CREDENTIALS
        code == "lk_unavailable" || code == "sign_in_unavailable" -> SignInError.CABINET_UNAVAILABLE
        code == "too_many_attempts" -> SignInError.TOO_MANY_ATTEMPTS
        statusCode == 401 -> SignInError.INVALID_CREDENTIALS
        isTransient -> SignInError.CABINET_UNAVAILABLE
        else -> SignInError.UNKNOWN
    }
    this is IOException -> SignInError.NETWORK
    else -> SignInError.UNKNOWN
}
