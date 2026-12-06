package com.ignis.app.feature.athlete.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import com.ignis.app.ui.theme.SheetSurface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.common.formatKg
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.feature.profile.AboutYouFields
import com.ignis.app.feature.profile.BodyFields
import com.ignis.app.feature.profile.GoalFields
import com.ignis.app.feature.profile.TrainingFields
import com.ignis.app.feature.profile.description
import com.ignis.app.feature.profile.label
import java.time.LocalDate

@Composable
fun AthleteProfileRoute(onOpenSettings: () -> Unit = {}, onOpenWorkouts: () -> Unit = {}, viewModel: AthleteProfileViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    AthleteProfileScreen(
        uiState = uiState,
        viewModel = viewModel,
        today = viewModel.today,
        onOpenSettings = onOpenSettings,
        onOpenWorkouts = onOpenWorkouts,
    )
}

@Composable
fun AthleteProfileScreen(
    uiState: AthleteProfileUiState,
    viewModel: AthleteProfileViewModel,
    today: LocalDate,
    onOpenSettings: () -> Unit = {},
    onOpenWorkouts: () -> Unit = {},
) {
    var showLicenses by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("PROFILE", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)

        when {
            uiState.isEditing -> EditForm(uiState, viewModel, today)
            uiState.profile != null -> ProfileValues(uiState.profile, uiState.age, onEdit = viewModel::onEditClick)
            uiState.loadError != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.loadError, style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = viewModel::onScreenShown, modifier = Modifier.fillMaxWidth())
            }
            !uiState.isLoading -> GlassCard(Modifier.fillMaxWidth()) {
                Text("Profile not completed yet", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        if (!uiState.isEditing) {
            OutlineGlassButton("Workouts", onClick = onOpenWorkouts, modifier = Modifier.fillMaxWidth(0.5f))
            OutlineGlassButton("Settings", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth(0.5f))
            OutlineGlassButton("Sign out", onClick = viewModel::onSignOutClick, modifier = Modifier.fillMaxWidth(0.5f))
        }
        if (showLicenses) LicensesDialog(onDismiss = { showLicenses = false })
    }
}

@Composable
private fun ProfileValues(profile: AthleteProfile, age: Int?, onEdit: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        ValueRow("Age", age?.toString() ?: "-")
        ValueRow("Sex", profile.sex.label())
        ValueRow("Height", "${formatKg(profile.heightCm).removeSuffix(".0")} cm")
        ValueRow("Goal", profile.goal.label())
    }
    GlassCard(Modifier.fillMaxWidth()) {
        ValueRow("Experience", profile.experience.label())
        ValueRow("Activity", profile.activityLevel.label())
        Text(profile.activityLevel.description(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        ValueRow("Training days / week", profile.trainingDaysPerWeek.toString())
    }
    GlowButton("EDIT", onClick = onEdit, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ValueRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun EditForm(uiState: AthleteProfileUiState, actions: AthleteProfileViewModel, today: LocalDate) {
    AboutYouFields(uiState.form, uiState.errors, actions, today)
    BodyFields(uiState.form, uiState.errors, actions, showWeight = false)
    TrainingFields(uiState.form, actions)
    GoalFields(uiState.form, actions)
    if (uiState.saveError != null) {
        Text(uiState.saveError, style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlineGlassButton("Cancel", onClick = actions::onCancelEdit, modifier = Modifier.weight(1f))
        GlowButton("SAVE", onClick = actions::onSaveClick, enabled = uiState.canSave, loading = uiState.isSaving, modifier = Modifier.weight(1f))
    }
}
/** Shows THIRD_PARTY_NOTICES.md (copied into the app assets). */
@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = remember {
        runCatching { context.assets.open("THIRD_PARTY_NOTICES.md").bufferedReader().use { it.readText() } }
            .getOrDefault("Third-party notices are not available.")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetSurface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = { Text("OPEN-SOURCE LICENSES", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { OutlineGlassButton("Close", onClick = onDismiss, modifier = Modifier.width(120.dp)) },
    )
}