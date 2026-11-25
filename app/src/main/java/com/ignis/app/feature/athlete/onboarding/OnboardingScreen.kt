package com.ignis.app.feature.athlete.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisBackground
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.StepIndicator
import com.ignis.app.feature.profile.AboutYouFields
import com.ignis.app.feature.profile.BodyFields
import com.ignis.app.feature.profile.GoalFields
import com.ignis.app.feature.profile.ProfileFormActions
import com.ignis.app.feature.profile.TrainingFields
import java.time.LocalDate

/** [onFinished] is called once after the profile was saved; the root graph then opens the athlete area. */
@Composable
fun OnboardingRoute(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.finished) { if (uiState.finished) onFinished() }
    OnboardingScreen(
        uiState = uiState,
        actions = viewModel,
        today = viewModel.today,
        onNext = viewModel::onNext,
        onBack = viewModel::onBack,
    )
}

private val StepTitles = listOf("ABOUT YOU", "YOUR BODY", "TRAINING", "YOUR GOAL")

@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    actions: ProfileFormActions,
    today: LocalDate,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        StepIndicator(current = uiState.step + 1, total = OnboardingUiState.TOTAL_STEPS)
        Spacer(Modifier.height(20.dp))
        Text(
            text = StepTitles[uiState.step],
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(20.dp))

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (uiState.step) {
                0 -> AboutYouFields(uiState.form, uiState.errors, actions, today)
                1 -> BodyFields(uiState.form, uiState.errors, actions, showWeight = true)
                2 -> TrainingFields(uiState.form, actions)
                else -> GoalFields(uiState.form, actions)
            }
            if (uiState.saveError != null) {
                Text(uiState.saveError, style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (uiState.step > 0) {
                OutlineGlassButton("Back", onClick = onBack, modifier = Modifier.weight(1f))
            }
            GlowButton(
                text = if (uiState.isLastStep) "FINISH" else "NEXT",
                onClick = onNext,
                enabled = uiState.canAdvance,
                loading = uiState.isSaving,
                modifier = Modifier.weight(if (uiState.step > 0) 2f else 1f),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 800)
@Composable
private fun OnboardingPreview() {
    IgnisTheme {
        IgnisBackground {
            val noop = object : ProfileFormActions {
                override fun onBirthDateSelected(date: LocalDate) {}
                override fun onHeightChange(text: String) {}
                override fun onWeightChange(text: String) {}
                override fun onExperienceSelected(experience: com.ignis.app.domain.model.Experience) {}
                override fun onActivitySelected(level: com.ignis.app.domain.model.ActivityLevel) {}
                override fun onTrainingDaysSelected(days: Int) {}
                override fun onGoalSelected(goal: com.ignis.app.domain.model.Goal) {}
            }
            OnboardingScreen(OnboardingUiState(step = 1), noop, LocalDate.of(2026, 11, 17), {}, {})
        }
    }
}