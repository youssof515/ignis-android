package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ignis.app.R
import com.ignis.app.ui.theme.EmberBlack
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.IconGradientMid
import com.ignis.app.ui.theme.IconGradientStart
import com.ignis.app.ui.theme.IgnisTheme

@Composable
fun IgnisLogoTile(size: Dp = 112.dp) {
    val sizePx = with(LocalDensity.current) { size.toPx() }
    val shape = RoundedCornerShape(size / 4)
    val gradient = Brush.radialGradient(
        0f to IconGradientStart,
        0.46f to IconGradientMid,
        0.82f to EmberBlack,
        center = Offset(sizePx * 78f / 108f, sizePx * 20f / 108f),
        radius = sizePx * 80f / 108f,
    )
    Box(
        modifier = Modifier
            .size(size)
            .shadow(24.dp, shape, ambientColor = EmberGlow, spotColor = EmberGlow)
            .background(gradient, shape)
            .border(1.dp, GlassBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_ignis_logo),
            contentDescription = "IGNIS logo",
            modifier = Modifier.size(size * 0.8f),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun IgnisLogoTilePreview() {
    IgnisTheme { Box(Modifier.padding(24.dp)) { IgnisLogoTile() } }
}