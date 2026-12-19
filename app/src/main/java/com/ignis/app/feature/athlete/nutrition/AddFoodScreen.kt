package com.ignis.app.feature.athlete.nutrition

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.FilterPill
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.ListCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.feature.exercises.BackButton
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

/** Search a food (the athlete's usual foods first), pick an amount, add. Also: create a custom food, quick add. */
@Composable
fun AddFoodRoute(onBack: () -> Unit, viewModel: AddFoodViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }
    BackHandler(enabled = state.mode != AddMode.SEARCH) { viewModel.onBack() }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 24.dp)) {
        BackButton { if (!viewModel.onBack()) onBack() }
        Text(
            "ADD TO ${state.meal.label.uppercase()}",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(12.dp))
        when (state.mode) {
            AddMode.SEARCH -> SearchStep(state, viewModel)
            AddMode.AMOUNT -> AmountStep(state, viewModel)
            AddMode.CUSTOM -> CustomStep(state, viewModel)
            AddMode.QUICK -> QuickStep(state, viewModel)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SearchStep(state: AddFoodUiState, vm: AddFoodViewModel) {
    IgnisTextField("Search foods", state.query, vm::onQueryChange, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    Text(
        if (state.showingRecents) "YOUR USUAL FOODS" else "RESULTS",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
    )
    Box(Modifier.weight(1f).fillMaxWidth()) {
        when {
            state.searchError != null -> Text(state.searchError, color = ErrorRed, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            state.results.isEmpty() && state.isSearching -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = EmberRed)
            state.results.isEmpty() -> Text(
                if (state.showingRecents) "Type at least 2 letters to search." else "No food found. Create it below.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(state.results, key = { it.id }) { food -> FoodResultRow(food) { vm.onPick(food) } }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlineGlassButton("Create custom food", onClick = vm::onOpenCustom, modifier = Modifier.weight(1f))
        OutlineGlassButton("Quick add", onClick = vm::onOpenQuick, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun FoodResultRow(food: Food, onClick: () -> Unit) {
    ListCard(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(food.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                Text(
                    "${fmtKcal(food.kcal100g)} kcal · P ${fmtG(food.protein100g)} · C ${fmtG(food.carbs100g)} · F ${fmtG(food.fat100g)} per 100 g",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
            if (food.isIgnisEstimate) Pill("IGNIS estimate")
        }
    }
}

@Composable
private fun AmountStep(state: AddFoodUiState, vm: AddFoodViewModel) {
    val food = state.selected ?: return
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text(food.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${fmtKcal(food.kcal100g)} kcal · P ${fmtG(food.protein100g)} · C ${fmtG(food.carbs100g)} · F ${fmtG(food.fat100g)} per 100 g",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            if (food.isIgnisEstimate) {
                Spacer(Modifier.height(6.dp))
                Pill("IGNIS estimate")
            }
        }
        if (food.servingG != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill("Servings", state.byServing, { vm.onToggleServing(true) })
                FilterPill("Grams", !state.byServing, { vm.onToggleServing(false) })
            }
            if (state.byServing) Text("1 serving = ${food.servingName ?: "serving"} (${fmtG(food.servingG)} g)", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        IgnisTextField(
            if (state.byServing) "Servings" else "Grams",
            state.amountText,
            vm::onAmountChange,
            keyboardType = KeyboardType.Decimal,
            modifier = Modifier.fillMaxWidth(),
        )
        val preview = state.preview
        GlassCard(Modifier.fillMaxWidth(), highlighted = preview != null) {
            if (preview == null) {
                Text("Enter an amount between 1 and 3000 g", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            } else {
                Text("${fmtKcal(preview.kcal)} kcal", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
                Text("Protein ${fmtG(preview.proteinG)} g · Carbs ${fmtG(preview.carbsG)} g · Fat ${fmtG(preview.fatG)} g", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            }
        }
        state.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
        GlowButton("Add", onClick = vm::onAdd, enabled = state.grams != null && !state.isSaving, loading = state.isSaving, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CustomStep(state: AddFoodUiState, vm: AddFoodViewModel) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Values per 100 g (see the package label).", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        IgnisTextField("Name", state.customName, { vm.onCustomChange(name = it) }, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Calories (kcal)", state.customKcal, { vm.onCustomChange(kcal = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Protein (g)", state.customProtein, { vm.onCustomChange(protein = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Carbs (g)", state.customCarbs, { vm.onCustomChange(carbs = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Fat (g)", state.customFat, { vm.onCustomChange(fat = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        Text("Optional: one serving", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IgnisTextField("Grams", state.customServingG, { vm.onCustomChange(servingG = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
            IgnisTextField("Name (1 piece)", state.customServingName, { vm.onCustomChange(servingName = it) }, modifier = Modifier.weight(1f))
        }
        state.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
        GlowButton("Save food", onClick = vm::onCreateCustom, enabled = !state.isSaving, loading = state.isSaving, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun QuickStep(state: AddFoodUiState, vm: AddFoodViewModel) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Just the numbers for this meal. No food is saved.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        IgnisTextField("Name (optional)", state.quickName, { vm.onQuickChange(name = it) }, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Calories (kcal)", state.quickKcal, { vm.onQuickChange(kcal = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Protein (g)", state.quickProtein, { vm.onQuickChange(protein = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Carbs (g)", state.quickCarbs, { vm.onQuickChange(carbs = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        IgnisTextField("Fat (g)", state.quickFat, { vm.onQuickChange(fat = it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
        state.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
        GlowButton("Add", onClick = vm::onAdd, enabled = !state.isSaving, loading = state.isSaving, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}
