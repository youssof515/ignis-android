package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextSecondary

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null) {
    GlassCard(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
            if (unit != null) {
                Text(unit, style = MaterialTheme.typography.titleMedium, color = TextSecondary, modifier = Modifier.padding(top = 18.dp))
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun StatTilePreview() {
    IgnisTheme { Row(Modifier.fillMaxWidth().padding(24.dp)) { StatTile("Height", "178", unit = "cm") } }
}