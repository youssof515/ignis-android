package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.LocalIgnisPalette
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextMuted

private val ButtonShape = RoundedCornerShape(16.dp)

@Composable
fun OutlineGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val borderColors = LocalIgnisPalette.current.primaryGradient.map { it.copy(alpha = if (enabled) 0.75f else 0.25f) }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .height(56.dp)
            .pressFeedback(interactionSource)
            .clip(ButtonShape)
            .background(GlassSurface)
            .border(1.dp, Brush.horizontalGradient(borderColors), ButtonShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else TextMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun OutlineGlassButtonPreview() {
    IgnisTheme {
        Box(Modifier.padding(24.dp)) {
            OutlineGlassButton("Athlete", onClick = {}, modifier = Modifier.defaultMinSize(minWidth = 280.dp))
        }
    }
}