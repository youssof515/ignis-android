package com.ignis.app.feature.auth.signup

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.SignUpUseCase
import com.ignis.app.domain.usecase.ValidateSignUpUseCase
import com.ignis.app.feature.auth.toAuthMessage
import com.ignis.app.feature.auth.toMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SignUpViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val signUp: SignUpUseCase,
    private val validate: ValidateSignUpUseCase,
) : ViewModel() {

    private val initialRole: UserRole =
        savedStateHandle.get<String>("role")
            ?.let { name -> UserRole.entries.firstOrNull { it.name == name } }
            ?: UserRole.ATHLETE

    private val _uiState = MutableStateFlow(SignUpUiState(role = initialRole))
    val uiState: StateFlow<SignUpUiState> = _uiState.asStateFlow()

    fun onFullNameChange(value: String) =
        _uiState.update { it.copy(fullName = value, nameError = null, generalError = null) }

    fun onEmailChange(value: String) =
        _uiState.update { it.copy(email = value, emailError = null, generalError = null) }

    fun onPasswordChange(value: String) =
        _uiState.update { it.copy(password = value, passwordError = null, generalError = null) }

    fun onConfirmPasswordChange(value: String) =
        _uiState.update { it.copy(confirmPassword = value, confirmError = null, generalError = null) }

    fun onRoleSelected(role: UserRole) = _uiState.update { it.copy(role = role) }

    /** Tapping the selected gender again unselects it (the colors go back to BLEND). */
    fun onGenderSelected(gender: Gender) = _uiState.update {
        it.copy(gender = if (it.gender == gender) null else gender, genderError = null, generalError = null)
    }

    fun onCreateAccountClick() {
        val current = _uiState.value
        if (current.isLoading) return
        val validation = validate(current.fullName, current.email, current.password, current.confirmPassword)
        val gender = current.gender
        if (!validation.isValid || gender == null) {
            _uiState.update {
                it.copy(
                    genderError = if (gender == null) GENDER_REQUIRED else null,
                    nameError = validation.nameError?.toMessage(),
                    emailError = validation.emailError?.toMessage(),
                    passwordError = validation.passwordError?.toMessage(),
                    confirmError = validation.confirmError?.toMessage(),
                )
            }
            return
        }
        _uiState.update { it.copy(isLoading = true, generalError = null) }
        viewModelScope.launch {
            signUp(current.fullName.trim(), current.email.trim(), current.password, current.role, gender)
                .onSuccess { _uiState.update { it.copy(isLoading = false) } }
                .onFailure { e -> _uiState.update { it.copy(isLoading = false, generalError = e.toAuthMessage()) } }
        }
    }

    private companion object {
        const val GENDER_REQUIRED = "Choose male or female"
    }
}
