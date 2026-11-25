package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.IgnisTheme

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurface),
        border = BorderStroke(1.dp, if (highlighted) GlassBorder else GlassBorderSoft),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun GlassCardPreview() {
    IgnisTheme {
        GlassCard(Modifier.padding(24.dp), highlighted = true) { Text("Glass card") }
    }
}