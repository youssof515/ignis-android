package com.ignis.app.feature.athlete.nutrition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.nutrition.CustomFoodDraft
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.nutrition.LogItem
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.usecase.CreateCustomFoodUseCase
import com.ignis.app.domain.usecase.FoodLogRules
import com.ignis.app.domain.usecase.LogFoodUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SearchFoodsUseCase
import com.ignis.app.feature.common.UiErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AddMode { SEARCH, AMOUNT, CUSTOM, QUICK }

data class AddFoodUiState(
    val date: LocalDate,
    val meal: MealType,
    val mode: AddMode = AddMode.SEARCH,
    val query: String = "",
    val results: List<Food> = emptyList(),
    /** true = the list is the athlete's usual foods (empty query), false = search results. */
    val showingRecents: Boolean = true,
    val isSearching: Boolean = false,
    val searchError: String? = null,
    // amount step
    val selected: Food? = null,
    val byServing: Boolean = false,
    val amountText: String = "100",
    // custom food form (values per 100 g)
    val customName: String = "",
    val customKcal: String = "",
    val customProtein: String = "",
    val customCarbs: String = "",
    val customFat: String = "",
    val customServingG: String = "",
    val customServingName: String = "",
    // quick add form (totals)
    val quickName: String = "",
    val quickKcal: String = "",
    val quickProtein: String = "",
    val quickCarbs: String = "",
    val quickFat: String = "",
    val isSaving: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
) {
    val grams: Double?
        get() {
            val n = parseNumber(amountText) ?: return null
            val food = selected ?: return null
            val g = if (byServing && food.servingG != null) n * food.servingG else n
            return g.takeIf { FoodLogRules.validGrams(it) }
        }

    /** What the amount adds up to, shown live under the amount field. */
    val preview: Macros? get() = grams?.let { selected?.macrosFor(it) }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddFoodViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val observeAuth: ObserveAuthStateUseCase,
    private val searchFoods: SearchFoodsUseCase,
    private val logFood: LogFoodUseCase,
    private val createFood: CreateCustomFoodUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddFoodUiState(
            date = savedStateHandle.get<String>("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now(),
            meal = savedStateHandle.get<String>("meal")?.let { MealType.fromServer(it) } ?: MealType.SNACK,
        ),
    )
    val uiState: StateFlow<AddFoodUiState> = _uiState.asStateFlow()

    private val queries = MutableStateFlow("")
    private var userId: String? = null

    init {
        viewModelScope.launch {
            userId = (observeAuth().first { it !is AuthState.Loading } as? AuthState.SignedIn)?.profile?.id
            // empty query: the usual foods right away; typing: wait 300 ms after the last key
            queries.debounce { if (it.trim().length < 2) 0L else SEARCH_DEBOUNCE_MS }.distinctUntilChanged().collectLatest { runSearch(it) }
        }
    }

    private suspend fun runSearch(query: String) {
        val id = userId ?: return
        _uiState.update { it.copy(isSearching = true, searchError = null) }
        searchFoods(id, query).fold(
            onSuccess = { foods -> _uiState.update { it.copy(results = foods, isSearching = false, showingRecents = query.trim().length < 2) } },
            onFailure = { e -> _uiState.update { it.copy(isSearching = false, searchError = UiErrorMessages.of(e)) } },
        )
    }

    fun onQueryChange(text: String) {
        _uiState.update { it.copy(query = text) }
        queries.value = text
    }

    fun onPick(food: Food) = _uiState.update {
        it.copy(mode = AddMode.AMOUNT, selected = food, byServing = food.servingG != null, amountText = if (food.servingG != null) "1" else "100", error = null)
    }

    fun onAmountChange(text: String) = _uiState.update { it.copy(amountText = text) }

    fun onToggleServing(byServing: Boolean) = _uiState.update {
        val food = it.selected
        if (food?.servingG == null) it else it.copy(byServing = byServing, amountText = if (byServing) "1" else fmtG(food.servingG))
    }

    fun onBack(): Boolean {
        val mode = _uiState.value.mode
        if (mode == AddMode.SEARCH) return false
        _uiState.update { it.copy(mode = AddMode.SEARCH, error = null) }
        return true
    }

    fun onOpenCustom() = _uiState.update { it.copy(mode = AddMode.CUSTOM, customName = it.query.trim(), error = null) }
    fun onOpenQuick() = _uiState.update { it.copy(mode = AddMode.QUICK, error = null) }

    fun onCustomChange(name: String? = null, kcal: String? = null, protein: String? = null, carbs: String? = null, fat: String? = null, servingG: String? = null, servingName: String? = null) =
        _uiState.update {
            it.copy(
                customName = name ?: it.customName, customKcal = kcal ?: it.customKcal, customProtein = protein ?: it.customProtein,
                customCarbs = carbs ?: it.customCarbs, customFat = fat ?: it.customFat,
                customServingG = servingG ?: it.customServingG, customServingName = servingName ?: it.customServingName,
            )
        }

    fun onQuickChange(name: String? = null, kcal: String? = null, protein: String? = null, carbs: String? = null, fat: String? = null) =
        _uiState.update {
            it.copy(
                quickName = name ?: it.quickName, quickKcal = kcal ?: it.quickKcal, quickProtein = protein ?: it.quickProtein,
                quickCarbs = carbs ?: it.quickCarbs, quickFat = fat ?: it.quickFat,
            )
        }

    fun onCreateCustom() {
        val id = userId ?: return
        val s = _uiState.value
        val draft = CustomFoodDraft(
            name = s.customName,
            kcal100g = parseNumber(s.customKcal) ?: return fail("Enter the calories per 100 g"),
            protein100g = parseNumber(s.customProtein) ?: 0.0,
            carbs100g = parseNumber(s.customCarbs) ?: 0.0,
            fat100g = parseNumber(s.customFat) ?: 0.0,
            servingG = parseNumber(s.customServingG),
            servingName = s.customServingName.trim().ifBlank { null },
        )
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            createFood(id, draft).fold(
                onSuccess = { food -> _uiState.update { it.copy(isSaving = false) }; onPick(food) },
                onFailure = { e -> _uiState.update { it.copy(isSaving = false, error = if (e is com.ignis.app.domain.nutrition.NutritionException && e.error == com.ignis.app.domain.nutrition.NutritionError.REJECTED) "Check the name (2-80 letters) and the numbers" else UiErrorMessages.of(e)) } },
            )
        }
    }

    fun onAdd() {
        val id = userId ?: return
        val s = _uiState.value
        val item: LogItem = when (s.mode) {
            AddMode.AMOUNT -> LogItem.OfFood(s.selected ?: return, s.grams ?: return fail("Enter an amount between 1 and 3000 g"))
            AddMode.QUICK -> {
                val m = Macros(
                    kcal = parseNumber(s.quickKcal) ?: return fail("Enter the calories"),
                    proteinG = parseNumber(s.quickProtein) ?: 0.0,
                    carbsG = parseNumber(s.quickCarbs) ?: 0.0,
                    fatG = parseNumber(s.quickFat) ?: 0.0,
                )
                if (!FoodLogRules.validQuick(m)) return fail("Calories 0-5000, each macro 0-500 g")
                LogItem.Quick(s.quickName, m)
            }
            else -> return
        }
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val saved = logFood(id, s.date, s.meal, listOf(item))
            _uiState.update { if (saved.isEmpty()) it.copy(isSaving = false, error = "Can't add to this day") else it.copy(isSaving = false, done = true) }
        }
    }

    private fun fail(message: String) {
        _uiState.update { it.copy(error = message) }
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}
