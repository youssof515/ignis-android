package com.ignis.app.feature.athlete.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.common.safeWarn
import com.ignis.app.data.exercise.ExerciseMediaRepository
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.LastPerformance
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.WeightSuggestion
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.repository.WorkoutDraftStore
import com.ignis.app.domain.training.JustFinishedWorkout
import com.ignis.app.domain.training.TrainingSummaries
import com.ignis.app.domain.usecase.FinishResult
import com.ignis.app.domain.usecase.FinishWorkoutUseCase
import com.ignis.app.domain.usecase.GetAssignedProgramUseCase
import com.ignis.app.domain.usecase.GetLastPerformanceUseCase
import com.ignis.app.domain.usecase.GetMySessionsUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.ProgramSchedule
import com.ignis.app.domain.usecase.ProgramToday
import com.ignis.app.domain.usecase.StartWorkoutUseCase
import com.ignis.app.domain.usecase.SuggestNextWeightUseCase
import com.ignis.app.domain.usecase.WorkoutDraftEdits
import com.ignis.app.domain.usecase.durationMinutes
import com.ignis.app.domain.model.RestMath
import com.ignis.app.domain.model.restStatus
import com.ignis.app.domain.model.restLabel
import com.ignis.app.domain.model.RestSummary
import com.ignis.app.domain.model.ProgramGoal
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the Workout screen is. */
enum class WorkoutPhase { LOADING, START, RESUME_PROMPT, ACTIVE, ERROR }

data class WorkoutStartOptions(
    val assigned: AssignedProgram? = null,
    val today: ProgramToday? = null,
) {
    val todayDay: ProgramDay? get() = (today as? ProgramToday.Training)?.day
    val isRestDay: Boolean get() = today is ProgramToday.Rest
}

/** The finish sheet ("Summary"): what the athlete is about to save. */
data class FinishSummary(
    val durationMinutes: Int,
    val sets: Int,
    val volumeKg: Double,
    val prs: List<String>,
    /** "Avg rest 1:12 (planned 1:30) · 3 short", or null when no rest was recorded. */
    val restHeader: String? = null,
    /** "Dumbbell curl · set 2 · rest 1:35 · ✓ ok" per set with a recorded rest. */
    val restLines: List<String> = emptyList(),
)

data class WorkoutUiState(
    val phase: WorkoutPhase = WorkoutPhase.LOADING,
    val draft: WorkoutDraft? = null,
    val gender: Gender? = null,
    val start: WorkoutStartOptions = WorkoutStartOptions(),
    /** slug -> exercise (thumbnails, groups) */
    val exercises: Map<String, Exercise> = emptyMap(),
    /** slug -> picture path for this gender */
    val thumbnails: Map<String, String> = emptyMap(),
    /** exerciseId -> earlier sessions, newest first */
    val last: Map<String, List<LastPerformance>> = emptyMap(),
    val suggestions: Map<String, WeightSuggestion> = emptyMap(),
    val finishSummary: FinishSummary? = null,
    val isSaving: Boolean = false,
    val confirmDiscard: Boolean = false,
    /** Short message under the top bar ("Log at least one set", "Saved on phone · will upload"). */
    val message: String? = null,
    /** Set when the workout is saved (uploaded or pending): the screen opens Celebrate. */
    val finishedNav: Boolean = false,
    val loadError: String? = null,
    /** After a rest ends: scroll the workout to this exercise (consumed by the screen). */
    val scrollToExercise: Int? = null,
    /** A finished workout the server refused: the start screen shows "Couldn't upload: tap to review". */
    val hasRejectedWorkout: Boolean = false,
)

@HiltViewModel
class WorkoutViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val observeAuth: ObserveAuthStateUseCase,
    private val getAssigned: GetAssignedProgramUseCase,
    private val getLast: GetLastPerformanceUseCase,
    private val getMySessions: GetMySessionsUseCase,
    private val suggest: SuggestNextWeightUseCase,
    private val startWorkout: StartWorkoutUseCase,
    private val finishWorkout: FinishWorkoutUseCase,
    private val drafts: WorkoutDraftStore,
    private val exerciseRepository: ExerciseRepository,
    private val media: ExerciseMediaRepository,
    private val records: com.ignis.app.domain.usecase.RecordsTracker,
    private val clock: Clock,
) : ViewModel() {

    /** Day to start at once (Today's "Start workout"); -1 = show the start choices. */
    private val autoStartDay: Int = savedStateHandle["dayIndex"] ?: -1

    private val _uiState = MutableStateFlow(WorkoutUiState())
    val uiState: StateFlow<WorkoutUiState> = _uiState.asStateFlow()

    private var userId: String? = null

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val profile = (observeAuth().first { it !is AuthState.Loading } as? AuthState.SignedIn)?.profile
            if (profile == null) {
                _uiState.update { it.copy(phase = WorkoutPhase.ERROR, loadError = "Sign in again") }
                return@launch
            }
            userId = profile.id
            viewModelScope.launch { runCatching { records.refresh(profile.id) } } // keeps the cached records fresh for the next finish
            _uiState.update { it.copy(gender = profile.gender) }

            // A workout finished offline is uploaded first (same client_id: never twice).
            finishWorkout.retryPending(profile.id)

            val assigned = getAssigned().getOrNull()
            val today = assigned?.let { ProgramSchedule.today(it.program, it.assignment.startDate, LocalDate.now(clock)) }
            _uiState.update { it.copy(start = WorkoutStartOptions(assigned, today)) }

            val draft = drafts.load(profile.id)
            when {
                draft != null && !draft.isPendingUpload -> {
                    prepare(draft)
                    _uiState.update { it.copy(phase = WorkoutPhase.RESUME_PROMPT, draft = draft) }
                }
                draft != null && draft.uploadRejected -> _uiState.update { it.copy(phase = WorkoutPhase.START, hasRejectedWorkout = true) }
                draft != null -> _uiState.update { it.copy(phase = WorkoutPhase.START, message = PENDING_MESSAGE) }
                autoStartDay > 0 -> startDay(autoStartDay)
                else -> _uiState.update { it.copy(phase = WorkoutPhase.START) }
            }
        }
    }

    /** Thumbnails, exercises, "last" and suggestions for the exercises of [draft]. */
    private suspend fun prepare(draft: WorkoutDraft) {
        val library = runCatching { exerciseRepository.all() }.getOrDefault(emptyList())
        val bySlug = library.associateBy { it.slug }
        val gender = _uiState.value.gender
        val thumbs = draft.exercises.mapNotNull { e -> media.mediaFor(e.slug, gender)?.thumbnail?.let { e.slug to it } }.toMap()
        val last = loadLast(draft.exercises.map { it.exerciseId }.distinct())
        val suggestions = draft.exercises.mapNotNull { e ->
            suggest(ExerciseGroup.fromServer(e.group), e.repsMin, e.repsMax, last[e.exerciseId].orEmpty())?.let { e.exerciseId to it }
        }.toMap()
        _uiState.update { it.copy(exercises = bySlug, thumbnails = thumbs, last = it.last + last, suggestions = it.suggestions + suggestions) }
    }

    private suspend fun loadLast(ids: List<String>): Map<String, List<LastPerformance>> = kotlinx.coroutines.coroutineScope {
        ids.map { id -> async { id to getLast(id).getOrDefault(emptyList()) } }.awaitAll().toMap()
    }

    // ------------------------------------------------------------------ start / resume

    fun onStartDay(dayIndex: Int) {
        viewModelScope.launch { startDay(dayIndex) }
    }

    private suspend fun startDay(dayIndex: Int) {
        val uid = userId ?: return
        val assigned = _uiState.value.start.assigned
        val day = assigned?.program?.days?.firstOrNull { it.dayIndex == dayIndex }
        if (assigned == null || day == null) {
            _uiState.update { it.copy(phase = WorkoutPhase.START) }
            return
        }
        _uiState.update { it.copy(phase = WorkoutPhase.LOADING) }
        val last = loadLast(day.exercises.map { it.exercise.id })
        // With history: the suggested weight. Without: no entry, so the sets start blank.
        val weights = day.exercises.mapNotNull { pe ->
            val s = suggest(pe.exercise.group, pe.repsMin, pe.repsMax, last[pe.exercise.id].orEmpty())
            val w = s?.weightKg ?: last[pe.exercise.id]?.firstOrNull()?.sets?.maxOfOrNull { it.weightKg }
            w?.let { pe.exercise.id to it }
        }.toMap()
        val title = day.title.ifBlank { "Day ${day.dayIndex}" }
        val draft = startWorkout(uid, title, clock.millis(), assigned.assignment.id, day, weights)
        save(draft)
        prepare(draft)
        _uiState.update { it.copy(phase = WorkoutPhase.ACTIVE, draft = draft, message = null) }
    }

    fun onStartEmpty() {
        val uid = userId ?: return
        viewModelScope.launch {
            val draft = startWorkout.empty(uid, clock.millis())
            save(draft)
            _uiState.update { it.copy(phase = WorkoutPhase.ACTIVE, draft = draft, message = null) }
        }
    }

    /** Tap on "Couldn't upload": the workout opens again so it can be fixed and finished. */
    fun onReviewRejected() {
        val uid = userId ?: return
        viewModelScope.launch {
            val d = finishWorkout.reopenRejected(uid) ?: return@launch
            prepare(d)
            _uiState.update { it.copy(phase = WorkoutPhase.ACTIVE, draft = d, hasRejectedWorkout = false, message = null) }
        }
    }

    fun onResume() = _uiState.update { it.copy(phase = WorkoutPhase.ACTIVE) }
    fun onDiscardRequest() = _uiState.update { it.copy(confirmDiscard = true) }
    fun onDiscardDismissed() = _uiState.update { it.copy(confirmDiscard = false) }

    fun onDiscardConfirmed() {
        val uid = userId ?: return
        viewModelScope.launch {
            drafts.clear(uid)
            _uiState.update { it.copy(confirmDiscard = false, draft = null, phase = WorkoutPhase.START, message = null, hasRejectedWorkout = false) }
        }
    }

    // ------------------------------------------------------------------ editing (every change is saved)

    private fun edit(block: (WorkoutDraft) -> WorkoutDraft) {
        val current = _uiState.value.draft ?: return
        val next = block(current)
        _uiState.update { it.copy(draft = next, message = null) }
        viewModelScope.launch { save(next) }
    }

    private suspend fun save(draft: WorkoutDraft) {
        runCatching { drafts.save(draft) }.onFailure { safeWarn("draft save failed", it) }
    }

    fun onWeightStep(ex: Int, set: Int, deltaKg: Double) = edit { WorkoutDraftEdits.stepWeight(it, ex, set, deltaKg) }
    fun onBodyweight(ex: Int, set: Int) = edit { WorkoutDraftEdits.bodyweight(it, ex, set) }

    fun onWeightTyped(ex: Int, set: Int, text: String) {
        val kg = text.trim().replace(',', '.').toDoubleOrNull() ?: return
        edit { WorkoutDraftEdits.editSet(it, ex, set, weightKg = kg) }
    }

    fun onRepsStep(ex: Int, set: Int, delta: Int) = edit { d ->
        val r = d.exercises.getOrNull(ex)?.sets?.getOrNull(set)?.reps ?: return@edit d
        WorkoutDraftEdits.editSet(d, ex, set, reps = r + delta)
    }

    fun onRpe(ex: Int, set: Int, rpe: Double?) = edit { WorkoutDraftEdits.editSet(it, ex, set, rpe = rpe, clearRpe = rpe == null) }
    fun onFailedToggle(ex: Int, set: Int, failed: Boolean) = edit { WorkoutDraftEdits.editSet(it, ex, set, failed = failed) }
    fun onDone(ex: Int, set: Int) {
        val d = _uiState.value.draft ?: return
        if (!WorkoutDraftEdits.canLog(d, ex, set)) {
            _uiState.update { it.copy(message = BLANK_WEIGHT_MESSAGE) }
            return
        }
        edit { WorkoutDraftEdits.logSet(it, ex, set, clock.millis()) }
    }
    fun onUndo(ex: Int, set: Int) = edit { WorkoutDraftEdits.undoSet(it, ex, set) }
    fun onAddSet(ex: Int) = edit { WorkoutDraftEdits.addSet(it, ex) }
    fun onRemoveSet(ex: Int, set: Int) = edit { WorkoutDraftEdits.removeSet(it, ex, set) }
    fun onSkip(ex: Int, skipped: Boolean) = edit { WorkoutDraftEdits.setSkipped(it, ex, skipped) }
    fun onStartRest() = edit { WorkoutDraftEdits.startRest(it, clock.millis()) }
    fun onSkipRest() = edit { WorkoutDraftEdits.skipRest(it) }
    /** The countdown reached 0: close the rest and scroll the workout to the next set. */
    fun onRestFinished(endedAtMs: Long) {
        val d = _uiState.value.draft ?: return
        if (d.restEndsAtMs != endedAtMs) return
        val next = WorkoutDraftEdits.nextSet(d, d.restAfterExercise ?: 0, d.restAfterSet ?: -1)
        edit { WorkoutDraftEdits.restFinished(it, endedAtMs) }
        _uiState.update { it.copy(scrollToExercise = next?.first) }
    }
    fun onAddRest() = edit { WorkoutDraftEdits.addRest(it, 15, clock.millis()) }
    fun onRemoveRest() = edit { WorkoutDraftEdits.addRest(it, -15, clock.millis()) }
    fun onMinimizeRest() = edit { WorkoutDraftEdits.minimizeRest(it) }
    fun onReopenRest() = edit { WorkoutDraftEdits.reopenRest(it) }
    fun onScrolled() = _uiState.update { it.copy(scrollToExercise = null) }

    /** From the exercise picker (pick mode returns a slug). */
    fun onExercisePicked(slug: String) {
        viewModelScope.launch {
            val e = exerciseRepository.bySlug(slug) ?: runCatching { exerciseRepository.all() }.getOrNull()?.firstOrNull { it.slug == slug } ?: return@launch
            val last = loadLast(listOf(e.id))
            val s = suggest(e.group, 8, 12, last[e.id].orEmpty())
            edit { WorkoutDraftEdits.addExercise(it, e, s?.weightKg) }
            _uiState.value.draft?.let { prepare(it) }
        }
    }

    // ------------------------------------------------------------------ finish

    fun onFinishRequest() {
        val d = _uiState.value.draft ?: return
        if (d.doneSets == 0) {
            _uiState.update { it.copy(message = "Log at least one set (tap ✓) before finishing") }
            return
        }
        _uiState.update { it.copy(finishSummary = summaryOf(d)) }
    }

    fun onFinishDismissed() = _uiState.update { it.copy(finishSummary = null) }

    private fun summaryOf(d: WorkoutDraft): FinishSummary {
        val prs = d.exercises.filterNot { it.skipped }.mapNotNull { e ->
            val top = e.sets.filter { it.done && !it.failed }.mapNotNull { it.weightKg }.maxOrNull() ?: return@mapNotNull null
            val before = _uiState.value.last[e.exerciseId].orEmpty().flatMap { it.sets }.maxOfOrNull { it.weightKg } ?: return@mapNotNull null
            if (top > before) "${e.name}: ${SuggestNextWeightUseCase.kg(top)} kg" else null
        }
        val logged = RestMath.loggedSets(d)
        val names = d.exercises.associate { it.exerciseId to it.name }
        val restLines = logged.mapNotNull { s ->
            restLabel(s.restSeconds, s.restStatus)?.let { "${names[s.exerciseId].orEmpty()} · set ${s.setIndex} · $it" }
        }
        val rest = RestSummary.of(logged)
        return FinishSummary(durationMinutes(d.startedAtMs, clock.millis()), d.doneSets, d.volumeKg, prs, rest.label.takeIf { rest.hasData }, restLines)
    }

    fun onFinishConfirmed() {
        val d = _uiState.value.draft ?: return
        val uid = userId ?: return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val now = clock.millis()
            // Compared with the records known BEFORE this workout (cached copy, so it works offline); no cache = no cards.
            val recordSets = RestMath.loggedSets(d).map { com.ignis.app.domain.progress.RecordSet(it.exerciseId, it.weightKg, it.reps, it.failed) }
            val newRecords = runCatching { records.detect(uid, recordSets, d.exercises.associate { e -> e.exerciseId to e.name }) }.getOrDefault(emptyList())
            val result = finishWorkout(d, now).getOrNull()
            if (result == null) {
                _uiState.update { it.copy(isSaving = false, finishSummary = null, message = "Log at least one set (tap ✓) before finishing") }
                return@launch
            }
            val pending = result !is FinishResult.Uploaded
            JustFinishedWorkout.set(uid, celebrate(d, now, pending).copy(newRecords = newRecords), pending)
            _uiState.update {
                it.copy(
                    isSaving = false, finishSummary = null, draft = null, finishedNav = true,
                    message = if (result == FinishResult.Pending) PENDING_MESSAGE else null,
                    hasRejectedWorkout = result == FinishResult.Rejected,
                )
            }
            // Keep the cached records current (survives this screen closing): the server's numbers after an upload, otherwise fold this workout in locally.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runCatching { kotlinx.coroutines.withTimeoutOrNull(10_000) { if (result is FinishResult.Uploaded) records.refresh(uid) else records.applyLocally(uid, recordSets) } }
            }
        }
    }

    fun onFinishedNavDone() = _uiState.update { it.copy(finishedNav = false, phase = WorkoutPhase.START) }

    /** Celebrate's data: this workout + the rest of this week (when the server answers), on the real formula. */
    private suspend fun celebrate(d: WorkoutDraft, nowMs: Long, pending: Boolean): com.ignis.app.domain.training.WorkoutSummary {
        val zone = clock.zone
        val weekStart = LocalDate.now(clock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val from = weekStart.atStartOfDay(zone).toInstant()
        val server = getMySessions(from, from.plusSeconds(7 * 86_400L)).getOrDefault(emptyList())
        val thisOne = WorkoutSession(
            id = d.clientId,
            athleteId = d.userId,
            title = d.title,
            startedAt = Instant.ofEpochMilli(d.startedAtMs),
            finishedAt = Instant.ofEpochMilli(d.finishedAtMs ?: nowMs),
            programDayId = d.programDayId,
            sets = RestMath.loggedSets(d),
        )
        // Uploaded: the server list already has it. Pending: add it to whatever the server had.
        val week = if (pending || server.none { it.startedAt == thisOne.startedAt }) server + thisOne else server
        val library = runCatching { exerciseRepository.all() }.getOrDefault(emptyList())
        val goal = _uiState.value.start.assigned?.program?.goal ?: ProgramGoal.HYPERTROPHY
        val weekData = TrainingSummaries.week(week, library, weekStart, goal, zone)
        return TrainingSummaries.summary(d.title, durationMinutes(d.startedAtMs, nowMs), thisOne, library, weekData)
    }

    companion object {
        const val PENDING_MESSAGE = "Saved on phone · will upload"
        const val REJECTED_MESSAGE = "Couldn't upload: tap to review"
        const val BLANK_WEIGHT_MESSAGE = "Enter a weight first, or tap Bodyweight"
    }
}

/** Retries a workout that was finished offline, once per app start (athlete shell). Same client_id: never twice. */
@HiltViewModel
class PendingWorkoutUploadViewModel @Inject constructor(
    private val observeAuth: ObserveAuthStateUseCase,
    private val finishWorkout: FinishWorkoutUseCase,
) : ViewModel() {
    private var tried = false

    fun retryOnce() {
        if (tried) return
        tried = true
        viewModelScope.launch {
            val id = (observeAuth().first { it !is AuthState.Loading } as? AuthState.SignedIn)?.profile?.id ?: return@launch
            finishWorkout.retryPending(id)
        }
    }
}