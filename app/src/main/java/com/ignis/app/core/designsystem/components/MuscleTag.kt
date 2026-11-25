package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.ui.theme.TrackGrey

private val TagShape = RoundedCornerShape(50)

/** Primary muscles glow red; secondary muscles are grey. */
@Composable
fun MuscleTag(text: String, primary: Boolean, modifier: Modifier = Modifier) {
    if (primary) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(shadow = Shadow(EmberGlow, Offset.Zero, 16f)),
            color = EmberRedText,
            modifier = modifier
                .clip(TagShape)
                .background(EmberRed.copy(alpha = 0.18f))
                .border(1.dp, EmberRed.copy(alpha = 0.6f), TagShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    } else {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = modifier
                .clip(TagShape)
                .background(TrackGrey)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun MuscleTagPreview() {
    IgnisTheme {
        androidx.compose.foundation.layout.Row(Modifier.padding(16.dp)) {
            MuscleTag("Chest", primary = true)
            MuscleTag("Triceps 50%", primary = false, modifier = Modifier.padding(start = 8.dp))
        }
    }
}