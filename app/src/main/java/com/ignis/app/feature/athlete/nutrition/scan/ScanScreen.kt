package com.ignis.app.feature.athlete.nutrition.scan

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.ListCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.data.scan.ScanCameraFiles
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.scan.ReviewChip
import com.ignis.app.domain.scan.ReviewItem
import com.ignis.app.feature.athlete.nutrition.fmtG
import com.ignis.app.feature.athlete.nutrition.fmtKcal
import com.ignis.app.feature.exercises.BackButton
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

/** Consent -> photo (camera or Photo Picker) -> the AI looks -> review and edit every row -> log them in one go. */
@Composable
fun ScanRoute(onBack: () -> Unit, viewModel: ScanViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.done, state.declined) { if (state.done || state.declined) onBack() }
    // the camera's temporary file never outlives the screen
    DisposableEffect(Unit) { onDispose { ScanCameraFiles.clear(context) } }

    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        viewModel.onPhoto(if (saved) cameraUri else null)
        cameraUri = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> viewModel.onPhoto(uri?.toString()) }
    var noCamera by remember { mutableStateOf(false) }

    BackHandler(enabled = state.picking != null || state.step == ScanStep.LOADING) {
        if (state.picking != null) viewModel.onClosePicker() else viewModel.onCancelScan()
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 24.dp)) {
        BackButton {
            when {
                state.picking != null -> viewModel.onClosePicker()
                state.step == ScanStep.LOADING -> viewModel.onCancelScan()
                else -> onBack()
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SCAN ${state.meal.label.uppercase()}",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(10.dp))
            Pill("Beta")
        }
        Spacer(Modifier.height(12.dp))
        when (state.step) {
            ScanStep.CHECKING -> CheckingStep(state, viewModel::checkConsent)
            ScanStep.CONSENT -> ConsentStep(state, viewModel)
            ScanStep.PICK -> PickStep(
                state = state,
                noCamera = noCamera,
                onCamera = {
                    try {
                        val uri = ScanCameraFiles.newUri(context)
                        cameraUri = uri.toString()
                        camera.launch(uri)
                    } catch (e: ActivityNotFoundException) {
                        noCamera = true
                    }
                },
                onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            )
            ScanStep.LOADING -> LoadingStep(viewModel::onCancelScan)
            ScanStep.REVIEW -> if (state.picking != null) FoodPicker(state, viewModel) else ReviewStep(state, viewModel)
        }
    }
}

@Composable
private fun CheckingStep(state: ScanUiState, onRetry: () -> Unit) {
    if (state.error == null) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
    } else {
        GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
            Text(state.error, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
            Spacer(Modifier.height(12.dp))
            OutlineGlassButton("Try again", onClick = onRetry, enabled = state.online, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** The plain-words consent text (also shown by Settings when the athlete turns scanning back on). */
@Composable
fun ScanConsentText() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("AI food scanning", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Your meal photo is sent to Google's AI (Gemini) to recognise the food and estimate the grams.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "IGNIS uses Google's free AI service. On it, Google may store your photo and people at Google may review it to improve their AI.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text("IGNIS doesn't keep the photo. Only the foods you log are saved.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text("You can turn this off any time in Settings.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
    }
}

@Composable
private fun ConsentStep(state: ScanUiState, vm: ScanViewModel) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard(Modifier.fillMaxWidth()) { ScanConsentText() }
        state.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
        if (!state.online) Text(ScanMessages.OFFLINE, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        GlowButton("Accept", onClick = vm::onAcceptConsent, enabled = state.online && !state.isBusy, loading = state.isBusy, modifier = Modifier.fillMaxWidth())
        OutlineGlassButton("Not now", onClick = vm::onNotNow, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PickStep(state: ScanUiState, noCamera: Boolean, onCamera: () -> Unit, onGallery: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Take the photo from above, in good light, with the whole plate in the picture. You check every item before anything is logged.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
        )
        state.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyLarge) }
        if (!state.online) Text(ScanMessages.OFFLINE, color = ErrorRed, style = MaterialTheme.typography.bodyLarge)
        if (noCamera) Text("No camera app found. Choose a photo from the gallery.", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        GlowButton("Take photo", onClick = onCamera, enabled = state.canScan, leadingIcon = Icons.Filled.PhotoCamera, modifier = Modifier.fillMaxWidth())
        OutlineGlassButton("Choose from gallery", onClick = onGallery, enabled = state.canScan, modifier = Modifier.fillMaxWidth())
        state.scansLeft?.let { left ->
            Text(
                if (left == 1) "1 scan left today" else "$left scans left today",
                style = MaterialTheme.typography.bodyMedium,
                color = if (left == 0) ErrorRed else TextSecondary,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LoadingStep(onCancel: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CircularProgressIndicator(color = EmberRed)
        Text("Looking at your meal…", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Text("This takes a few seconds.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        OutlineGlassButton("Cancel", onClick = onCancel, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ColumnScope.ReviewStep(state: ScanUiState, vm: ScanViewModel) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(
                if (state.items.isEmpty()) "No food found in this photo. Take another photo, or add items yourself."
                else "Check each item: fix the grams, tap a name to change the food, remove what's wrong.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
        items(state.items, key = { it.key }) { item ->
            ReviewRow(item, onGrams = { vm.onGramsChange(item.key, it) }, onSwap = { vm.onOpenSwap(item.key) }, onRemove = { vm.onRemove(item.key) })
        }
        item {
            TextButton(onClick = vm::onOpenAdd, modifier = Modifier.heightIn(min = 48.dp)) { Text("+ Add item", color = EmberRedText, style = MaterialTheme.typography.titleMedium) }
        }
        item {
            TextButton(onClick = vm::onScanAgain, enabled = state.canScan, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Scan another photo", color = if (state.canScan) EmberRedText else TextMuted)
            }
        }
    }
    val t = state.totals
    GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp), highlighted = state.canLog) {
        Text("TOTAL", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text("${fmtKcal(t.kcal)} kcal", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text("Protein ${fmtG(t.proteinG)} g · Carbs ${fmtG(t.carbsG)} g · Fat ${fmtG(t.fatG)} g", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        state.scansLeft?.let { Text(if (it == 1) "1 scan left today" else "$it scans left today", style = MaterialTheme.typography.labelSmall, color = TextMuted) }
    }
    state.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
    if (state.items.isNotEmpty() && !state.canLog && !state.isBusy) {
        Text("Every item needs a food and 1-3000 g. Fix it or remove it.", color = TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
    }
    val n = state.items.size
    GlowButton(
        if (n == 1) "Log 1 item" else "Log $n items",
        onClick = vm::onLog,
        enabled = state.canLog,
        loading = state.isBusy,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
    )
}

@Composable
private fun ReviewRow(item: ReviewItem, onGrams: (String) -> Unit, onSwap: () -> Unit, onRemove: () -> Unit) {
    var grams by remember(item.key) { mutableStateOf(item.grams?.let { fmtG(it) }.orEmpty()) }
    val food = item.food
    val title = food?.name ?: "No match for “${item.scannedName.orEmpty()}”"
    ListCard(Modifier.fillMaxWidth(), highlighted = item.chip == ReviewChip.CHECK) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Change food", onClick = onSwap),
            ) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val scanned = item.scannedName
                if (food != null && scanned != null && !scanned.equals(food.name, ignoreCase = true)) {
                    Text("Scanned as “$scanned”", style = MaterialTheme.typography.bodyMedium, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val m = item.macros
                Text(
                    when {
                        food == null -> "Tap to pick a food"
                        m == null -> "Enter 1-3000 g"
                        else -> "${fmtKcal(m.kcal)} kcal · P ${fmtG(m.proteinG)} g"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (food == null || m == null) EmberRedText else TextSecondary,
                )
            }
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Remove ${food?.name ?: item.scannedName.orEmpty()}", tint = TextSecondary) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IgnisTextField("Grams", grams, { grams = it; onGrams(it) }, keyboardType = KeyboardType.Decimal, modifier = Modifier.width(120.dp))
            item.chip?.let { ConfidenceChip(it) }
        }
    }
}

@Composable
private fun ConfidenceChip(chip: ReviewChip) {
    when (chip) {
        ReviewChip.HIGH -> Pill("High")
        ReviewChip.MEDIUM -> Pill("Medium")
        ReviewChip.CHECK -> {
            val shape = RoundedCornerShape(50)
            Text(
                "CHECK THIS",
                style = MaterialTheme.typography.labelSmall,
                color = ErrorRed,
                modifier = Modifier.background(GlassSurface, shape).border(1.dp, ErrorRed, shape).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** Search to change a row's food or add a row (the athlete's usual foods first, like Add food). */
@Composable
private fun ColumnScope.FoodPicker(state: ScanUiState, vm: ScanViewModel) {
    Text(
        if (state.picking == ScanUiState.NEW_ROW) "ADD AN ITEM" else "CHANGE THE FOOD",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
    )
    Spacer(Modifier.height(6.dp))
    IgnisTextField("Search foods", state.query, vm::onQueryChange, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    Box(Modifier.weight(1f).fillMaxWidth()) {
        when {
            state.searchError != null -> Text(state.searchError, color = ErrorRed, style = MaterialTheme.typography.bodyLarge)
            state.results.isEmpty() && state.isSearching -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = EmberRed)
            state.results.isEmpty() -> Text(
                if (state.query.trim().length < 2) "Type at least 2 letters to search." else "No food found.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(state.results, key = { it.id }) { food -> PickerRow(food) { vm.onPickFood(food) } }
            }
        }
    }
    OutlineGlassButton("Cancel", onClick = vm::onClosePicker, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
}

@Composable
private fun PickerRow(food: Food, onClick: () -> Unit) {
    ListCard(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(food.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
            Text(
                "${fmtKcal(food.kcal100g)} kcal · P ${fmtG(food.protein100g)} per 100 g",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
    }
}

