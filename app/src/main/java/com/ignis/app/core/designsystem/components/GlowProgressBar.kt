package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberGradient
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TrackGrey

private val BarShape = RoundedCornerShape(50)

@Composable
fun GlowProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(BarShape)
            .background(TrackGrey),
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .shadow(6.dp, BarShape, ambientColor = EmberGlow, spotColor = EmberGlow)
                    .background(EmberGradient, BarShape),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun GlowProgressBarPreview() {
    IgnisTheme { GlowProgressBar(0.6f, Modifier.padding(24.dp)) }
}