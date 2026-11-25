package com.ignis.app.feature.athlete.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.core.common.formatKg
import com.ignis.app.core.common.toDecimalOrNull
import com.ignis.app.domain.model.LinkError
import com.ignis.app.domain.model.ProfileError
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.LogWeightUseCase
import com.ignis.app.domain.usecase.SevenDayAverageUseCase
import com.ignis.app.domain.usecase.ValidateAthleteProfileUseCase
import com.ignis.app.feature.profile.toMessage as profileMessage
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import com.ignis.app.domain.usecase.AcceptInviteUseCase
import com.ignis.app.domain.usecase.GetMyCoachUseCase
import com.ignis.app.domain.usecase.NormalizeInviteCodeUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SignOutUseCase
import com.ignis.app.feature.link.toLinkMessage
import com.ignis.app.feature.link.toMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class AthleteTodayViewModel @Inject constructor(
    observeAuthState: ObserveAuthStateUseCase,
    private val signOut: SignOutUseCase,
    private val getMyCoach: GetMyCoachUseCase,
    private val acceptInvite: AcceptInviteUseCase,
    private val normalizeCode: NormalizeInviteCodeUseCase,
    private val getWeightHistory: GetWeightHistoryUseCase,
    private val logWeight: LogWeightUseCase,
    private val sevenDayAverage: SevenDayAverageUseCase,
    private val validateProfile: ValidateAthleteProfileUseCase,
    private val clock: Clock,
) : ViewModel() {

    private val authFlow = observeAuthState()

    private val local = MutableStateFlow(AthleteTodayUiState())

    val uiState: StateFlow<AthleteTodayUiState> = combine(authFlow, local) { auth, state ->
        val name = (auth as? AuthState.SignedIn)?.profile?.fullName.orEmpty()
        state.copy(welcome = if (name.isBlank()) "Welcome" else "Welcome, $name")
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AthleteTodayUiState(),
    )

    /** Called every time the tab is opened (the coach may have removed the link meanwhile). */
    fun onScreenShown() {
        viewModelScope.launch { reloadWeights() }
        viewModelScope.launch {
            getMyCoach()
                .onSuccess { coach -> local.update { it.copy(isCoachLoading = false, coach = coach) } }
                .onFailure { local.update { it.copy(isCoachLoading = false) } }
        }
    }

    fun onCodeChange(value: String) {
        val cleaned = value.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(CODE_LENGTH)
        local.update { it.copy(code = cleaned, joinError = null) }
    }

    fun onJoinClick() {
        val current = local.value
        if (current.isJoining) return
        val code = normalizeCode(current.code)
        if (code == null) {
            local.update { it.copy(joinError = LinkError.InvalidCode.toMessage()) }
            return
        }
        local.update { it.copy(isJoining = true, joinError = null) }
        viewModelScope.launch {
            acceptInvite(code)
                .onSuccess {
                    getMyCoach().onSuccess { coach ->
                        local.update { it.copy(isJoining = false, coach = coach, code = "", joinError = null) }
                    }.onFailure {
                        // Joined, but the coach could not be loaded right now: onScreenShown() retries.
                        local.update { it.copy(isJoining = false, code = "") }
                    }
                }
                .onFailure { e -> local.update { it.copy(isJoining = false, joinError = e.toLinkMessage()) } }
        }
    }

    private suspend fun athleteId(): String? =
        (authFlow.first() as? AuthState.SignedIn)?.profile?.id

    private suspend fun reloadWeights() {
        val id = athleteId() ?: return
        val today = LocalDate.now(clock)
        getWeightHistory(id, WEIGHT_WINDOW_DAYS).onSuccess { entries ->
            local.update {
                it.copy(
                    todayWeightKg = entries.firstOrNull { e -> e.date == today }?.weightKg,
                    sevenDayAverageKg = sevenDayAverage(entries, today),
                )
            }
        }
    }

    fun onWeightChange(text: String) = local.update { it.copy(weightText = text, weightError = null) }

    fun onEditWeightClick() = local.update {
        it.copy(isEditingWeight = true, weightText = it.todayWeightKg?.let(::formatKg).orEmpty(), weightError = null)
    }

    fun onSaveWeightClick() {
        val current = local.value
        if (current.isSavingWeight) return
        val kg = current.weightText.toDecimalOrNull()
        val error = validateProfile.weightError(kg)
        if (error != null || kg == null) {
            local.update { it.copy(weightError = (error ?: ProfileError.Required).profileMessage()) }
            return
        }
        local.update { it.copy(isSavingWeight = true, weightError = null) }
        viewModelScope.launch {
            logWeight(LocalDate.now(clock), kg)
                .onSuccess {
                    local.update { it.copy(isSavingWeight = false, isEditingWeight = false, weightText = "") }
                    reloadWeights()
                }
                .onFailure {
                    local.update { it.copy(isSavingWeight = false, weightError = "Could not save your weight, try again") }
                }
        }
    }

    fun onSignOutClick() {
        viewModelScope.launch { signOut() }
    }

    private companion object {
        const val CODE_LENGTH = 6
        const val WEIGHT_WINDOW_DAYS = 14
    }
}