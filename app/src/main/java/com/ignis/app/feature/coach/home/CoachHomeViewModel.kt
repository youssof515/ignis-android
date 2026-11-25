package com.ignis.app.feature.coach.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.usecase.BuildCoachDashboardUseCase
import com.ignis.app.domain.usecase.GetCoachDashboardUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SignOutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class CoachHomeViewModel @Inject constructor(
    observeAuthState: ObserveAuthStateUseCase,
    private val signOut: SignOutUseCase,
    private val getCoachDashboard: GetCoachDashboardUseCase,
    private val buildDashboard: BuildCoachDashboardUseCase,
    private val clock: Clock,
) : ViewModel() {

    private data class Local(
        val content: CoachHomeContent = CoachHomeContent.Loading,
        val isRefreshing: Boolean = false,
        val playIntro: Boolean = false,
        val introPlayed: Boolean = false,
    )

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<CoachHomeUiState> = combine(observeAuthState(), local) { auth, l ->
        val name = (auth as? AuthState.SignedIn)?.profile?.fullName.orEmpty()
        CoachHomeUiState(
            greeting = greeting(name),
            isRefreshing = l.isRefreshing,
            content = (l.content as? CoachHomeContent.Content)?.copy(coachName = name) ?: l.content,
            today = LocalDate.now(clock),
            playIntro = l.playIntro,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CoachHomeUiState(),
    )

    private fun greeting(fullName: String): String {
        val hour = LocalTime.now(clock).hour
        val part = when {
            hour < 12 -> "Good morning"
            hour < 18 -> "Good afternoon"
            else -> "Good evening"
        }
        val firstName = fullName.trim().substringBefore(' ')
        return if (firstName.isBlank()) part else "$part, $firstName"
    }

    /** Called every time the screen is resumed. Only a first load or a retry shows the spinner. */
    fun onScreenShown() {
        if (local.value.content is CoachHomeContent.Error) {
            local.update { it.copy(content = CoachHomeContent.Loading) }
        }
        load()
    }

    fun onRefresh() {
        local.update { it.copy(isRefreshing = true) }
        load()
    }

    fun onRetry() {
        local.update { it.copy(content = CoachHomeContent.Loading) }
        load()
    }

    fun onIntroPlayed() = local.update { it.copy(playIntro = false, introPlayed = true) }

    fun onSignOutClick() {
        viewModelScope.launch { signOut() }
    }

    private fun load() {
        viewModelScope.launch {
            getCoachDashboard()
                .onSuccess { summaries ->
                    val dashboard = buildDashboard(summaries, LocalDate.now(clock), clock.instant())
                    local.update {
                        it.copy(
                            content = if (summaries.isEmpty()) {
                                CoachHomeContent.Empty
                            } else {
                                CoachHomeContent.Content(dashboard, coachName = "")
                            },
                            isRefreshing = false,
                            playIntro = summaries.isNotEmpty() && !it.introPlayed,
                        )
                    }
                }
                .onFailure {
                    local.update { s ->
                        // Keep what is already on screen; only show the error when there is nothing to show.
                        val keep = s.content is CoachHomeContent.Content || s.content is CoachHomeContent.Empty
                        s.copy(
                            content = if (keep) s.content else CoachHomeContent.Error(LOAD_ERROR),
                            isRefreshing = false,
                        )
                    }
                }
        }
    }

    private companion object {
        const val LOAD_ERROR = "Could not load your dashboard. Check your connection and try again."
    }
}