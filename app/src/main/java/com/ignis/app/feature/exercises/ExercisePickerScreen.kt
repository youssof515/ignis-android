package com.ignis.app.feature.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.FilterPill
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.ErrorRed

/** Search and group tabs over the best-exercises list. [onPick] gets the chosen exercise (its id is what a plan stores). */
@Composable
fun ExercisePickerRoute(
    onPick: (Exercise) -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: ExercisePickerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    ExercisePickerScreen(uiState, viewModel::onQueryChange, viewModel::onGroupSelected, viewModel::onRetry, onPick, onBack)
}

@Composable
fun ExercisePickerScreen(
    uiState: ExercisePickerUiState,
    onQueryChange: (String) -> Unit,
    onGroupSelected: (ExerciseGroup?) -> Unit,
    onRetry: () -> Unit,
    onPick: (Exercise) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        if (onBack != null) BackButton(onBack) else Spacer(Modifier.height(24.dp))
        Text("EXERCISES", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        IgnisTextField(
            label = "Search",
            value = uiState.query,
            onValueChange = onQueryChange,
            imeAction = ImeAction.Done,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterPill("All", uiState.group == null, { onGroupSelected(null) }) }
            items(ExerciseGroup.entries) { group ->
                FilterPill(group.label, uiState.group == group, { onGroupSelected(group) })
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            uiState.isLoading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmberRed)
            }
            uiState.errorMessage != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            }
            uiState.visible.isEmpty() -> GlassCard(Modifier.fillMaxWidth()) {
                Text("No exercises match your search.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            else -> LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(uiState.visible, key = { it.id }, contentType = { "exercise-row" }) { exercise ->
                    ExerciseRow(exercise, uiState.gender, uiState.thumbnails[exercise.slug], onClick = { onPick(exercise) })
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}