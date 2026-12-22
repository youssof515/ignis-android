package com.ignis.app.feature.athlete.nutrition.scan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.nutrition.LogItem
import com.ignis.app.domain.nutrition.LogSource
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.repository.NetworkMonitor
import com.ignis.app.domain.scan.ReviewItem
import com.ignis.app.domain.scan.ScanError
import com.ignis.app.domain.scan.ScanException
import com.ignis.app.domain.scan.ScanTotals
import com.ignis.app.domain.usecase.AcceptScanConsentUseCase
import com.ignis.app.domain.usecase.GetScanConsentUseCase
import com.ignis.app.domain.usecase.GetScansLeftUseCase
import com.ignis.app.domain.usecase.LogFoodUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.ScanFoodUseCase
import com.ignis.app.domain.usecase.SearchFoodsUseCase
import com.ignis.app.feature.athlete.nutrition.parseNumber
import com.ignis.app.feature.common.UiErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** CHECKING = reading the consent; CONSENT = the consent screen; PICK = camera / gallery; LOADING = the AI is looking; REVIEW = edit and log. */
enum class ScanStep { CHECKING, CONSENT, PICK, LOADING, REVIEW }

data class ScanUiState(
    val date: LocalDate,
    val meal: MealType,
    val step: ScanStep = ScanStep.CHECKING,
    val online: Boolean = true,
    /** null until my_scans_left (or a scan) answered. */
    val scansLeft: Int? = null,
    val items: List<ReviewItem> = emptyList(),
    /** Friendly text for the current step (never server text). */
    val error: String? = null,
    val errorKind: ScanError? = null,
    val isBusy: Boolean = false,
    /** The food search used to swap a row's food or add a row: null = closed, else the row key or [NEW_ROW]. */
    val picking: String? = null,
    val query: String = "",
    val results: List<Food> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    /** "Not now" on the consent screen: leave without sending anything. */
    val declined: Boolean = false,
    /** Logged: back to the Food tab. */
    val done: Boolean = false,
) {
    val totals: Macros get() = ScanTotals.of(items)
    val canLog: Boolean get() = ScanTotals.canLog(items) && !isBusy
    val canScan: Boolean get() = online && scansLeft != 0 && !isBusy

    companion object {
        const val NEW_ROW = "new"
    }
}

/**
 * The meal scanner. Nothing is sent before the consent is accepted ("Not now" leaves without a request), nothing is logged
 * before the athlete taps "Log N items" on the review, and the photo is never kept (see ScanFoodUseCase / ScanCameraFiles).
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class ScanViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val observeAuth: ObserveAuthStateUseCase,
    private val getConsent: GetScanConsentUseCase,
    private val acceptConsent: AcceptScanConsentUseCase,
    private val getScansLeft: GetScansLeftUseCase,
    private val scanFood: ScanFoodUseCase,
    private val searchFoods: SearchFoodsUseCase,
    private val logFood: LogFoodUseCase,
    network: NetworkMonitor,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ScanUiState(
            date = savedStateHandle.get<String>("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now(),
            meal = savedStateHandle.get<String>("meal")?.let { MealType.fromServer(it) } ?: MealType.SNACK,
            online = network.isOnline.value,
        ),
    )
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var userId: String? = null
    private var scanJob: Job? = null
    private var manualRows = 0
    private val queries = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch { network.isOnline.collect { online -> _uiState.update { it.copy(online = online) } } }
        viewModelScope.launch {
            userId = (observeAuth().first { it !is AuthState.Loading } as? AuthState.SignedIn)?.profile?.id
            checkConsent()
        }
        viewModelScope.launch {
            queries.debounce { q -> if (q == null || q.trim().length < 2) 0L else SEARCH_DEBOUNCE_MS }
                .distinctUntilChanged()
                .collectLatest { q -> if (q != null) runSearch(q) }
        }
    }

    // ------------------------------------------------------------------ consent

    fun checkConsent() {
        // Back from the camera after the activity / the app was recreated: the photo is already being scanned (or
        // reviewed), and the start-up check must not send the screen back to "pick". The server checks the consent anyway.
        if (photoInFlight()) return
        _uiState.update { it.copy(step = ScanStep.CHECKING, error = null, errorKind = null) }
        viewModelScope.launch {
            getConsent().fold(
                onSuccess = { accepted ->
                    when {
                        photoInFlight() -> Unit
                        accepted -> toPick()
                        else -> _uiState.update { it.copy(step = ScanStep.CONSENT) }
                    }
                },
                onFailure = { e -> if (!photoInFlight()) showError(ScanStep.CHECKING, e) },
            )
        }
    }

    private fun photoInFlight(): Boolean = scanJob?.isActive == true || _uiState.value.step == ScanStep.REVIEW

    fun onAcceptConsent() {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            acceptConsent().fold(
                onSuccess = { _uiState.update { it.copy(isBusy = false) }; toPick() },
                onFailure = { e -> _uiState.update { it.copy(isBusy = false) }; showError(ScanStep.CONSENT, e) },
            )
        }
    }

    /** "Not now": no request is sent. */
    fun onNotNow() = _uiState.update { it.copy(declined = true) }

    private suspend fun toPick() {
        _uiState.update { it.copy(step = ScanStep.PICK, error = null, errorKind = null) }
        getScansLeft().onSuccess { left -> _uiState.update { it.copy(scansLeft = left) } }
    }

    // ------------------------------------------------------------------ scan

    /**
     * The camera app is about to write into [uri]. Kept in the saved state, not in the composable: the activity (with
     * "Don't keep activities") or the whole app (low memory, common on the A12) can be killed while the camera is open.
     */
    fun onCameraStarted(uri: String) {
        savedStateHandle[KEY_CAMERA_URI] = uri
    }

    /** The camera app is back; [saved] = the athlete kept a photo. The pending uri comes from the saved state. */
    fun onCameraResult(saved: Boolean) {
        val uri = savedStateHandle.remove<String>(KEY_CAMERA_URI)
        onPhoto(if (saved) uri else null)
    }

    /** The camera / Photo Picker result; null = the athlete backed out. */
    fun onPhoto(uri: String?) {
        if (uri == null || !_uiState.value.online) return
        _uiState.update { it.copy(step = ScanStep.LOADING, error = null, errorKind = null) }
        scanJob = viewModelScope.launch {
            scanFood(uri).fold(
                onSuccess = { outcome ->
                    _uiState.update { it.copy(step = ScanStep.REVIEW, items = outcome.items, scansLeft = outcome.scansLeft) }
                },
                onFailure = { e ->
                    val kind = (e as? ScanException)?.error
                    when (kind) {
                        ScanError.CONSENT_REQUIRED -> showError(ScanStep.CONSENT, e)
                        ScanError.DAILY_LIMIT -> {
                            _uiState.update { it.copy(scansLeft = 0) }
                            showError(ScanStep.PICK, e)
                        }
                        else -> showError(ScanStep.PICK, e)
                    }
                },
            )
        }
    }

    /** Stops waiting. If the photo already reached the server the scan may still count (the server can't know we left). */
    fun onCancelScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { it.copy(step = ScanStep.PICK, error = null, errorKind = null) }
    }

    /** Back from the review to take another photo (the rows are dropped). */
    fun onScanAgain() = _uiState.update { it.copy(step = ScanStep.PICK, items = emptyList(), error = null, errorKind = null, picking = null) }

    // ------------------------------------------------------------------ review

    fun onGramsChange(key: String, text: String) = updateRow(key) { it.copy(grams = parseNumber(text)) }

    fun onRemove(key: String) = _uiState.update { s -> s.copy(items = s.items.filterNot { it.key == key }) }

    fun onOpenSwap(key: String) = openPicker(key)

    fun onOpenAdd() = openPicker(ScanUiState.NEW_ROW)

    fun onClosePicker() {
        queries.value = null
        _uiState.update { it.copy(picking = null, query = "", results = emptyList(), searchError = null) }
    }

    fun onQueryChange(text: String) {
        _uiState.update { it.copy(query = text) }
        queries.value = text
    }

    /** The athlete picked a food: swap the row's food (grams kept) or add a new row (one serving, else 100 g). */
    fun onPickFood(food: Food) {
        val target = _uiState.value.picking ?: return
        if (target == ScanUiState.NEW_ROW) {
            manualRows += 1
            val row = ReviewItem("manual-$manualRows", null, food, food.servingG ?: 100.0, chip = null)
            _uiState.update { it.copy(items = it.items + row) }
        } else {
            updateRow(target) { it.copy(food = food, chip = null) }
        }
        onClosePicker()
    }

    fun onLog() {
        val id = userId ?: return
        val s = _uiState.value
        if (!ScanTotals.canLog(s.items)) return
        val items = s.items.map { LogItem.OfFood(it.food!!, it.grams!!) }
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            val saved = logFood(id, s.date, s.meal, items, LogSource.SCAN)
            _uiState.update {
                if (saved.isEmpty()) it.copy(isBusy = false, error = "Can't add to this day") else it.copy(isBusy = false, done = true)
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun openPicker(target: String) {
        _uiState.update { it.copy(picking = target, query = "", results = emptyList(), searchError = null) }
        queries.value = ""
    }

    private suspend fun runSearch(query: String) {
        val id = userId ?: return
        _uiState.update { it.copy(isSearching = true, searchError = null) }
        searchFoods(id, query).fold(
            onSuccess = { foods -> _uiState.update { it.copy(results = foods, isSearching = false) } },
            onFailure = { e -> _uiState.update { it.copy(isSearching = false, searchError = UiErrorMessages.of(e)) } },
        )
    }

    private fun updateRow(key: String, change: (ReviewItem) -> ReviewItem) =
        _uiState.update { s -> s.copy(items = s.items.map { if (it.key == key) change(it) else it }) }

    private fun showError(step: ScanStep, e: Throwable) {
        val kind = (e as? ScanException)?.error ?: ScanError.UNKNOWN
        _uiState.update { it.copy(step = step, error = ScanMessages.of(kind), errorKind = kind) }
    }

    /**
     * The camera's temporary file never outlives the screen. Done here and not in the composable: the activity is
     * often recreated while the camera app is open (seen on the A12), and that must not delete the new photo.
     * Skipped while a camera photo is pending: then the activity was destroyed with the camera open ("Don't keep
     * activities") and the photo is handed to the next ViewModel through the saved state. Leftovers: app start.
     */
    override fun onCleared() {
        if (savedStateHandle.get<String>(KEY_CAMERA_URI) == null) scanFood.discardPhotos()
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val KEY_CAMERA_URI = "scan_camera_uri"
    }
}

/** One friendly sentence per failure (the server's own text is never shown). */
object ScanMessages {
    const val OFFLINE = "Scanning needs internet."

    fun of(error: ScanError): String = when (error) {
        ScanError.CONSENT_REQUIRED -> "Please accept AI food scanning first."
        ScanError.ATHLETES_ONLY -> "The food scanner is for athletes only."
        ScanError.DAILY_LIMIT -> "You've used all 10 scans for today. Add food by search, or scan again tomorrow."
        ScanError.AI_UNAVAILABLE -> "The scanner couldn't read this photo. Try again, or add the food by search. This scan wasn't counted."
        ScanError.AI_BUSY -> "The scanner is busy, try again in a minute"
        ScanError.TIMEOUT -> "The scanner took too long. Try again."
        ScanError.NOT_CONFIGURED -> "The scanner isn't available right now. Add the food by search."
        ScanError.TOO_LARGE -> "This photo is too large. Try another one."
        ScanError.BAD_PHOTO -> "Couldn't read this photo. Try another one."
        ScanError.SIGNED_OUT -> "Sign in again to use the scanner."
        ScanError.NETWORK -> OFFLINE
        ScanError.MALFORMED -> "Something went wrong reading the result. Try again."
        ScanError.UNKNOWN -> "Something went wrong. Try again."
    }
}
