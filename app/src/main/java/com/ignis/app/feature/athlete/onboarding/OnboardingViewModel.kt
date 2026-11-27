package com.ignis.app.feature.athlete.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.common.toDecimalOrNull
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.ProfileValidation
import com.ignis.app.domain.usecase.LogWeightUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SaveMyProfileUseCase
import com.ignis.app.domain.usecase.ValidateAthleteProfileUseCase
import com.ignis.app.feature.profile.ProfileFormActions
import com.ignis.app.feature.profile.ProfileFormState
import com.ignis.app.feature.profile.toFieldErrors
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val validate: ValidateAthleteProfileUseCase,
    private val saveProfile: SaveMyProfileUseCase,
    private val logWeight: LogWeightUseCase,
    private val observeAuthState: ObserveAuthStateUseCase,
    private val clock: Clock,
) : ViewModel(), ProfileFormActions {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    val today: LocalDate get() = LocalDate.now(clock)

    private fun updateForm(transform: (ProfileFormState) -> ProfileFormState) {
        _uiState.value = rebuild(_uiState.value.copy(form = transform(_uiState.value.form), saveError = null))
    }

    private fun rebuild(state: OnboardingUiState): OnboardingUiState {
        val validation = validate(state.form.toDraft(), today)
        return state.copy(
            errors = validation.toFieldErrors(state.form),
            canAdvance = stepIsValid(state.step, validation),
        )
    }

    private fun stepIsValid(step: Int, v: ProfileValidation): Boolean = when (step) {
        0 -> v.birthDate == null
        1 -> v.height == null && v.weight == null
        2 -> v.experience == null && v.activityLevel == null && v.trainingDays == null
        else -> v.goal == null
    }

    override fun onBirthDateSelected(date: LocalDate) = updateForm { it.copy(birthDate = date) }
    override fun onHeightChange(text: String) = updateForm { it.copy(heightText = text) }
    override fun onWeightChange(text: String) = updateForm { it.copy(weightText = text) }
    override fun onExperienceSelected(experience: Experience) = updateForm { it.copy(experience = experience) }
    override fun onActivitySelected(level: ActivityLevel) = updateForm { it.copy(activityLevel = level) }
    override fun onTrainingDaysSelected(days: Int) = updateForm { it.copy(trainingDays = days) }
    override fun onGoalSelected(goal: Goal) = updateForm { it.copy(goal = goal) }

    fun onBack() {
        val s = _uiState.value
        if (s.isSaving || s.step == 0) return
        _uiState.value = rebuild(s.copy(step = s.step - 1, saveError = null))
    }

    /** NEXT on steps 1..3, FINISH on the last step. A step that is not valid cannot be left. */
    fun onNext() {
        val s = _uiState.value
        if (s.isSaving || s.finished || !s.canAdvance) return
        if (!s.isLastStep) {
            _uiState.value = rebuild(s.copy(step = s.step + 1))
            return
        }
        finish(s)
    }

    private fun finish(s: OnboardingUiState) {
        val draft = s.form.toDraft()
        val weight = s.form.weightText.toDecimalOrNull()
        if (!validate(draft, today).isValid || weight == null) return
        _uiState.value = s.copy(isSaving = true, saveError = null)
        viewModelScope.launch {
            val account = (observeAuthState().first() as? AuthState.SignedIn)?.profile
            val athleteId = account?.id
            // The athlete profile still has a "sex" column: it is filled from the account's gender.
            val sex = account?.gender?.toSex()
            if (athleteId == null || sex == null) {
                _uiState.value = _uiState.value.copy(isSaving = false, saveError = com.ignis.app.feature.common.UiErrorMessages.GENERIC)
                return@launch
            }
            val profile = AthleteProfile(
                athleteId = athleteId,
                birthDate = draft.birthDate!!,
                sex = sex,
                heightCm = draft.heightCm!!,
                experience = draft.experience!!,
                activityLevel = draft.activityLevel!!,
                trainingDaysPerWeek = draft.trainingDaysPerWeek!!,
                goal = draft.goal!!,
            )
            saveProfile(profile)
                .mapCatching { logWeight(today, weight).getOrThrow() }
                .onSuccess { _uiState.value = _uiState.value.copy(isSaving = false, finished = true) }
                .onFailure {
                    _uiState.value = _uiState.value.copy(isSaving = false, saveError = "Could not save, check your connection and try again")
                }
        }
    }
}