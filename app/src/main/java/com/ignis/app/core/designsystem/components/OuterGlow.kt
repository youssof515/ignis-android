package com.ignis.app.core.designsystem.components

import android.graphics.BlurMaskFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp

/**
 * Soft glow drawn only OUTSIDE the rounded shape. Unlike Modifier.shadow, nothing is drawn
 * under the shape, so translucent glass surfaces stay clean.
 */
fun Modifier.outerGlow(color: Color, radius: Dp, cornerRadius: Dp): Modifier = drawBehind {
    val blur = radius.toPx()
    val corner = cornerRadius.toPx()
    val shape = Path().apply {
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner)))
    }
    clipPath(shape, ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val paint = Paint().apply {
                this.color = color
                asFrameworkPaint().maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
        }
    }
}
