package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.IgnisTheme

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = EmberRedText,
        // Drawn, not clipped: no layer per pill in scrolling lists.
        modifier = modifier
            .background(GlassSurface, shape)
            .border(1.dp, GlassBorder, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun PillPreview() {
    IgnisTheme { Pill("View only", Modifier.padding(16.dp)) }
}