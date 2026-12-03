package com.ignis.app.feature.athlete.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.ListCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.RestStatus
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.model.restLabel
import com.ignis.app.domain.usecase.DeleteWorkoutUseCase
import com.ignis.app.domain.usecase.GetAthleteSessionsUseCase
import com.ignis.app.domain.usecase.GetMySessionsUseCase
import com.ignis.app.domain.usecase.GetSessionDetailUseCase
import com.ignis.app.domain.usecase.SuggestNextWeightUseCase
import com.ignis.app.feature.exercises.BackButton
import com.ignis.app.feature.common.UiErrorMessages
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val DATE = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm")

data class SessionListUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val sessions: List<WorkoutSession> = emptyList(),
)

/** The athlete's own workouts (last 90 days). */
@HiltViewModel
class WorkoutHistoryViewModel @Inject constructor(
    private val getMySessions: GetMySessionsUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(SessionListUiState())
    val state: StateFlow<SessionListUiState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val now = clock.instant()
            getMySessions(now.minus(90, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS)).fold(
                onSuccess = { s -> _state.update { SessionListUiState(isLoading = false, sessions = s) } },
                onFailure = { e -> _state.update { it.copy(isLoading = false, error = UiErrorMessages.of(e)) } },
            )
        }
    }
}

/** A linked coach's read-only list of one athlete's recent workouts (14 days). */
@HiltViewModel
class AthleteWorkoutsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getSessions: GetAthleteSessionsUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val athleteId: String = savedStateHandle["athleteId"] ?: ""
    private val _state = MutableStateFlow(SessionListUiState())
    val state: StateFlow<SessionListUiState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val now = clock.instant()
            getSessions(athleteId, now.minus(14, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS)).fold(
                onSuccess = { s -> _state.update { SessionListUiState(isLoading = false, sessions = s) } },
                onFailure = { e -> _state.update { it.copy(isLoading = false, error = UiErrorMessages.of(e)) } },
            )
        }
    }
}

data class SessionDetailUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val session: WorkoutSession? = null,
    val exerciseNames: Map<String, String> = emptyMap(),
    /** Only the owner athlete, only within 24 h of finishing (the server checks again). */
    val canDelete: Boolean = false,
    val confirmDelete: Boolean = false,
    val deleting: Boolean = false,
    val deleted: Boolean = false,
)

@HiltViewModel
class WorkoutDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getDetail: GetSessionDetailUseCase,
    private val deleteWorkout: DeleteWorkoutUseCase,
    private val exercises: ExerciseRepository,
    private val clock: Clock,
) : ViewModel() {
    private val sessionId: String = savedStateHandle["sessionId"] ?: ""
    /** Coach screens pass readOnly = true: no delete control at all. */
    private val readOnly: Boolean = savedStateHandle["readOnly"] ?: false
    private val _state = MutableStateFlow(SessionDetailUiState())
    val state: StateFlow<SessionDetailUiState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val names = runCatching { exercises.all() }.getOrDefault(emptyList()).associate { it.id to it.name }
            getDetail(sessionId).fold(
                onSuccess = { s ->
                    val fresh = clock.instant().isBefore(s.finishedAt.plus(24, ChronoUnit.HOURS))
                    _state.update { SessionDetailUiState(isLoading = false, session = s, exerciseNames = names, canDelete = !readOnly && fresh) }
                },
                onFailure = { e -> _state.update { it.copy(isLoading = false, error = UiErrorMessages.of(e)) } },
            )
        }
    }

    fun onDeleteRequest() = _state.update { it.copy(confirmDelete = true) }
    fun onDeleteDismissed() = _state.update { it.copy(confirmDelete = false) }

    fun onDeleteConfirmed() {
        _state.update { it.copy(confirmDelete = false, deleting = true) }
        viewModelScope.launch {
            deleteWorkout(sessionId).fold(
                onSuccess = { _state.update { it.copy(deleting = false, deleted = true) } },
                onFailure = { e ->
                    val tooOld = (e as? com.ignis.app.domain.model.WorkoutException)?.error == com.ignis.app.domain.model.WorkoutError.TooOld
                    _state.update { it.copy(deleting = false, canDelete = !tooOld && it.canDelete, error = if (tooOld) "Workouts can only be deleted within 24 hours" else UiErrorMessages.of(e)) }
                },
            )
        }
    }
}

// ================================================================== screens

@Composable
fun WorkoutHistoryRoute(onBack: () -> Unit, onOpen: (String) -> Unit, viewModel: WorkoutHistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        BackButton(onBack)
        Text("WORKOUTS", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        SessionList(state, onOpen, onRetry = viewModel::load, emptyText = "No workouts yet. Start one from the Workout tab.", modifier = Modifier.weight(1f))
    }
}

/** Coach: the "Recent workouts" card on the athlete detail screen (read-only). */
@Composable
fun RecentWorkoutsCardRoute(onOpen: (String) -> Unit, viewModel: AthleteWorkoutsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("RECENT WORKOUTS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        when {
            state.isLoading -> Unit
            state.error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Couldn't load workouts ·", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                TextButton(onClick = viewModel::load) { Text("Retry", color = EmberRedText) }
            }
            state.sessions.isEmpty() -> Text("No workouts in the last 14 days.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            else -> state.sessions.take(10).forEach { s -> SessionRow(s, onOpen) }
        }
    }
}

@Composable
private fun SessionList(state: SessionListUiState, onOpen: (String) -> Unit, onRetry: () -> Unit, emptyText: String, modifier: Modifier) {
    when {
        state.isLoading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
        state.error != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
            Text(state.error, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
            Spacer(Modifier.height(12.dp))
            OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
        }
        state.sessions.isEmpty() -> Text(emptyText, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        else -> LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
            items(state.sessions, key = { it.id }, contentType = { "session" }) { s -> ListCard(Modifier.fillMaxWidth()) { SessionRow(s, onOpen) } }
        }
    }
}

@Composable
private fun SessionRow(s: WorkoutSession, onOpen: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onOpen(s.id) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(s.startedAt.atZone(ZoneId.systemDefault()).format(DATE), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Text("${s.durationMinutes} min · ${s.setCount} sets", style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
    }
}

/** Session detail. [readOnly] (coach) never shows delete. */
@Composable
fun WorkoutDetailRoute(onBack: () -> Unit, viewModel: WorkoutDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        BackButton(onBack)
        val s = state.session
        when {
            state.isLoading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
            s == null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(state.error ?: UiErrorMessages.GENERIC, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = viewModel::load, modifier = Modifier.fillMaxWidth())
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
                item {
                    Text(s.title.uppercase(), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        "${s.startedAt.atZone(ZoneId.systemDefault()).format(DATE)} · ${s.durationMinutes} min · ${s.setCount} sets",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    val rest = s.restSummary
                    if (rest.hasData) Text(rest.label, style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
                    state.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
                }
                val byExercise = s.sets.groupBy { it.exerciseId }
                items(byExercise.keys.toList(), key = { it }) { id ->
                    ListCard(Modifier.fillMaxWidth()) {
                        Text(state.exerciseNames[id] ?: "Exercise", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        byExercise.getValue(id).forEach { set ->
                            val rpe = set.rpe?.let { " · RPE ${SuggestNextWeightUseCase.kg(it)}" }.orEmpty()
                            val failed = if (set.failed) " · failed" else ""
                            val rest = restLabel(set.restSeconds, RestStatus.of(set.restSeconds, s.plannedRest[id]))?.let { "  ·  $it" }.orEmpty()
                            Text(
                                "${set.setIndex}.  ${SuggestNextWeightUseCase.kg(set.weightKg)} kg × ${set.reps}$rpe$failed$rest",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (set.failed) ErrorRed else TextSecondary,
                            )
                        }
                    }
                }
                if (state.canDelete) {
                    item { OutlineGlassButton(if (state.deleting) "Deleting…" else "Delete workout", onClick = viewModel::onDeleteRequest, modifier = Modifier.fillMaxWidth()) }
                }
            }
        }
    }
    if (state.confirmDelete) {
        AlertDialog(
            onDismissRequest = viewModel::onDeleteDismissed,
            containerColor = SheetSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete this workout?") },
            text = { Text("It is removed for you and your coach.", color = TextSecondary) },
            confirmButton = { TextButton(onClick = viewModel::onDeleteConfirmed) { Text("Delete", color = ErrorRed) } },
            dismissButton = { TextButton(onClick = viewModel::onDeleteDismissed) { Text("Cancel", color = TextSecondary) } },
        )
    }
}
