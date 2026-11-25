package com.ignis.app.feature.auth.gender

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.usecase.SetGenderUseCase
import com.ignis.app.domain.usecase.SignOutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** For accounts that have no gender yet. It cannot be skipped; going back signs the user out. */
@HiltViewModel
class GenderViewModel @Inject constructor(
    private val setGender: SetGenderUseCase,
    private val signOut: SignOutUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GenderUiState())
    val uiState: StateFlow<GenderUiState> = _uiState.asStateFlow()

    fun onGenderSelected(gender: Gender) =
        _uiState.update { it.copy(gender = if (it.gender == gender) null else gender, error = null) }

    /** On success the profile reloads and the root graph moves on by itself. */
    fun onContinueClick() {
        val gender = _uiState.value.gender ?: return
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            setGender(gender)
                .onSuccess { _uiState.update { it.copy(isSaving = false) } }
                .onFailure { _uiState.update { it.copy(isSaving = false, error = "Could not save, check your connection and try again") } }
        }
    }

    fun onBack() {
        viewModelScope.launch { signOut() }
    }
}