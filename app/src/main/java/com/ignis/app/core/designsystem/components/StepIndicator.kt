package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGradient
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.ui.theme.TrackGrey

/** "1/4" plus a segmented bar; finished and current segments glow. [current] is 1-based. */
@Composable
fun StepIndicator(current: Int, total: Int, modifier: Modifier = Modifier) {
    Column(modifier.semantics { contentDescription = "Step $current of $total" }) {
        Text("$current/$total", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(total) { index ->
                val done = index < current
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .then(if (done) Modifier.outerGlow(com.ignis.app.ui.theme.EmberGlow.copy(alpha = 0.6f), 8.dp, 3.dp) else Modifier)
                        .clip(RoundedCornerShape(50))
                        .background(if (done) EmberGradient else androidx.compose.ui.graphics.SolidColor(TrackGrey)),
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun StepIndicatorPreview() {
    IgnisTheme { StepIndicator(current = 2, total = 4, modifier = Modifier.padding(24.dp)) }
}