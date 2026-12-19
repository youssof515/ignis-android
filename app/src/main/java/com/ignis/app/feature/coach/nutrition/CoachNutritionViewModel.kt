package com.ignis.app.feature.coach.nutrition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.nutrition.Adherence
import com.ignis.app.domain.nutrition.AdherenceMath
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.NutritionTargets
import com.ignis.app.domain.nutrition.TargetCalculation
import com.ignis.app.domain.usecase.CalculateTargetsUseCase
import com.ignis.app.domain.usecase.GetAthleteLogsUseCase
import com.ignis.app.domain.usecase.GetNutritionTargetsUseCase
import com.ignis.app.domain.usecase.SetNutritionTargetsUseCase
import com.ignis.app.domain.usecase.TargetsCalculation
import com.ignis.app.feature.common.UiErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Seven bars (kcal eaten per day, 0..1 of the chart height) and the target line (0..1), ready to draw. */
data class AdherenceBars(val bars: List<Float>, val labels: List<String>, val targetLine: Float?, val description: String)

data class CoachNutritionUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    /** What is saved on the server right now (null = never set). */
    val saved: NutritionTargets? = null,
    // the editable fields (text, so a half-typed number is fine)
    val kcal: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val calculation: TargetCalculation? = null,
    val calcNeedsWeight: Boolean = false,
    val calcMessage: String? = null,
    val isCalculating: Boolean = false,
    val isSaving: Boolean = false,
    val saveMessage: String? = null,
    val adherence: Adherence? = null,
    val bars: AdherenceBars? = null,
    val todayLogs: List<FoodLog> = emptyList(),
) {
    /** The fields as numbers, or null when one is empty / out of the database's range. */
    fun parsed(): NutritionTargets? {
        val k = kcal.trim().toIntOrNull() ?: return null
        val p = protein.trim().toIntOrNull() ?: return null
        val c = carbs.trim().toIntOrNull() ?: return null
        val f = fat.trim().toIntOrNull() ?: return null
        if (k !in 800..6000 || p !in 0..600 || c !in 0..1000 || f !in 0..400) return null
        return NutritionTargets(k, p, c, f, auto = calculation?.targets?.let { it.kcal == k && it.proteinG == p && it.carbsG == c && it.fatG == f } == true)
    }
}

/** The coach's "Nutrition" tab on an athlete's detail screen: targets (auto-calculate, editable), adherence and today's log (read-only). */
@HiltViewModel
class CoachNutritionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getTargets: GetNutritionTargetsUseCase,
    private val setTargets: SetNutritionTargetsUseCase,
    private val calculate: CalculateTargetsUseCase,
    private val getLogs: GetAthleteLogsUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val athleteId: String = savedStateHandle["athleteId"] ?: ""

    private val _uiState = MutableStateFlow(CoachNutritionUiState())
    val uiState: StateFlow<CoachNutritionUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = it.saved == null && it.adherence == null, error = null) }
        viewModelScope.launch {
            val today = LocalDate.now(clock)
            val targetsJob = async { getTargets(athleteId) }
            val logsJob = async { getLogs(athleteId, today.minusDays(AdherenceMath.DAYS - 1L), today) }
            val targets = targetsJob.await()
            val logs = logsJob.await()
            val failure = targets.exceptionOrNull() ?: logs.exceptionOrNull()
            val t = targets.getOrNull()
            val l = logs.getOrNull().orEmpty()
            val adherence = if (logs.isSuccess) AdherenceMath.of(l, t, today) else null
            _uiState.update { s ->
                s.copy(
                    isLoading = false,
                    error = failure?.let(UiErrorMessages::of),
                    saved = if (targets.isSuccess) t else s.saved,
                    // fill the fields from the server only until the coach starts typing
                    kcal = if (s.kcal.isEmpty() && t != null) t.kcal.toString() else s.kcal,
                    protein = if (s.protein.isEmpty() && t != null) t.proteinG.toString() else s.protein,
                    carbs = if (s.carbs.isEmpty() && t != null) t.carbsG.toString() else s.carbs,
                    fat = if (s.fat.isEmpty() && t != null) t.fatG.toString() else s.fat,
                    adherence = adherence ?: s.adherence,
                    bars = adherence?.let(::barsOf) ?: s.bars,
                    todayLogs = if (logs.isSuccess) l.filter { it.eatenOn == today } else s.todayLogs,
                )
            }
        }
    }

    fun onFieldChange(kcal: String? = null, protein: String? = null, carbs: String? = null, fat: String? = null) =
        _uiState.update {
            it.copy(
                kcal = kcal ?: it.kcal, protein = protein ?: it.protein, carbs = carbs ?: it.carbs, fat = fat ?: it.fat,
                saveMessage = null,
            )
        }

    /** [weightKg] is only used when the athlete has no logged weight (the coach types one in to calculate). */
    fun onAutoCalculate(weightKg: Double? = null) {
        _uiState.update { it.copy(isCalculating = true, calcMessage = null, saveMessage = null) }
        viewModelScope.launch {
            when (val r = calculate(athleteId, weightKg)) {
                is TargetsCalculation.Ready -> _uiState.update {
                    val t = r.calculation.targets
                    it.copy(
                        isCalculating = false, calculation = r.calculation, calcNeedsWeight = false,
                        kcal = t.kcal.toString(), protein = t.proteinG.toString(), carbs = t.carbsG.toString(), fat = t.fatG.toString(),
                    )
                }
                TargetsCalculation.NeedsWeight -> _uiState.update {
                    it.copy(isCalculating = false, calcNeedsWeight = true, calcMessage = "No weight logged yet. Enter a weight to calculate.")
                }
                TargetsCalculation.NeedsProfile -> _uiState.update {
                    it.copy(isCalculating = false, calcMessage = "The athlete hasn't finished their profile (height, birth date, goal).")
                }
                is TargetsCalculation.Failed -> _uiState.update { it.copy(isCalculating = false, calcMessage = UiErrorMessages.of(r.error)) }
            }
        }
    }

    fun onSave() {
        val t = _uiState.value.parsed()
        if (t == null) {
            _uiState.update { it.copy(saveMessage = "Check the numbers (calories 800-6000)") }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveMessage = null) }
        viewModelScope.launch {
            setTargets(athleteId, t).fold(
                onSuccess = { _uiState.update { s -> s.copy(isSaving = false, saved = t, saveMessage = "Saved", adherence = s.adherence?.copy(targets = t), bars = s.adherence?.copy(targets = t)?.let(::barsOf)) } },
                onFailure = { e -> _uiState.update { s -> s.copy(isSaving = false, saveMessage = UiErrorMessages.of(e)) } },
            )
        }
    }

    private fun barsOf(a: Adherence): AdherenceBars {
        val target = a.targets?.kcal?.toFloat()
        val max = maxOf(a.days.maxOfOrNull { it.macros.kcal.toFloat() } ?: 0f, (target ?: 0f) * 1.25f, 1f)
        val description = "Calories per day for the last 7 days" + (target?.let { ", target ${it.toInt()}" } ?: "") + ". " +
            a.days.joinToString(", ") { "${it.date.dayOfWeek.name.take(3).lowercase()} ${Math.round(it.macros.kcal)}" }
        return AdherenceBars(
            bars = a.days.map { (it.macros.kcal.toFloat() / max).coerceIn(0f, 1f) },
            labels = a.days.map { it.date.dayOfWeek.name.take(1) },
            targetLine = target?.let { (it / max).coerceIn(0f, 1f) },
            description = description,
        )
    }
}
