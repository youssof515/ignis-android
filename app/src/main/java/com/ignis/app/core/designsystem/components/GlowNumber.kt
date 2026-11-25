package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.IgnisTheme

@Composable
fun GlowNumber(value: String, unit: String? = null) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            style = MaterialTheme.typography.displayLarge.copy(
                shadow = Shadow(color = EmberGlow, offset = Offset.Zero, blurRadius = 28f),
            ),
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (unit != null) {
            Text(
                text = unit,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun GlowNumberPreview() {
    IgnisTheme { GlowNumber("2450", "kcal") }
}