package com.ignis.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.GetMyProfileUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class RootViewModel @Inject constructor(
    observeAuthState: ObserveAuthStateUseCase,
    private val getMyProfile: GetMyProfileUseCase,
) : ViewModel() {

    val uiState: StateFlow<RootUiState> = observeAuthState()
        .map<AuthState, RootUiState> { state ->
            when (state) {
                AuthState.Loading -> RootUiState.Loading
                AuthState.SignedOut -> RootUiState.Ready(role = null)
                AuthState.ProfileError -> RootUiState.ProfileError
                is AuthState.SignedIn -> {
                    val needsGender = state.profile.gender == null
                    RootUiState.Ready(
                        role = state.profile.role,
                        needsGender = needsGender,
                        needsOnboarding = !needsGender && state.profile.role == UserRole.ATHLETE && athleteHasNoProfile(),
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RootUiState.Loading,
        )

    /** A failed lookup (e.g. offline) is not treated as "no profile": the athlete is not sent to onboarding. */
    private suspend fun athleteHasNoProfile(): Boolean {
        val result = getMyProfile()
        return result.isSuccess && result.getOrNull() == null
    }
}