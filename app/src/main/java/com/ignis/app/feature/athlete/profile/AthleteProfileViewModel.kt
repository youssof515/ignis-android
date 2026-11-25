package com.ignis.app.feature.athlete.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import kotlinx.coroutines.flow.first
import com.ignis.app.domain.usecase.CalculateAgeUseCase
import com.ignis.app.domain.usecase.GetMyProfileUseCase
import com.ignis.app.domain.usecase.SaveMyProfileUseCase
import com.ignis.app.domain.usecase.SignOutUseCase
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
import kotlinx.coroutines.launch

@HiltViewModel
class AthleteProfileViewModel @Inject constructor(
    private val getMyProfile: GetMyProfileUseCase,
    private val saveMyProfile: SaveMyProfileUseCase,
    private val validate: ValidateAthleteProfileUseCase,
    private val calculateAge: CalculateAgeUseCase,
    private val signOut: SignOutUseCase,
    private val observeAuthState: ObserveAuthStateUseCase,
    private val clock: Clock,
) : ViewModel(), ProfileFormActions {

    private val _uiState = MutableStateFlow(AthleteProfileUiState())
    val uiState: StateFlow<AthleteProfileUiState> = _uiState.asStateFlow()

    val today: LocalDate get() = LocalDate.now(clock)

    fun onScreenShown() {
        viewModelScope.launch {
            getMyProfile()
                .onSuccess { profile ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        loadError = null,
                        profile = profile,
                        age = profile?.let { calculateAge(it.birthDate, today) },
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        loadError = if (_uiState.value.profile == null) "Could not load your profile" else null,
                    )
                }
        }
    }

    fun onEditClick() {
        val profile = _uiState.value.profile ?: return
        _uiState.value = rebuild(_uiState.value.copy(isEditing = true, form = ProfileFormState.from(profile), saveError = null))
    }

    fun onCancelEdit() {
        _uiState.value = _uiState.value.copy(isEditing = false, saveError = null)
    }

    fun onSaveClick() {
        val s = _uiState.value
        val current = s.profile ?: return
        if (s.isSaving || !s.canSave) return
        val draft = s.form.toDraft()
        _uiState.value = s.copy(isSaving = true, saveError = null)
        viewModelScope.launch {
            val gender = (observeAuthState().first() as? AuthState.SignedIn)?.profile?.gender
            val updated = AthleteProfile(
                athleteId = current.athleteId,
                birthDate = draft.birthDate!!,
                // Gender is fixed on the account and decides this value; keep the old one if it is not known.
                sex = gender?.toSex() ?: current.sex,
                heightCm = draft.heightCm!!,
                experience = draft.experience!!,
                activityLevel = draft.activityLevel!!,
                trainingDaysPerWeek = draft.trainingDaysPerWeek!!,
                goal = draft.goal!!,
            )
            saveMyProfile(updated)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        isEditing = false,
                        profile = updated,
                        age = calculateAge(updated.birthDate, today),
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(isSaving = false, saveError = "Could not save, check your connection and try again")
                }
        }
    }

    fun onSignOutClick() {
        viewModelScope.launch { signOut() }
    }

    private fun updateForm(transform: (ProfileFormState) -> ProfileFormState) {
        _uiState.value = rebuild(_uiState.value.copy(form = transform(_uiState.value.form), saveError = null))
    }

    private fun rebuild(state: AthleteProfileUiState): AthleteProfileUiState {
        val validation = validate(state.form.toDraft(), today, requireWeight = false)
        return state.copy(errors = validation.toFieldErrors(state.form), canSave = validation.isValid)
    }

    override fun onBirthDateSelected(date: LocalDate) = updateForm { it.copy(birthDate = date) }
    override fun onHeightChange(text: String) = updateForm { it.copy(heightText = text) }
    override fun onWeightChange(text: String) = updateForm { it.copy(weightText = text) }
    override fun onExperienceSelected(experience: Experience) = updateForm { it.copy(experience = experience) }
    override fun onActivitySelected(level: ActivityLevel) = updateForm { it.copy(activityLevel = level) }
    override fun onTrainingDaysSelected(days: Int) = updateForm { it.copy(trainingDays = days) }
    override fun onGoalSelected(goal: Goal) = updateForm { it.copy(goal = goal) }
}