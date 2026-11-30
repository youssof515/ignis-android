package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.GlassSurface

/**
 * GlassCard's look (glass fill, 1 dp border, 20 dp corners, 16 dp padding) for rows of long lists.
 * The fill and border are drawn directly: no Material Card, no clip layer per row, so a row that scrolls in
 * is cheaper to lay out and to draw. Content must stay inside the padding (it is not clipped).
 */
@Composable
fun ListCard(modifier: Modifier = Modifier, highlighted: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val border = if (highlighted) GlassBorder else GlassBorderSoft
    Column(
        modifier
            .drawBehind {
                val r = 20.dp.toPx()
                val w = 1.dp.toPx()
                drawRoundRect(GlassSurface, cornerRadius = CornerRadius(r))
                drawRoundRect(
                    border,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(r - w / 2),
                    style = Stroke(w),
                )
            }
            .padding(16.dp),
        content = content,
    )
}