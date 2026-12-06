package com.ignis.app.feature.athlete.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.ignis.app.BuildConfig
import com.ignis.app.core.common.formatKg
import com.ignis.app.core.designsystem.components.GlowNumber
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.InitialsAvatar
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.LinkedPerson

@Composable
fun AthleteTodayRoute(
    onPreviewWorkoutComplete: () -> Unit = {},
    onOpenExercise: (String) -> Unit = {},
    onStartWorkout: (Int) -> Unit = {},
    viewModel: AthleteTodayViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    AthleteTodayScreen(
        uiState = uiState,
        onCodeChange = viewModel::onCodeChange,
        onJoinClick = viewModel::onJoinClick,
        onSignOutClick = viewModel::onSignOutClick,
        onWeightChange = viewModel::onWeightChange,
        onSaveWeightClick = viewModel::onSaveWeightClick,
        onEditWeightClick = viewModel::onEditWeightClick,
        onPreviewWorkoutComplete = onPreviewWorkoutComplete,
        programCard = { com.ignis.app.feature.coach.training.MyProgramCardRoute(onOpenExercise, onStartWorkout = onStartWorkout, refreshKey = uiState.coach?.id) },
    )
}

@Composable
fun AthleteTodayScreen(
    uiState: AthleteTodayUiState,
    onCodeChange: (String) -> Unit,
    onJoinClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onWeightChange: (String) -> Unit = {},
    onSaveWeightClick: () -> Unit = {},
    onEditWeightClick: () -> Unit = {},
    onPreviewWorkoutComplete: (() -> Unit)? = null,
    programCard: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text(
            text = uiState.title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(24.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            Text(uiState.welcome, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(uiState.message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        programCard()
        Spacer(Modifier.height(16.dp))
        when {
            uiState.coach != null -> CoachCard(uiState.coach)
            !uiState.isCoachLoading -> JoinCard(uiState, onCodeChange, onJoinClick)
        }
        Spacer(Modifier.height(16.dp))
        WeightCard(uiState, onWeightChange, onSaveWeightClick, onEditWeightClick)
        if (BuildConfig.DEBUG && onPreviewWorkoutComplete != null) {
            Spacer(Modifier.height(16.dp))
            OutlineGlassButton(
                text = "Preview workout complete",
                onClick = onPreviewWorkoutComplete,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
        OutlineGlassButton(text = "Sign out", onClick = onSignOutClick, modifier = Modifier.width(180.dp))
    }
}

@Composable
private fun WeightCard(
    uiState: AthleteTodayUiState,
    onWeightChange: (String) -> Unit,
    onSave: () -> Unit,
    onEdit: () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("LOG WEIGHT", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        if (uiState.showWeightField) {
            IgnisTextField(
                label = "Today's weight (kg)",
                value = uiState.weightText,
                onValueChange = onWeightChange,
                error = uiState.weightError,
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
                onImeAction = onSave,
                enabled = !uiState.isSavingWeight,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            GlowButton("SAVE", onClick = onSave, modifier = Modifier.fillMaxWidth(), loading = uiState.isSavingWeight)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlowNumber(value = formatKg(uiState.todayWeightKg ?: 0.0), unit = "kg")
                Spacer(Modifier.weight(1f))
                OutlineGlassButton("EDIT", onClick = onEdit, modifier = Modifier.width(110.dp))
            }
        }
        if (uiState.sevenDayAverageKg != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                "7-day avg ${formatKg(uiState.sevenDayAverageKg)} kg",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun CoachCard(coach: LinkedPerson) {
    GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
        Text("YOUR COACH", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InitialsAvatar(coach.fullName)
            Text(coach.fullName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun JoinCard(
    uiState: AthleteTodayUiState,
    onCodeChange: (String) -> Unit,
    onJoinClick: () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("JOIN YOUR COACH", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(
            "Enter the 6-character code from your coach.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(Modifier.height(16.dp))
        IgnisTextField(
            label = "Coach code",
            value = uiState.code,
            onValueChange = onCodeChange,
            error = uiState.joinError,
            imeAction = ImeAction.Done,
            onImeAction = onJoinClick,
            enabled = !uiState.isJoining,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        GlowButton("JOIN", onClick = onJoinClick, modifier = Modifier.fillMaxWidth(), loading = uiState.isJoining)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 700)
@Composable
private fun AthleteTodayJoinPreview() {
    IgnisTheme {
        AthleteTodayScreen(AthleteTodayUiState(welcome = "Welcome, Sam", isCoachLoading = false, code = "A7F2"), {}, {}, {})
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 700)
@Composable
private fun AthleteTodayLinkedPreview() {
    IgnisTheme {
        AthleteTodayScreen(
            AthleteTodayUiState(welcome = "Welcome, Sam", isCoachLoading = false, coach = LinkedPerson("1", "Alex Coach", "")),
            {}, {}, {},
        )
    }
}