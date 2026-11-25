package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedDeep
import com.ignis.app.ui.theme.GlassBorderStrong
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextSecondary

private val ChoiceShape = RoundedCornerShape(18.dp)

/** Single-choice card (radio semantics) with an optional one-line description. */
@Composable
fun ChoiceCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val look = if (selected) {
        Modifier
            .outerGlow(EmberGlow.copy(alpha = 0.45f), 14.dp, 18.dp)
            .clip(ChoiceShape)
            .background(Brush.verticalGradient(listOf(EmberRed.copy(alpha = 0.35f), EmberRedDeep.copy(alpha = 0.25f))))
            .border(1.dp, EmberRed.copy(alpha = 0.7f), ChoiceShape)
    } else {
        Modifier
            .clip(ChoiceShape)
            .background(GlassSurface)
            .border(1.dp, GlassBorderStrong, ChoiceShape)
    }
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .pressFeedback(interactionSource)
            .then(look)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        if (description != null) {
            Text(description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun ChoiceCardPreview() {
    IgnisTheme {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ChoiceCard("Moderate", selected = true, onClick = {}, description = "Exercise 3-5 days a week", modifier = Modifier.fillMaxWidth())
            Row { ChoiceCard("Light", selected = false, onClick = {}, modifier = Modifier.fillMaxWidth()) }
        }
    }
}