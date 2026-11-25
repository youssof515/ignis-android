package com.ignis.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextPrimary
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.core.designsystem.components.ChoiceCard
import com.ignis.app.core.designsystem.components.ChoiceChip
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Callbacks for every form field; implemented by the onboarding and profile ViewModels. */
interface ProfileFormActions {
    fun onBirthDateSelected(date: LocalDate)
    fun onHeightChange(text: String)
    fun onWeightChange(text: String)
    fun onExperienceSelected(experience: Experience)
    fun onActivitySelected(level: ActivityLevel)
    fun onTrainingDaysSelected(days: Int)
    fun onGoalSelected(goal: Goal)
}

@Composable
fun AboutYouFields(
    form: ProfileFormState,
    errors: ProfileFormErrors,
    actions: ProfileFormActions,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FieldLabel("Birth date")
        DateField(
            text = form.birthDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: "Select your birth date",
            hasValue = form.birthDate != null,
            error = errors.birthDate,
            onClick = { pickerOpen = true },
        )
    }
    if (pickerOpen) {
        BirthDatePickerDialog(
            initial = form.birthDate ?: today.minusYears(25),
            today = today,
            onConfirm = {
                actions.onBirthDateSelected(it)
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
        )
    }
}

@Composable
fun BodyFields(
    form: ProfileFormState,
    errors: ProfileFormErrors,
    actions: ProfileFormActions,
    showWeight: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        IgnisTextField(
            label = "Height (cm)",
            value = form.heightText,
            onValueChange = actions::onHeightChange,
            error = errors.height,
            keyboardType = KeyboardType.Decimal,
            imeAction = if (showWeight) ImeAction.Next else ImeAction.Done,
            modifier = Modifier.fillMaxWidth(),
        )
        if (showWeight) {
            IgnisTextField(
                label = "Current weight (kg)",
                value = form.weightText,
                onValueChange = actions::onWeightChange,
                error = errors.weight,
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainingFields(form: ProfileFormState, actions: ProfileFormActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FieldLabel("Experience")
        Experience.entries.forEach {
            ChoiceCard(it.label(), form.experience == it, { actions.onExperienceSelected(it) }, Modifier.fillMaxWidth(), it.description())
        }
        Spacer(Modifier.height(4.dp))
        FieldLabel("Activity level")
        ActivityLevel.entries.forEach {
            ChoiceCard(it.label(), form.activityLevel == it, { actions.onActivitySelected(it) }, Modifier.fillMaxWidth(), it.description())
        }
        Spacer(Modifier.height(4.dp))
        FieldLabel("Training days per week")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..7).forEach { ChoiceChip(it.toString(), form.trainingDays == it, { actions.onTrainingDaysSelected(it) }) }
        }
    }
}

@Composable
fun GoalFields(form: ProfileFormState, actions: ProfileFormActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Goal.entries.forEach {
            ChoiceCard(it.label(), form.goal == it, { actions.onGoalSelected(it) }, Modifier.fillMaxWidth(), it.description())
        }
    }
}

private fun Goal.description() = when (this) {
    Goal.FAT_LOSS -> "Lose body fat and keep your muscle"
    Goal.MAINTENANCE -> "Stay where you are and perform"
    Goal.MUSCLE_GAIN -> "Build muscle and get stronger"
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
}

@Composable
private fun DateField(text: String, hasValue: Boolean, error: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(shape)
                .background(GlassSurface)
                .border(1.dp, if (error != null) EmberRedText else GlassBorderSoft, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (hasValue) TextPrimary else TextSecondary,
            )
        }
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error, style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDatePickerDialog(
    initial: LocalDate,
    today: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = (today.year - 100)..today.year,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = SheetSurface),
        confirmButton = {
            GlowButton(
                text = "OK",
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let {
                        onConfirm(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
                modifier = Modifier.size(width = 96.dp, height = 56.dp),
            )
        },
        dismissButton = {
            OutlineGlassButton("Cancel", onClick = onDismiss, modifier = Modifier.size(width = 112.dp, height = 56.dp))
        },
    ) {
        DatePicker(
            state = state,
            colors = DatePickerDefaults.colors(
                containerColor = SheetSurface,
                titleContentColor = TextSecondary,
                headlineContentColor = TextPrimary,
                weekdayContentColor = TextSecondary,
                subheadContentColor = TextSecondary,
                yearContentColor = TextPrimary,
                currentYearContentColor = EmberRed,
                selectedYearContainerColor = EmberRed,
                selectedYearContentColor = TextPrimary,
                dayContentColor = TextPrimary,
                selectedDayContainerColor = EmberRed,
                selectedDayContentColor = TextPrimary,
                todayContentColor = EmberRed,
                todayDateBorderColor = EmberRed,
            ),
        )
    }
}