package com.ignis.app.feature.coach.athletes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.usecase.CreateInviteUseCase
import com.ignis.app.domain.usecase.GetMyAthletesUseCase
import com.ignis.app.domain.usecase.RemoveLinkUseCase
import com.ignis.app.feature.link.toLinkMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class CoachAthletesViewModel @Inject constructor(
    private val getMyAthletes: GetMyAthletesUseCase,
    private val createInvite: CreateInviteUseCase,
    private val removeLink: RemoveLinkUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoachAthletesUiState())
    val uiState: StateFlow<CoachAthletesUiState> = _uiState.asStateFlow()

    /** Called every time the tab is opened. Shows the spinner only when there is nothing to show yet. */
    fun onScreenShown() {
        val showSpinner = _uiState.value.athletes.isEmpty()
        _uiState.update { it.copy(isLoading = showSpinner, errorMessage = null) }
        load()
    }

    fun onRefresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        load()
    }

    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        load()
    }

    private fun load() {
        viewModelScope.launch {
            getMyAthletes()
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(isLoading = false, isRefreshing = false, athletes = list, errorMessage = null)
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        // Keep a list we already have; only show the error state when there is nothing to show.
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = if (it.athletes.isEmpty()) e.toLinkMessage() else null,
                        )
                    }
                }
        }
    }

    fun onInviteClick() {
        if (_uiState.value.isCreatingInvite) return
        _uiState.update { it.copy(isCreatingInvite = true, actionError = null) }
        viewModelScope.launch {
            createInvite()
                .onSuccess { code -> _uiState.update { it.copy(isCreatingInvite = false, inviteCode = code) } }
                .onFailure { e -> _uiState.update { it.copy(isCreatingInvite = false, actionError = e.toLinkMessage()) } }
        }
    }

    fun onDismissInvite() = _uiState.update { it.copy(inviteCode = null) }

    fun onRemoveRequested(person: LinkedPerson) =
        _uiState.update { it.copy(athletePendingRemoval = person, actionError = null) }

    fun onRemoveDismissed() = _uiState.update { it.copy(athletePendingRemoval = null) }

    fun onRemoveConfirmed() {
        val person = _uiState.value.athletePendingRemoval ?: return
        _uiState.update { it.copy(athletePendingRemoval = null) }
        viewModelScope.launch {
            removeLink(person.id)
                .onSuccess { _uiState.update { s -> s.copy(athletes = s.athletes.filterNot { it.id == person.id }) } }
                .onFailure { e -> _uiState.update { it.copy(actionError = e.toLinkMessage()) } }
        }
    }
}