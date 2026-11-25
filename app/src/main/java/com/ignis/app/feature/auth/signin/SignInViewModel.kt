package com.ignis.app.feature.auth.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.usecase.SignInUseCase
import com.ignis.app.feature.auth.toAuthMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val signIn: SignInUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    fun onEmailChange(value: String) =
        _uiState.update { it.copy(email = value, emailError = null, generalError = null) }

    fun onPasswordChange(value: String) =
        _uiState.update { it.copy(password = value, passwordError = null, generalError = null) }

    fun onSignInClick() {
        val current = _uiState.value
        if (current.isLoading) return
        val emailError = if (current.email.isBlank()) "Enter your email" else null
        val passwordError = if (current.password.isEmpty()) "Enter your password" else null
        if (emailError != null || passwordError != null) {
            _uiState.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        _uiState.update { it.copy(isLoading = true, generalError = null) }
        viewModelScope.launch {
            signIn(current.email.trim(), current.password)
                .onSuccess { _uiState.update { it.copy(isLoading = false, generalError = null) } }
                .onFailure { e -> _uiState.update { it.copy(isLoading = false, generalError = e.toAuthMessage()) } }
        }
    }
}