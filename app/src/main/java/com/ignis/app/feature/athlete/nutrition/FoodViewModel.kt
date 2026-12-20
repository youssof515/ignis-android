package com.ignis.app.feature.athlete.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.nutrition.DaySummary
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.LogBook
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.repository.FoodLogStore
import com.ignis.app.domain.usecase.CalculateTargetsUseCase
import com.ignis.app.domain.usecase.CopyMealUseCase
import com.ignis.app.domain.usecase.DeleteFoodLogUseCase
import com.ignis.app.domain.usecase.EditFoodLogUseCase
import com.ignis.app.domain.usecase.FoodLogRules
import com.ignis.app.domain.usecase.FoodLogUploader
import com.ignis.app.domain.usecase.GetMyCoachUseCase
import com.ignis.app.domain.usecase.GetNutritionTargetsUseCase
import com.ignis.app.domain.usecase.LoadFoodLogsUseCase
import com.ignis.app.domain.usecase.LogWeightUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SetNutritionTargetsUseCase
import com.ignis.app.domain.usecase.TargetsCalculation
import com.ignis.app.feature.common.UiErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The athlete's Food tab. Logs are saved on the phone first (see FoodLogStore), so the screen works offline; this class only
 * lays the day out (rings, meals) from the saved book.
 */
@HiltViewModel
class FoodViewModel @Inject constructor(
    private val observeAuth: ObserveAuthStateUseCase,
    private val loadLogs: LoadFoodLogsUseCase,
    private val getTargets: GetNutritionTargetsUseCase,
    private val getMyCoach: GetMyCoachUseCase,
    private val editLog: EditFoodLogUseCase,
    private val deleteLog: DeleteFoodLogUseCase,
    private val copyMeal: CopyMealUseCase,
    private val calculate: CalculateTargetsUseCase,
    private val setTargets: SetNutritionTargetsUseCase,
    private val logWeight: LogWeightUseCase,
    private val store: FoodLogStore,
    private val uploader: FoodLogUploader,
    private val clock: Clock,
    network: com.ignis.app.domain.repository.NetworkMonitor,
) : ViewModel() {

    /** The Scan buttons are disabled offline. */
    val isOnline: StateFlow<Boolean> = network.isOnline

    private val today: LocalDate = LocalDate.now(clock)
    private val _uiState = MutableStateFlow(FoodUiState(date = today, today = today))
    val uiState: StateFlow<FoodUiState> = _uiState.asStateFlow()

    private var userId: String? = null
    private var book: LogBook = LogBook()
    private var loadedFrom: LocalDate = today

    /** Shown the first time and every time the tab is opened again (the worker may have uploaded in the meantime). */
    fun load() {
        viewModelScope.launch {
            val id = userId ?: (observeAuth().first { it !is AuthState.Loading } as? AuthState.SignedIn)?.profile?.id
            if (id == null) {
                _uiState.update { it.copy(isLoading = false, error = "Sign in again") }
                return@launch
            }
            userId = id
            book = store.load(id)
            render(loading = true)
            // Safety net next to WorkManager: try the waiting changes once when the tab opens.
            if (book.hasPending()) {
                uploader(id)
                book = store.load(id)
                render(loading = true)
            }
            val from = today.minusDays(RANGE_DAYS)
            loadedFrom = from
            val loaded = loadLogs(id, from, today)
            book = loaded.book
            _uiState.update { it.copy(error = loaded.error?.let(UiErrorMessages::of)) }
            render(loading = false)
            refreshTargets(id)
        }
    }

    private suspend fun refreshTargets(id: String) {
        getTargets(id).onSuccess { t -> _uiState.update { it.copy(targets = t, targetsKnown = true) }; render(loading = false) }
        getMyCoach().onSuccess { c -> _uiState.update { it.copy(hasCoach = c != null) } }
    }

    fun onPreviousDay() = moveTo(_uiState.value.date.minusDays(1))

    fun onNextDay() {
        if (_uiState.value.canGoNext) moveTo(_uiState.value.date.plusDays(1))
    }

    private fun moveTo(date: LocalDate) {
        _uiState.update { it.copy(date = date, message = null) }
        render(loading = false)
        val id = userId ?: return
        if (date.isBefore(loadedFrom)) {
            viewModelScope.launch {
                val from = date.minusDays(6)
                val loaded = loadLogs(id, from, loadedFrom)
                loadedFrom = from
                book = loaded.book
                render(loading = false)
            }
        }
    }

    fun onDelete(log: FoodLog) = mutate { id -> deleteLog(id, log) }

    fun onEdit(log: FoodLog, grams: Double?, meal: MealType?) = mutate { id -> editLog(id, log, grams = grams, meal = meal) }

    fun onCopyYesterday(meal: MealType) = mutate { id ->
        val date = _uiState.value.date
        copyMeal(id, from = date.minusDays(1), meal = meal, to = date)
    }

    private fun mutate(block: suspend (String) -> Unit) {
        val id = userId ?: return
        viewModelScope.launch {
            block(id)
            book = store.load(id)
            render(loading = false)
        }
    }

    // ------------------------------------------------------------------ "Calculate my targets" (athlete without a coach)

    fun onCalculateMyTargets() {
        val id = userId ?: return
        _uiState.update { it.copy(calc = CalcState.Loading, calcError = null) }
        viewModelScope.launch { applyCalculation(calculate(id)) }
    }

    fun onSubmitWeight(kg: Double?) {
        val id = userId ?: return
        if (kg == null || kg !in 25.0..400.0) {
            _uiState.update { it.copy(calcError = "Enter your weight in kg") }
            return
        }
        _uiState.update { it.copy(calc = CalcState.Loading, calcError = null) }
        viewModelScope.launch {
            logWeight(today, kg).onFailure {
                _uiState.update { s -> s.copy(calc = CalcState.NeedsWeight, calcError = UiErrorMessages.of(it)) }
                return@launch
            }
            applyCalculation(calculate(id, kg))
        }
    }

    private fun applyCalculation(result: TargetsCalculation) {
        _uiState.update {
            when (result) {
                is TargetsCalculation.Ready -> it.copy(calc = CalcState.Confirm(result.calculation), calcError = null)
                TargetsCalculation.NeedsWeight -> it.copy(calc = CalcState.NeedsWeight, calcError = null)
                TargetsCalculation.NeedsProfile -> it.copy(calc = null, calcError = "Finish your profile first (height, birth date, goal).")
                is TargetsCalculation.Failed -> it.copy(calc = null, calcError = UiErrorMessages.of(result.error))
            }
        }
    }

    fun onConfirmTargets() {
        val id = userId ?: return
        val confirm = _uiState.value.calc as? CalcState.Confirm ?: return
        val t = confirm.calculation.targets
        _uiState.update { it.copy(calc = CalcState.Loading) }
        viewModelScope.launch {
            setTargets(id, t).fold(
                onSuccess = {
                    _uiState.update { s -> s.copy(calc = null, targets = t, targetsKnown = true) }
                    render(loading = false)
                },
                onFailure = { e -> _uiState.update { s -> s.copy(calc = null, calcError = UiErrorMessages.of(e)) } },
            )
        }
    }

    fun onDismissCalc() = _uiState.update { it.copy(calc = null, calcError = null) }

    // ------------------------------------------------------------------ layout

    private fun render(loading: Boolean) {
        _uiState.update { s ->
            val dayLogs = book.logsOn(s.date)
            val yesterday = book.logsOn(s.date.minusDays(1))
            s.copy(
                isLoading = loading && book.visible().isEmpty(),
                summary = DaySummary.of(dayLogs, s.targets),
                meals = MealType.entries.map { m -> MealSection(m, dayLogs.filter { it.meal == m }) },
                canEdit = FoodLogRules.canEdit(s.date, today),
                copyable = MealType.entries.filter { m -> yesterday.any { it.meal == m } && dayLogs.none { it.meal == m } }.toSet(),
            )
        }
    }

    companion object {
        const val RANGE_DAYS = 13L
    }
}
