package com.ignis.app.feature.auth.gender

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.GenderCards
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.domain.model.Gender
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.IgnisVariant
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.ui.theme.toVariant

@Composable
fun GenderRoute(viewModel: GenderViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The system back button signs out: this step cannot be skipped.
    BackHandler(onBack = viewModel::onBack)
    // Live preview of the colors the account will get.
    IgnisTheme(variant = uiState.gender.toVariant()) {
        GenderScreen(uiState, viewModel::onGenderSelected, viewModel::onContinueClick)
    }
}

@Composable
fun GenderScreen(
    uiState: GenderUiState,
    onGenderSelected: (Gender) -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Text("ONE LAST STEP", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        Text(
            "Choose male or female. It sets your colors and your body map, and it cannot be changed later.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
        )
        Spacer(Modifier.height(24.dp))
        GenderCards(selected = uiState.gender, onSelect = onGenderSelected, modifier = Modifier.fillMaxWidth())
        if (uiState.error != null) {
            Spacer(Modifier.height(12.dp))
            Text(uiState.error, style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
        }
        Spacer(Modifier.weight(1f))
        GlowButton(
            text = "CONTINUE",
            onClick = onContinue,
            enabled = uiState.gender != null,
            loading = uiState.isSaving,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 800)
@Composable
private fun GenderScreenPreview() {
    IgnisTheme(IgnisVariant.VIOLET) { GenderScreen(GenderUiState(Gender.FEMALE), {}, {}) }
}