package com.ignis.app.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.feature.athlete.nutrition.scan.ScanConsentText
import com.ignis.app.feature.exercises.BackButton
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

/** Settings (both roles): About -> Credits; athletes also get "AI food scanning" ([showAiScanning]). */
@Composable
fun SettingsRoute(onBack: () -> Unit, onOpenCredits: () -> Unit, showAiScanning: Boolean = false) {
    SettingsScreen(onBack, onOpenCredits) { if (showAiScanning) AiScanningSection() }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenCredits: () -> Unit, extra: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        BackButton(onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("SETTINGS", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            extra()
            Text("ABOUT", style = MaterialTheme.typography.labelSmall, color = EmberRedText)
            GlassCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onOpenCredits,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Credits", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun AiScanningSection(viewModel: ScanSettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    Text("FOOD", style = MaterialTheme.typography.labelSmall, color = EmberRedText)
    GlassCard(Modifier.fillMaxWidth()) {
        val checked = state.enabled == true
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = checked,
                enabled = state.enabled != null && !state.isBusy,
                role = Role.Switch,
                onValueChange = viewModel::onToggle,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("AI food scanning", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    when (state.enabled) {
                        true -> "On: meal photos are sent to Google's AI (Gemini) when you scan."
                        false -> "Off: nothing is sent. Turn on to use Scan in the Food tab."
                        null -> "Checking…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = state.enabled != null && !state.isBusy,
                colors = SwitchDefaults.colors(checkedTrackColor = EmberRed, uncheckedTrackColor = SheetSurface, uncheckedThumbColor = TextMuted),
            )
        }
        state.error?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
        }
    }
    if (state.showConsent) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissConsent,
            containerColor = SheetSurface,
            shape = RoundedCornerShape(24.dp),
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { ScanConsentText() } },
            confirmButton = { TextButton(onClick = viewModel::onAcceptConsent, enabled = !state.isBusy) { Text("Accept", color = EmberRedText) } },
            dismissButton = { TextButton(onClick = viewModel::onDismissConsent) { Text("Not now", color = TextSecondary) } },
        )
    }
}
