package com.ignis.app.core.designsystem.firemap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.LocalIgnisPalette
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.domain.volume.FireLevel

/** Ash, Embers, Warming, Burning, On fire, each with a small gradient swatch. */
@Composable
fun FireLegend(modifier: Modifier = Modifier) {
    val fire = LocalIgnisPalette.current.fire
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FireLevel.entries.forEach { level ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val shape = RoundedCornerShape(4.dp)
                Box(
                    Modifier
                        .size(width = 40.dp, height = 14.dp)
                        .clip(shape)
                        .background(FireColors.swatch(fire, level.level))
                        .border(1.dp, GlassBorderSoft, shape),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = level.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun FireLegendPreview() {
    IgnisTheme { FireLegend(Modifier.padding(16.dp)) }
}